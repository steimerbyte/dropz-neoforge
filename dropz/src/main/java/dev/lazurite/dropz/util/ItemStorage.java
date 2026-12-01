package dev.lazurite.dropz.util;

import net.minecraft.world.phys.AABB;

/**
 * Exposes the real bounding box of the item model instead of the entity's fixed 0.25 box.
 */
public interface ItemStorage {

    AABB getBox();

}
