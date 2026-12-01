package dev.lazurite.toolbox.api.network;

import dev.lazurite.toolbox.impl.network.LazuritePayload;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.function.Consumer;

public interface ClientNetworking {
    static void send(ResourceLocation identifier, Consumer<FriendlyByteBuf> consumer) {
        final var buf = new FriendlyByteBuf(Unpooled.buffer());

        try {
            consumer.accept(buf);
            PacketDistributor.sendToServer(LazuritePayload.of(identifier, buf));
        } finally {
            buf.release();
        }
    }
}
