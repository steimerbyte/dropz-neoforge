package dev.lazurite.transporter.impl;

import dev.lazurite.transporter.api.buffer.PatternBuffer;
import dev.lazurite.transporter.impl.buffer.PatternBufferImpl;
import dev.lazurite.transporter.impl.pattern.net.PatternPacket;
import dev.lazurite.toolbox.api.network.PacketRegistry;

/**
 * Entry point for Transporter. Clients capture model geometry into a {@link PatternPacket} and
 * push it to the server, which keeps it in {@link #getPatternBuffer()} so collision shapes can be
 * built without a client-side model.
 */
public final class Transporter {

    public static final String MODID = "transporter";
    private static PatternBuffer buffer;

    public static void initialize() {
        PacketRegistry.registerServerbound(PatternPacket.ID,
                context -> PatternPacket.accept(context.byteBuf()));
    }

    public static PatternBuffer getPatternBuffer() {
        if (buffer == null) {
            buffer = new PatternBufferImpl();
        }

        return buffer;
    }

    private Transporter() { }
}
