package dev.lazurite.rayon.impl.bullet.collision.space.generator;

import dev.lazurite.rayon.impl.bullet.collision.space.MinecraftSpace;
import dev.lazurite.rayon.impl.bullet.collision.space.cache.ChunkCache;
import dev.lazurite.rayon.impl.bullet.collision.body.ElementRigidBody;
import dev.lazurite.rayon.impl.bullet.collision.body.TerrainRigidBody;
import net.minecraft.core.BlockPos;

import java.util.HashSet;

/**
 * Used for loading blocks into the simulation so that rigid bodies can interact with them.
 * <br><br>
 * Registered on {@link dev.lazurite.rayon.api.event.collision.PhysicsSpaceEvents#TICK}, not on
 * {@code STEP}: terrain membership only changes between game ticks.
 * @see MinecraftSpace
 */
public class TerrainGenerator {

    public static void step(MinecraftSpace space) {
        final var chunkCache = space.getChunkCache();
        final var keep = new HashSet<TerrainRigidBody>();
        final var terrainMap = space.getTerrainMapView();
        final var cursor = new BlockPos.MutableBlockPos();

        for (var rigidBody : space.getRigidBodiesByClass(ElementRigidBody.class)) {
            if (!rigidBody.terrainLoadingEnabled() || !rigidBody.isActive()) {
                continue;
            }

            final var aabb = rigidBody.getCurrentMinecraftBoundingBox().inflate(0.5f);

            for (int x = (int) Math.floor(aabb.minX); x <= (int) Math.floor(aabb.maxX); x++) {
                for (int y = (int) Math.floor(aabb.minY); y <= (int) Math.floor(aabb.maxY); y++) {
                    for (int z = (int) Math.floor(aabb.minZ); z <= (int) Math.floor(aabb.maxZ); z++) {
                        cursor.set(x, y, z);

                        final ChunkCache.BlockData blockData = chunkCache.getBlockDataOrNull(cursor);

                        if (blockData == null) {
                            continue;
                        }

                        final var terrain = terrainMap.get(cursor);

                        if (terrain == null) {
                            final var created = TerrainRigidBody.from(blockData);
                            space.addCollisionObject(created);
                            keep.add(created);
                        } else if (blockData.blockState() != terrain.getBlockState()) {
                            space.removeCollisionObject(terrain);
                            final var created = TerrainRigidBody.from(blockData);
                            space.addCollisionObject(created);
                            keep.add(created);
                        } else {
                            keep.add(terrain);
                        }
                    }
                }
            }
        }

        // Iterating the live map; removal goes through removeTerrainObjectAt, which also takes the
        // collider out of the world. CHM iterators are weak, so a missed entry is caught next tick.
        final var iterator = terrainMap.entrySet().iterator();

        while (iterator.hasNext()) {
            final var entry = iterator.next();

            if (!keep.contains(entry.getValue())) {
                space.removeTerrainObjectAt(entry.getKey());
            }
        }
    }
}
