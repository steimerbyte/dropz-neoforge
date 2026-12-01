package dev.lazurite.toolbox.impl.network;

import dev.lazurite.toolbox.api.network.PacketRegistry;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

public final class PacketRegistryImpl {
    private static final Map<ResourceLocation, Consumer<PacketRegistry.ServerboundContext>> serverboundPackets = new HashMap<>();
    private static final Map<ResourceLocation, Consumer<PacketRegistry.ClientboundContext>> clientboundPackets = new HashMap<>();

    public static void registerServerbound(ResourceLocation identifier, Consumer<PacketRegistry.ServerboundContext> packetHandler) {
        serverboundPackets.put(identifier, packetHandler);
    }

    public static void registerClientbound(ResourceLocation identifier, Consumer<PacketRegistry.ClientboundContext> packetHandler) {
        clientboundPackets.put(identifier, packetHandler);
    }

    public static Optional<Consumer<PacketRegistry.ServerboundContext>> getServerbound(ResourceLocation identifier) {
        return Optional.ofNullable(serverboundPackets.get(identifier));
    }

    public static Optional<Consumer<PacketRegistry.ClientboundContext>> getClientbound(ResourceLocation identifier) {
        return Optional.ofNullable(clientboundPackets.get(identifier));
    }

    /**
     * Server side of the multiplexed payload: no handler means the packet was never
     * announced, so it is dropped silently like an unregistered vanilla channel.
     */
    public static void dispatchServerbound(LazuritePayload payload, net.minecraft.server.level.ServerPlayer player) {
        final var handler = serverboundPackets.get(payload.channel());

        if (handler != null) {
            final var buf = payload.toBuffer();
            try {
                handler.accept(new PacketRegistry.ServerboundContext(buf, player));
            } finally {
                buf.release();
            }
        }
    }

    public static void dispatchClientbound(LazuritePayload payload) {
        final var handler = clientboundPackets.get(payload.channel());

        if (handler != null) {
            final var buf = payload.toBuffer();
            try {
                handler.accept(new PacketRegistry.ClientboundContext(buf));
            } finally {
                buf.release();
            }
        }
    }

    private PacketRegistryImpl() { }
}
