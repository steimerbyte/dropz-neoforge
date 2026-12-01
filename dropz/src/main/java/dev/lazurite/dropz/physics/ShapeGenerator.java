package dev.lazurite.dropz.physics;

import dev.lazurite.transporter.api.Disassembler;
import dev.lazurite.transporter.api.pattern.Pattern;
import dev.lazurite.transporter.impl.Transporter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Builds the collision box of a dropped item.
 * <p>
 * Items are clamped to a flat slab, block items use the bounds of their model geometry. On the
 * server the geometry comes from the {@link Transporter} buffer (filled by the client), on the
 * client it is captured directly from the baked model.
 */
public final class ShapeGenerator {

    /** 0.4 x 0.4 x 0.025 m slab for every flat item sprite. */
    private static final AABB FLAT_ITEM = new AABB(-0.2, -0.2, -0.0125, 0.2, 0.2, 0.0125);

    /** Colliders are shrunk a little so neighbours do not start out interpenetrating. */
    private static final double SHRINK = 0.9;

    public static AABB create(ItemEntity itemEntity) {
        if (itemEntity.getItem().getItem() instanceof BlockItem) {
            return getRoughPatternShape(itemEntity);
        }

        return FLAT_ITEM;
    }

    public static AABB getRoughPatternShape(ItemEntity itemEntity) {
        final Level level = itemEntity.level();
        final var itemStack = itemEntity.getItem();
        final Pattern pattern;

        if (level.isClientSide()) {
            pattern = Disassembler.getItem(itemStack.getItem(), null);
        } else {
            pattern = Transporter.getPatternBuffer().getItem(BuiltInRegistries.ITEM.getId(itemStack.getItem()));
        }


        if (pattern == null) {
            // The client has not sent this item's geometry yet; the caller retries.
            return null;
        }

        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;

        for (final var quad : pattern.getQuads()) {
            for (final Vec3 point : quad.getPoints()) {
                minX = Math.min(minX, point.x);
                minY = Math.min(minY, point.y);
                minZ = Math.min(minZ, point.z);
                maxX = Math.max(maxX, point.x);
                maxY = Math.max(maxY, point.y);
                maxZ = Math.max(maxZ, point.z);
            }
        }

        if (minX > maxX) {
            return null;
        }

        return AABB.ofSize(
                new Vec3((minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2),
                (maxX - minX) * SHRINK,
                (maxY - minY) * SHRINK,
                (maxZ - minZ) * SHRINK);
    }

    private ShapeGenerator() { }
}
