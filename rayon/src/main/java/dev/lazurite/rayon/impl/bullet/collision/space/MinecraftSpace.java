package dev.lazurite.rayon.impl.bullet.collision.space;

import com.jme3.bullet.PhysicsSpace;
import com.jme3.bullet.collision.PhysicsCollisionObject;
import com.jme3.bullet.objects.PhysicsRigidBody;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import dev.lazurite.rayon.api.EntityPhysicsElement;
import dev.lazurite.rayon.api.event.collision.ElementCollisionEvents;
import dev.lazurite.rayon.api.event.collision.PhysicsSpaceEvents;
import dev.lazurite.rayon.impl.Rayon;
import dev.lazurite.rayon.impl.bullet.collision.body.EntityRigidBody;
import dev.lazurite.rayon.impl.bullet.collision.space.cache.ChunkCache;
import dev.lazurite.rayon.impl.bullet.collision.space.storage.SpaceStorage;
import dev.lazurite.rayon.impl.bullet.thread.PhysicsThread;
import dev.lazurite.rayon.impl.bullet.collision.body.ElementRigidBody;
import dev.lazurite.rayon.impl.bullet.collision.body.TerrainRigidBody;
import dev.lazurite.rayon.impl.bullet.collision.space.generator.TerrainGenerator;
import dev.lazurite.rayon.impl.event.network.EntityNetworking;
import dev.lazurite.rayon.impl.util.Probe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * This is the main physics simulation used by Rayon. Each bullet simulation update
 * happens asynchronously while all of the setup, input, or otherwise user defined
 * behavior happens on the game logic thread.
 * <br><br>
 * It is also worth noting that another
 * simulation step will not be performed if the last step has taken longer than 50ms and is still executing upon the
 * next tick. This really only happens if you are dealing with an ungodly amount of rigid bodies or your computer is slo.
 * @see PhysicsThread
 * @see PhysicsSpaceEvents
 */
public class MinecraftSpace extends PhysicsSpace {
    private final CompletableFuture[] futures = new CompletableFuture[3];
    private final Map<BlockPos, TerrainRigidBody> terrainMap;
    private final PhysicsThread thread;
    private final Level level;
    private final ChunkCache chunkCache;

    private volatile boolean stepping;
    private final Set<SectionPos> previousBlockUpdates;

    private final Probe.Counters probe = new Probe.Counters();

    /**
     * Allows users to retrieve the {@link MinecraftSpace} associated
     * with any given {@link Level} object (client or server).
     * @param level the level to get the physics space from
     * @return the {@link MinecraftSpace}
     */
    public static MinecraftSpace get(Level level) {
        return ((SpaceStorage) level).getSpace();
    }

    public static Optional<MinecraftSpace> getOptional(Level level) {
        return Optional.ofNullable(get(level));
    }

    public MinecraftSpace(PhysicsThread thread, Level level) {
        super(
//                new Vector3f(-Level.MAX_LEVEL_SIZE, Level.MIN_ENTITY_SPAWN_Y, -Level.MAX_LEVEL_SIZE),
//                new Vector3f(Level.MAX_LEVEL_SIZE, Level.MAX_ENTITY_SPAWN_Y, Level.MAX_LEVEL_SIZE),
//                BroadphaseType.AXIS_SWEEP_3_32
                BroadphaseType.DBVT
        );

        this.thread = thread;
        this.level = level;
        this.previousBlockUpdates = new HashSet<>();
        this.chunkCache = ChunkCache.create(this);
        this.terrainMap = new ConcurrentHashMap<>();
        this.setGravity(new Vector3f(0, -9.807f, 0));
        this.setAccuracy(1f/60f);
    }

    /**
     * This method performs the following steps:
     * <ul>
     *     <li>Fires world step events in {@link PhysicsSpaceEvents}.</li>
     *     <li>Steps {@link ElementRigidBody}s.</li>
     *     <li>Steps the simulation asynchronously.</li>
     *     <li>Triggers collision events.</li>
     * </ul>
     *
     * Additionally, none of the above steps execute when either the world is empty
     * (no {@link PhysicsRigidBody}s) or when the game is paused.
     *
     * @see TerrainGenerator
     * @see PhysicsSpaceEvents
     */
    public void step() {
        final var bodies = getRigidBodiesByClass(ElementRigidBody.class);

        for (var rigidBody : bodies) {
            rigidBody.updateFrame();
        }

        probe.tick(level.dimension().location().getPath(), bodies.size());

        if (!isStepping() && !isEmpty()) {
            this.stepping = true;

            if (!this.previousBlockUpdates.isEmpty()) {
                for (var rigidBody : bodies) {
                    if (!rigidBody.terrainLoadingEnabled()) {
                        continue;
                    }

                    for (var blockPos : this.previousBlockUpdates) {
                        if (rigidBody.isNear(blockPos)) {
                            rigidBody.activate();
                            break;
                        }
                    }
                }
                this.previousBlockUpdates.clear();
            }

            {
                final long t0 = System.nanoTime();
                final long a0 = Probe.alloc();
                this.chunkCache.refreshAll();
                probe.refreshNs.addAndGet(System.nanoTime() - t0);
                probe.refreshBytes.addAndGet(Probe.alloc() - a0);
            }

            // Step 3 times per tick, re-evaluating forces each step
            for (int i = 0; i < 3; ++i) {
                final int substep = i;

                // Hop threads...
                this.futures[i] = CompletableFuture.runAsync(() -> {
                    /* World Tick Event - level state only changes between ticks */
                    if (substep == 0) {
                        PhysicsSpaceEvents.TICK.invoke(this);
                    }

                    /* World Step Event */
                    PhysicsSpaceEvents.STEP.invoke(this);

                    /* Step the Simulation */
                    this.update(1/60f);
                }, getWorkerThread());
            }

            // whenComplete, not thenRun: a failing step must not leave `stepping` stuck at true,
            // which silently stops the whole space.
            CompletableFuture.allOf(futures).whenComplete((ignored, throwable) -> {
                if (throwable != null) {
                    Rayon.LOGGER.error("Physics step failed", throwable);
                }
                this.stepping = false;
            });
        }
    }

    @Override
    public void addCollisionObject(PhysicsCollisionObject collisionObject) {
        if (!collisionObject.isInWorld()) {
            if (collisionObject instanceof ElementRigidBody rigidBody) {
                PhysicsSpaceEvents.ELEMENT_ADDED.invoke(this, rigidBody);

                if (!rigidBody.isInWorld()) {
                    rigidBody.activate();
                    rigidBody.getFrame().set(
                            rigidBody.getPhysicsLocation(new Vector3f()),
                            rigidBody.getPhysicsLocation(new Vector3f()),
                            rigidBody.getPhysicsRotation(new Quaternion()),
                            rigidBody.getPhysicsRotation(new Quaternion()));
                    rigidBody.updateBoundingBox();
                }

                if (isServer() && rigidBody instanceof EntityRigidBody entityRigidBody) {
                    EntityNetworking.sendMovement(entityRigidBody);
                    EntityNetworking.sendProperties(entityRigidBody);
                }
            } else if (collisionObject instanceof TerrainRigidBody terrain) {
                this.terrainMap.put(terrain.getBlockPos(), terrain);
            }

            super.addCollisionObject(collisionObject);
        }
    }

    @Override
    public void removeCollisionObject(PhysicsCollisionObject collisionObject) {
        if (collisionObject.isInWorld()) {
            super.removeCollisionObject(collisionObject);

            if (collisionObject instanceof ElementRigidBody rigidBody) {
                PhysicsSpaceEvents.ELEMENT_REMOVED.invoke(this, rigidBody);
            } else if (collisionObject instanceof TerrainRigidBody terrain) {
                this.removeTerrainObjectAt(terrain.getBlockPos());
            }
        }
    }

    public boolean isServer() {
        return getWorkerThread().getParentExecutor() instanceof MinecraftServer;
    }

    public boolean isStepping() {
        return this.stepping;
    }

    public void doBlockUpdate(BlockPos blockPos) {
        this.previousBlockUpdates.add(SectionPos.of(blockPos));
    }

    public void wakeNearbyElementRigidBodies(BlockPos blockPos) {
        for (var rigidBody : getRigidBodiesByClass(ElementRigidBody.class)) {
            if (!rigidBody.terrainLoadingEnabled()) {
                continue;
            }

            if (rigidBody.isNear(blockPos)) {
                rigidBody.activate();
            }
        }
    }

    public Map<BlockPos, TerrainRigidBody> getTerrainMap() {
        return new HashMap<>(this.terrainMap);
    }

    public Optional<TerrainRigidBody> getTerrainObjectAt(BlockPos blockPos) {
        return Optional.ofNullable(terrainMap.get(blockPos));
    }

    public TerrainRigidBody getTerrainObjectAtOrNull(BlockPos blockPos) {
        return terrainMap.get(blockPos);
    }

    /**
     * The live terrain map. Read-only: callers outside this class must go through
     * {@link #addCollisionObject} / {@link #removeTerrainObjectAt} so the colliders follow the map.
     * {@link #getTerrainMap()} copies, which the per-tick generator cannot afford.
     */
    public Map<BlockPos, TerrainRigidBody> getTerrainMapView() {
        return Collections.unmodifiableMap(this.terrainMap);
    }

    public void removeTerrainObjectAt(BlockPos blockPos) {
        final var removed = terrainMap.remove(blockPos);

        if (removed != null) {
            this.removeCollisionObject(removed);
        }
    }

    public <T> List<T> getRigidBodiesByClass(Class<T> type) {
        var out = new ArrayList<T>();

        for (var body : getRigidBodyList()) {
            if (type.isAssignableFrom(body.getClass())) {
                out.add(type.cast(body));
            }
        }

        return out;
    }

    public Probe.Counters probe() {
        return this.probe;
    }

    public PhysicsThread getWorkerThread() {
        return this.thread;
    }

    public Level getLevel() {
        return this.level;
    }

    public ChunkCache getChunkCache() {
        return this.chunkCache;
    }

    /**
     * Libbulletjme 21.x reports contacts through {@link com.jme3.bullet.collision.ContactListener}.
     * Upstream Rayon used the older {@code addCollisionListener}/{@code distributeEvents} pair, which
     * also queued the events and delivered them once per substep; these fire inline during the step.
     * The applied impulse is no longer exposed by the manifold callback, so listeners get 0.
     */
    @Override
    public void onContactProcessed(PhysicsCollisionObject objectA, PhysicsCollisionObject objectB, long manifoldId) {
        super.onContactProcessed(objectA, objectB, manifoldId);

        /* Element on Element */
        if (objectA instanceof ElementRigidBody rigidBodyA && objectB instanceof ElementRigidBody rigidBodyB) {
            ElementCollisionEvents.ELEMENT_COLLISION.invoke(rigidBodyA.getElement(), rigidBodyB.getElement(), 0f);

        /* Block on Element */
        } else if (objectA instanceof TerrainRigidBody terrain && objectB instanceof ElementRigidBody rigidBody) {
            ElementCollisionEvents.BLOCK_COLLISION.invoke(rigidBody.getElement(), terrain, 0f);

        /* Element on Block */
        } else if (objectA instanceof ElementRigidBody rigidBody && objectB instanceof TerrainRigidBody terrain) {
            ElementCollisionEvents.BLOCK_COLLISION.invoke(rigidBody.getElement(), terrain, 0f);
        }
    }
}
