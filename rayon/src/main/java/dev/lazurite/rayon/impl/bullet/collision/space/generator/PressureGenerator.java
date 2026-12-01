package dev.lazurite.rayon.impl.bullet.collision.space.generator;

import com.jme3.bounding.BoundingBox;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import dev.lazurite.rayon.impl.bullet.collision.body.shape.Triangle;
import dev.lazurite.rayon.impl.bullet.collision.space.MinecraftSpace;
import dev.lazurite.rayon.impl.bullet.collision.body.ElementRigidBody;
import dev.lazurite.rayon.impl.bullet.math.Convert;
import net.minecraft.core.BlockPos;

import java.util.List;

/**
 * TODO This class is messy af.
 */
public class PressureGenerator {
    public static final float STOPPING_TIME = 2; // number of time steps to apply slamming force on fluid collision

    // Fluid-Related Constants
    public static final float WATER_DENSITY = 1000f;       // kg/m^3

    // Gas-Related Constants
    public static final float AIR_DENSITY = 1.225f;           // kg/m^3
    public static final float GAS_CONSTANT = 8.3144598f;      // J/(mol·K)
    public static final float MOLAR_MASS_OF_AIR = 0.0289644f; // kg/mol
    public static final float SEA_LEVEL_PRESSURE = 101_325f;  // Pa
    public static final float TEMPERATURE = 300;              // K
    public static final int SEA_LEVEL = 62;                   // m

    public static void step(MinecraftSpace space) {
        final long t0 = System.nanoTime();
        final long a0 = dev.lazurite.rayon.impl.util.Probe.alloc();
        final var probe = space.probe();
        probe.pressureCalls.incrementAndGet();

        final var chunkCache = space.getChunkCache();
        final var timeStep = space.getAccuracy();
        final var gravity = space.getGravity(new Vector3f());

        final var location = new Vector3f();
        final var linearVelocity = new Vector3f();
        final var angularVelocity = new Vector3f();
        final var rotation = new Quaternion();

        // Per-step scratch: applied forces are copied into the native world, so one set is enough.
        final var tangentialVelocity = new Vector3f();
        final var netVelocity = new Vector3f();
        final var force = new Vector3f();
        final var stoppingForce = new Vector3f();
        final var extent = new Vector3f();
        final var identity = new Quaternion();
        final var shapeBox = new BoundingBox();
        final var blockPos = new BlockPos.MutableBlockPos();

        // No fluid columns anywhere in range means every fluid lookup below is empty: the whole
        // triangle sweep then only feeds water forces and can be skipped.
        final boolean hasFluids = !chunkCache.getFluidColumns().isEmpty();

        for (var rigidBody : space.getRigidBodiesByClass(ElementRigidBody.class)) {
            if (!rigidBody.isActive() || (rigidBody.getBuoyancyType() == ElementRigidBody.BuoyancyType.NONE && rigidBody.getDragType() == ElementRigidBody.DragType.NONE)) {
                rigidBody.getSleepTimer().reset();
                continue;
            }

            rigidBody.getPhysicsLocation(location);
            rigidBody.getLinearVelocity(linearVelocity);
            rigidBody.getAngularVelocity(angularVelocity);
            rigidBody.getPhysicsRotation(rotation);

            if (linearVelocity.length() < rigidBody.getLinearSleepingThreshold() && angularVelocity.length() < rigidBody.getAngularSleepingThreshold()) {
                if (rigidBody.getSleepTimer().get() > ElementRigidBody.SLEEP_TIME_IN_SECONDS) {
                    rigidBody.setDeactivationTime(2.0f);
                    continue;
                }
            } else {
                rigidBody.getSleepTimer().reset();
            }

            final var dragCoefficient = rigidBody.getDragCoefficient();

            if (hasFluids || rigidBody.isAirDragEnabled()) {
                final var mass = rigidBody.getMass();
                final var density = mass / rigidBody.getMinecraftShape().getVolume();

                final var triangles = rigidBody.getMinecraftShape().getTriangles(rotation);
                final int triangleCount = triangles.size();

                // Indexed by triangle order: a list lookup per triangle was an O(n) scan per hit.
                final var submerged = new boolean[triangleCount];
                final var crossSectionalAreas = new float[triangleCount];
                float totalCrossSectionalArea = 0.0f;
                int submergedCount = 0;

                if (hasFluids) {
                    for (int i = 0; i < triangleCount; i++) {
                        final var triangle = triangles.get(i);
                        final var centroid = triangle.getCentroid();
                        final var area = triangle.getArea();

                        angularVelocity.cross(centroid, tangentialVelocity); // angular velocity converted to linear parallel to edge of circle (tangential)
                        netVelocity.set(tangentialVelocity).addLocal(linearVelocity); // total linear + tangential velocity

                        if (Math.signum(netVelocity.dot(area)) == 1) {
                            final var crossSectionalArea = netVelocity.normalize().dot(area);
                            crossSectionalAreas[i] = crossSectionalArea;
                            totalCrossSectionalArea += crossSectionalArea;
                        }

                        blockPos.set(
                                (int) (location.x + centroid.x),
                                (int) (location.y + centroid.y),
                                (int) (location.z + centroid.z)
                        );

                        final var posRelativeToBlockCenter = force.set(centroid).addLocal(location).subtractLocal(blockPos.getX() + 0.5f, blockPos.getY() + 0.5f, blockPos.getZ() + 0.5f);
                        final var fluidColumn = chunkCache.getFluidColumnOrNull(blockPos);

                        if (fluidColumn != null) {
                            final var waterHeight = fluidColumn.getTop().blockPos().getY() + fluidColumn.getTopHeight(posRelativeToBlockCenter) - location.y - centroid.y;

                            if (waterHeight > 0.0f) {
                                submerged[i] = true;
                                submergedCount++;
                            }
                        }
                    }
                }

                final var addedMassAdjustment = density < 50 ? getAddedMassForceAdjustment(triangles, submerged, submergedCount, mass) : 1.0f;

                for (int i = 0; i < triangleCount; i++) {
                    final var triangle = triangles.get(i);
                    final var centroid = triangle.getCentroid();
                    final var area = triangle.getArea();

                    if (submerged[i]) {
                        blockPos.set(
                                (int) (location.x + centroid.x),
                                (int) (location.y + centroid.y),
                                (int) (location.z + centroid.z)
                        );

                        final var posRelativeToBlockCenter = force.set(centroid).addLocal(location).subtractLocal(blockPos.getX() + 0.5f, blockPos.getY() + 0.5f, blockPos.getZ() + 0.5f);

                        final var fluidColumn = chunkCache.getFluidColumnOrNull(blockPos);
                        final var waterHeight = fluidColumn == null ? 0.0f :
                                (float) fluidColumn.getTop().blockPos().getY() + fluidColumn.getTopHeight(posRelativeToBlockCenter) - location.y - centroid.y;

                        final var centreColumn = chunkCache.getFluidColumnOrNull(blockPos.set((int) location.x, (int) location.y, (int) location.z));

                        if (centreColumn != null) {
                            final var flowForce = centreColumn.getFlow();

                            if (Float.isFinite(flowForce.lengthSquared()) && flowForce.lengthSquared() > 0.0f) {
                                rigidBody.applyForce(flowForce, centroid);
                            }
                        }

                        /* Do water buoyancy */
                        if (rigidBody.isWaterBuoyancyEnabled()) {
                            /* Check to make sure the triangle centroid is actually submerged */
                            final var pressure = gravity.y * WATER_DENSITY * waterHeight;
                            final var buoyantForce = force.set(area).multLocal(pressure);

                            if (Float.isFinite(buoyantForce.lengthSquared()) && buoyantForce.lengthSquared() > 0.0f) {
                                rigidBody.applyForce(buoyantForce.multLocal(addedMassAdjustment), centroid);
                            }
                        }

                        /* Do water drag */
                        if (rigidBody.isWaterDragEnabled()) {
                            angularVelocity.cross(centroid, tangentialVelocity); // angular velocity converted to linear parallel to edge of circle (tangential)
                            netVelocity.set(tangentialVelocity).addLocal(linearVelocity); // total linear + tangential velocity

                            if (Math.signum(netVelocity.dot(area)) == 1) {
                                force.set(area).multLocal(-0.5f * dragCoefficient * WATER_DENSITY * netVelocity.lengthSquared());
                                force.multLocal(-1.0f * Math.signum(netVelocity.dot(force)));

                                /* This stopping force is how we prevent objects from entering orbit upon touching water :( */
                                stoppingForce.set(netVelocity).multLocal(-1.0f * mass * crossSectionalAreas[i] / totalCrossSectionalArea).divideLocal(timeStep);

                                /* So if the stopping force is smaller, we apply that instead. */
                                if (force.length() < stoppingForce.length()) {
                                    rigidBody.applyForce(force.multLocal(addedMassAdjustment), centroid);
                                } else {
                                    rigidBody.applyForce(stoppingForce.divideLocal(STOPPING_TIME), centroid);
                                }
                            }
                        }
                    } else {
                        // TODO this is rly borky
//                            if (rigidBody.isAirBuoyancyEnabled()) {
//                                final var pressure = (float) (SEA_LEVEL_PRESSURE * Math.exp(MOLAR_MASS_OF_AIR * gravity.y * (SEA_LEVEL - location.y - centroid.y) / (GAS_CONSTANT * TEMPERATURE)));
//                                final var buoyantForce = new Vector3f(area).multLocal(pressure);
//
//                                if (Float.isFinite(buoyantForce.lengthSquared()) && buoyantForce.lengthSquared() > 0.0f) {
//                                    rigidBody.applyForce(buoyantForce, centroid);
//                                }
//                            }

                        /* Do (complex) air drag */
                        if (rigidBody.isAirDragEnabled()) {
                            /* air_density_at_sea_level * e^(gravity * molar_mass_of_air * sea_level / (gas_constant * temperature)) */
                            /* 1.2 * e^(-9.8 * 0.0289644 * 62 / (8.3144598 * 300) */
                            final var airDensity = (float) (AIR_DENSITY * Math.exp(MOLAR_MASS_OF_AIR * gravity.y * (SEA_LEVEL - location.y - centroid.y) / (GAS_CONSTANT * TEMPERATURE)));

                            angularVelocity.cross(centroid, tangentialVelocity); // angular velocity converted to linear parallel to edge of circle (tangential)
                            netVelocity.set(tangentialVelocity).addLocal(linearVelocity); // total linear + tangential velocity

                            if (Math.signum(netVelocity.dot(area)) == 1) {
                                force.set(area).multLocal(-0.5f * dragCoefficient * airDensity * netVelocity.lengthSquared());
                                force.multLocal(-1.0f * Math.signum(netVelocity.dot(force))); // make sure all the vectors are facing the same way

                                if (Float.isFinite(force.lengthSquared()) && force.lengthSquared() > 0.0f) {
                                    rigidBody.applyForce(force, centroid);
                                }
                            }
                        }
                    }
                }
            }

            /* Do (simple) air drag */
            if (rigidBody.getDragType() == ElementRigidBody.DragType.SIMPLE) {
                final var box = rigidBody.getCollisionShape().boundingBox(extent, identity, shapeBox);
                final var area = box.getExtent(extent).lengthSquared();
                final var dragForce = force.set(linearVelocity.normalize()).multLocal(-0.5f * area * dragCoefficient * AIR_DENSITY * linearVelocity.lengthSquared());

                if (Float.isFinite(dragForce.lengthSquared()) && dragForce.lengthSquared() > 0.0f) {
                    rigidBody.applyCentralForce(dragForce);
                }
            }
        }

        probe.pressureNs.addAndGet(System.nanoTime() - t0);
        probe.pressureBytes.addAndGet(dev.lazurite.rayon.impl.util.Probe.alloc() - a0);
    }

    public static float getAddedMassForceAdjustment(List<Triangle> triangles, float mass) {
        final var n = triangles.size();
        final var sum = triangles.stream().mapToDouble(triangle -> triangle.getArea().length() * triangle.getCentroid().length()).sum();
        final var addedMass = WATER_DENSITY / (6 * n) * sum;
        return (float) (mass / (mass + addedMass));
    }

    private static float getAddedMassForceAdjustment(List<Triangle> triangles, boolean[] submerged, int submergedCount, float mass) {
        double sum = 0;

        for (int i = 0; i < submerged.length; i++) {
            if (submerged[i]) {
                final var triangle = triangles.get(i);
                sum += triangle.getArea().length() * triangle.getCentroid().length();
            }
        }

        final var addedMass = WATER_DENSITY / (6.0 * submergedCount) * sum;
        return (float) (mass / (mass + addedMass));
    }
}
