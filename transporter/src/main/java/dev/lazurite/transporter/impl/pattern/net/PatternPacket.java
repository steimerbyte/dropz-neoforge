package dev.lazurite.transporter.impl.pattern.net;

import dev.lazurite.transporter.api.event.PatternBufferEvents;
import dev.lazurite.transporter.impl.Transporter;
import dev.lazurite.transporter.impl.buffer.PatternBufferImpl;
import dev.lazurite.transporter.impl.pattern.BufferEntry;
import dev.lazurite.transporter.impl.pattern.model.Quad;
import dev.lazurite.toolbox.api.network.ClientNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server transfer of one captured {@link BufferEntry}. Uses the toolbox channel, so no
 * loader specific networking is involved.
 */
public record PatternPacket(BufferEntry pattern) {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Transporter.MODID, "pattern");

    public void write(FriendlyByteBuf buf) {
        buf.writeEnum(pattern.getType());
        buf.writeInt(pattern.getRegistryId());
        buf.writeInt(pattern.getQuads().size());
        pattern.getQuads().forEach(quad -> quad.serialize(buf));
    }

    public void send() {
        ClientNetworking.send(ID, this::write);
    }

    public static void accept(FriendlyByteBuf buf) {
        final var entry = BufferEntry.deserialize(buf);
        ((PatternBufferImpl) Transporter.getPatternBuffer()).put(entry);
        PatternBufferEvents.BUFFER_UPDATE.invoke(entry);
    }
}
