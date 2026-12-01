package dev.lazurite.rayon.neoforge;

import dev.lazurite.rayon.api.EntityPhysicsElement;
import dev.lazurite.rayon.impl.Rayon;
import dev.lazurite.rayon.impl.bullet.math.Convert;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ExplosionEvent;

@Mod(Rayon.MODID)
public final class RayonNeoForge {

    public RayonNeoForge(IEventBus modBus) {
        Rayon.intialize();

        if (FMLEnvironment.dist == Dist.CLIENT) {
            Rayon.initializeClient();
        }

        NeoForge.EVENT_BUS.addListener(RayonNeoForge::onExplosionDetonate);
    }

    /**
     * Vanilla pushes entities with a velocity change; a rigid body needs an impulse instead, so the
     * same falloff is handed to the solver. Rayon used to do this with a mixin into
     * {@code Explosion#explode} that captured the local entity list - this is the same effect
     * without touching explosion internals.
     */
    private static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        final var explosion = event.getExplosion();
        final var center = explosion.center();
        final double radius = explosion.radius();

        for (final var entity : event.getAffectedEntities()) {
            if (!EntityPhysicsElement.is(entity)) {
                continue;
            }

            final var offset = entity.position().subtract(center);
            final double distance = offset.length();

            if (distance < 1.0E-4 || distance > radius) {
                continue;
            }

            final var body = EntityPhysicsElement.get(entity).getRigidBody();
            final double falloff = 1.0 - distance / radius;
            final var impulse = offset.scale(1.0 / distance)
                    .scale(falloff * falloff * 8.0 * body.getMass());

            body.applyCentralImpulse(Convert.toBullet(impulse));
        }
    }
}
