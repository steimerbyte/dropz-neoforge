package dev.lazurite.rayon.api;

import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import dev.lazurite.rayon.impl.bullet.collision.body.ElementRigidBody;
import dev.lazurite.rayon.impl.bullet.collision.body.shape.MinecraftShape;
import dev.lazurite.rayon.impl.bullet.collision.space.MinecraftSpace;
import dev.lazurite.rayon.impl.bullet.math.Convert;
import dev.lazurite.rayon.impl.bullet.math.Scratch;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

/**
 * This is the main interface you'll want to implement into your physics object. It provides
 * the basic components that a {@link PhysicsElement} needs in order to behave properly in the
 * {@link MinecraftSpace}.
 * <p>
 * The JOML overloads exist so that game code never has to reference the engine's own types
 * (a mod only sees this API, not the physics library).
 *
 * @since 1.0.0
 */
public interface PhysicsElement<T> {

    /**
     * Gets {@link ElementRigidBody} object associated with this element. You should create and
     * store this in your {@link PhysicsElement} implementation in the constructor. You're able
     * to set up the attributes and settings of your rigid body however you like that way.
     * @return the {@link ElementRigidBody}
     */
    @Nullable ElementRigidBody getRigidBody();

    /**
     * For generating a new {@link MinecraftShape.Convex}.
     * @return the newly created {@link MinecraftShape.Convex}
     */
    MinecraftShape.Convex createShape();

    /**
     * Mainly used for lerping within your renderer.
     * @param store any vector to store the output in
     * @param tickDelta the delta time between ticks
     * @return the lerped vector
     */
    default Vector3f getPhysicsLocation(Vector3f store, float tickDelta) {
        var rigidBody = getRigidBody();
        if (rigidBody == null) {
            return new Vector3f();
        }
        return rigidBody.getFrame().getLocation(store, tickDelta);
    }

    /**
     * Mainly used for lerping within your renderer.
     * @param store the quaternion to store the output in
     * @param tickDelta the delta time between ticks
     * @return the "slerped" quaternion
     */
    default Quaternion getPhysicsRotation(Quaternion store, float tickDelta) {
        var rigidBody = getRigidBody();
        if (rigidBody == null) {
            return new Quaternion();
        }
        return rigidBody.getFrame().getRotation(store, tickDelta);
    }

    /**
     * @see #getPhysicsRotation(Quaternion, float)
     */
    default Quaternionf getPhysicsRotation(Quaternionf store, float tickDelta) {
        final var scratch = Scratch.rotation();
        getPhysicsRotation(scratch, tickDelta);
        return store.set(scratch.getX(), scratch.getY(), scratch.getZ(), scratch.getW());
    }

    /**
     * Rotates the body without going through the engine's vector type.
     */
    default void setPhysicsRotation(Quaternionf rotation) {
        final var rigidBody = getRigidBody();

        if (rigidBody != null) {
            rigidBody.setPhysicsRotation(Convert.toBullet(rotation));
        }
    }

    default void setLinearVelocity(double x, double y, double z) {
        final var rigidBody = getRigidBody();

        if (rigidBody != null) {
            rigidBody.setLinearVelocity(new Vector3f((float) x, (float) y, (float) z));
        }
    }

    default void setAngularVelocity(double x, double y, double z) {
        final var rigidBody = getRigidBody();

        if (rigidBody != null) {
            rigidBody.setAngularVelocity(new Vector3f((float) x, (float) y, (float) z));
        }
    }

    /**
     * Returns the object as its generic type.
     * (e.g. {@link EntityPhysicsElement} -> {@link Entity})
     * @return this as {@link T}
     */
    @SuppressWarnings("unchecked")
    default T cast() {
        return (T) this;
    }
}
