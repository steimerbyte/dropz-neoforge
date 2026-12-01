package dev.lazurite.toolbox.impl.network;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * One payload type for every Lazurite channel: the inner {@link #channel()} selects the
 * handler in {@link PacketRegistryImpl}. Multiplexing here keeps the payload registration
 * in a single place instead of one registration per packet.
 */
public record LazuritePayload(ResourceLocation channel, byte[] data) implements CustomPacketPayload {

    public static final Type<LazuritePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("lazurite", "channel"));

    public static final StreamCodec<RegistryFriendlyByteBuf, LazuritePayload> CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, LazuritePayload::channel,
            ByteBufCodecs.BYTE_ARRAY, LazuritePayload::data,
            LazuritePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /**
     * Decodes into a buffer the handlers can read directly. The caller must {@link FriendlyByteBuf#release()} it.
     */
    public FriendlyByteBuf toBuffer() {
        return new FriendlyByteBuf(Unpooled.wrappedBuffer(this.data));
    }

    public static LazuritePayload of(ResourceLocation channel, FriendlyByteBuf buf) {
        final var data = new byte[buf.readableBytes()];
        buf.readBytes(data);
        return new LazuritePayload(channel, data);
    }
}
