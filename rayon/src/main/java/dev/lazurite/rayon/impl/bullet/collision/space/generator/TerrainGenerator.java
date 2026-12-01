package dev.lazurite.rayon.impl.bullet.collision.space.generator;

import dev.lazurite.rayon.impl.bullet.collision.space.MinecraftSpace;
import dev.lazurite.rayon.impl.bullet.collision.space.block.BlockProperty;
import dev.lazurite.rayon.impl.bullet.collision.space.cache.ChunkCache;
import dev.lazurite.rayon.impl.bullet.math.Convert;
import dev.lazurite.rayon.impl.bullet.collision.body.ElementRigidBody;
import dev.lazurite.rayon.impl.bullet.collision.body.TerrainRigidBody;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.Map;

/**
 * Used for loading blocks into the simulation so that rigid bodies can interact with them.
 * <br><br>
 * Registered on {@link dev.lazurite.rayon.api.event.collision.PhysicsSpaceEvents#TICK}, not on
 * {@code STEP}: terrain membership only changes between game ticks, so running this once per tick
 * instead of once per substep triples nothing but the work.
 * @see MinecraftSpace
 */
public class TerrainGenerator {

    public static void step(MinecraftSpace space) {
        final long t0 = System.nanoTime();
        final long a0 = dev.lazurite.rayon.impl.util.Probe.alloc();
        final var probe = space.probe();
        probe.terrainCalls.incrementAndGet();

        final var chunkCache = space.getChunkCache();
        final var terrainMap = space.getTerrainMapView();
        // Reused across ticks: the previous contents are dead once the map was read below.
        final var keep = new HashMap<BlockPos, TerrainRigidBody>();

        final var bodies = space.getRigidBodiesByClass(ElementRigidBody.class);

        for (var rigidBody : bodies) {
            if (!rigidBody.terrainLoadingEnabled() || !rigidBody.isActive()) {
                continue;
            }

            final var aabb = rigidBody.getCurrentMinecraftBoundingBox().inflate(0.5f);
            final int minX = (int) Math.floor(aabb.minX), maxX = (int) Math.floor(aabb.maxX);
            final int minY = (int) Math.floor(aabb.minY), maxY = (int) Math.floor(aabb.maxY);
            final int minZ = (int) Math.floor(aabb.minZ), maxZ = (int) Math.floor(aabb.maxZ);
            final var cursor = new BlockPos.MutableBlockPos();

            for (int x = minX; x <= maxX; x++) {
                for (int y = minY; y <= maxY; y++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        cursor.set(x, y, z);

                        final var blockData = chunkCache.getBlockDataOrNull(cursor);

                        if (blockData == null) {
                            continue;
                        }

                        final var terrain = terrainMap.get(cursor);

                        if (terrain == null) {
                            final var created = TerrainRigidBody.from(blockData);
                            space.addCollisionObject(created);
                            keep.put(created.getBlockPos(), created);
                        } else if (blockData.blockState() != terrain.getBlockState()) {
                            space.removeCollisionObject(terrain);
                            final var created = TerrainRigidBody.from(blockData);
                            space.addCollisionObject(created);
                            keep.put(created.getBlockPos(), created);
                        } else {
                            keep.put(terrain.getBlockPos(), terrain);
                        }
                    }
                }
            }
        }

        // Iterating the live view instead of a copy; removal goes through removeTerrainObjectAt,
        // which also takes the collider out of the world. CHM iterators are weak, so a missed
        // entry is simply caught on the next tick.
        for (var entry : terrainMap.entrySet()) {
            if (!keep.containsKey(entry.getKey())) {
                space.removeTerrainObjectAt(entry.getKey());
            }
        }

        probe.terrainNs.addAndGet(System.nanoTime() - t0);
        probe.terrainBytes.addAndGet(dev.lazurite.rayon.impl.util.Probe.alloc() - a0);
    }
}
