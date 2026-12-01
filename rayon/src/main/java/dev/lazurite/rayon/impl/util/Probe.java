package dev.lazurite.rayon.impl.util;

import dev.lazurite.rayon.impl.Rayon;

import java.lang.management.ManagementFactory;
import java.util.concurrent.atomic.AtomicLong;

/**
 * TEMPORARY measurement scaffolding - deleted after the optimisation run.
 * Counts time and heap allocated by the tick paths so before/after runs are comparable.
 * One {@link Counters} per space, otherwise the three server dimensions share the totals.
 */
public final class Probe {
    private static final com.sun.management.ThreadMXBean MX =
            (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();

    public static long alloc() {
        return MX.getCurrentThreadAllocatedBytes();
    }

    public static final class Counters {
        public final AtomicLong refreshNs = new AtomicLong();
        public final AtomicLong refreshBytes = new AtomicLong();
        public final AtomicLong terrainNs = new AtomicLong();
        public final AtomicLong terrainBytes = new AtomicLong();
        public final AtomicLong terrainCalls = new AtomicLong();
        public final AtomicLong pressureNs = new AtomicLong();
        public final AtomicLong pressureBytes = new AtomicLong();
        public final AtomicLong pressureCalls = new AtomicLong();
        public final AtomicLong positions = new AtomicLong();
        public final AtomicLong newPositions = new AtomicLong();
        public final AtomicLong columns = new AtomicLong();
        public final AtomicLong getStateNs = new AtomicLong();
        public final AtomicLong fluidNs = new AtomicLong();
        public final AtomicLong bookNs = new AtomicLong();
        public final AtomicLong getDataNs = new AtomicLong();
        public final AtomicLong loadNs = new AtomicLong();
        public final AtomicLong pruneNs = new AtomicLong();
        private long lastLog = System.nanoTime();

        public void tick(String dimension, long elementBodies) {
            final long now = System.nanoTime();

            if (now - lastLog < 1_000_000_000L) {
                return;
            }

            final double seconds = (now - lastLog) / 1e9;
            lastLog = now;

            final long rNs = refreshNs.getAndSet(0);
            final long rB = refreshBytes.getAndSet(0);
            final long tNs = terrainNs.getAndSet(0);
            final long tB = terrainBytes.getAndSet(0);
            final long tCalls = terrainCalls.getAndSet(0);
            final long pNs = pressureNs.getAndSet(0);
            final long pB = pressureBytes.getAndSet(0);
            final long pCalls = pressureCalls.getAndSet(0);

            Rayon.LOGGER.info(String.format(
                    "PROBE %s bodies=%d refresh=%.3fms/%.1fKiB terrain=%.3fms/%.1fKiB (%d calls) pressure=%.3fms/%.1fKiB (%d calls) = %.1fKiB/tick total",
                    dimension, elementBodies,
                    rNs / 1e6 / seconds, rB / 1024.0 / seconds,
                    tNs / 1e6 / seconds, tB / 1024.0 / seconds, tCalls,
                    pNs / 1e6 / seconds, pB / 1024.0 / seconds, pCalls,
                    (rB + tB) / 1024.0 / seconds / 20.0)
                    + String.format(" state=%.2f book=%.2f data=%.2f load=%.2f fluid=%.2f prune=%.2f ms/s",
                        getStateNs.getAndSet(0) / 1e6 / seconds, bookNs.getAndSet(0) / 1e6 / seconds,
                        getDataNs.getAndSet(0) / 1e6 / seconds, loadNs.getAndSet(0) / 1e6 / seconds,
                        fluidNs.getAndSet(0) / 1e6 / seconds, pruneNs.getAndSet(0) / 1e6 / seconds));
        }
    }

    private Probe() { }
}
