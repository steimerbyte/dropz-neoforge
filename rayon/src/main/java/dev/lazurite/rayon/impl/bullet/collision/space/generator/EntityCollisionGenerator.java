package dev.lazurite.rayon.impl.bullet.collision.space.generator;

import com.jme3.math.Vector3f;
import dev.lazurite.rayon.impl.bullet.collision.body.EntityRigidBody;
import dev.lazurite.rayon.impl.bullet.collision.space.MinecraftSpace;

/**
 * Mods should implement it on their own, with will allow for better performance
 */
public class EntityCollisionGenerator {
    public static void step(MinecraftSpace space) {
        final var location = new Vector3f();
        final var halfHeight = new Vector3f();
        final var normal = new Vector3f();
        final var force = new Vector3f();

        for (var rigidBody : space.getRigidBodiesByClass(EntityRigidBody.class)) {
            if (rigidBody.getElement().skipVanillaEntityCollisions()) {
                continue;
            }

            final var box = rigidBody.getCurrentBoundingBox();
            location.set(rigidBody.getPhysicsLocation(new Vector3f()))
                    .subtractLocal(halfHeight.set(0, -box.getYExtent(), 0));
            final var mass = rigidBody.getMass();

            final var vanillaBox = rigidBody.getCurrentMinecraftBoundingBox();

            for (var entity : space.getWorkerThread().getEntitySupplier().getInsideOf(rigidBody, vanillaBox)) {
                final var entityPos = entity.position().add(0, entity.getBoundingBox().getYsize(), 0);
                normal.set(location)
                        .subtractLocal((float) entityPos.x, (float) entityPos.y, (float) entityPos.z)
                        .multLocal(1, 0, 1)
                        .normalize();

                final var intersection = entity.getBoundingBox().intersect(vanillaBox);
                force.set(normal)
                        .multLocal((float) intersection.getSize() / (float) vanillaBox.getSize())
                        .multLocal(mass)
                        .multLocal(1, 0, 1);
                rigidBody.applyCentralImpulse(force);
            }
        }
    }
}
