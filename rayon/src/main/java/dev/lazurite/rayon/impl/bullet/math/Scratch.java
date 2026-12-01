package dev.lazurite.rayon.impl.bullet.math;

import com.jme3.math.Quaternion;

/**
 * Per-thread scratch objects for the per-frame conversion between the game's math types and the
 * engine's, so that renderers do not allocate every frame.
 */
public final class Scratch {
    private static final ThreadLocal<Quaternion> ROTATION = ThreadLocal.withInitial(Quaternion::new);

    public static Quaternion rotation() {
        return ROTATION.get();
    }

    private Scratch() { }
}
