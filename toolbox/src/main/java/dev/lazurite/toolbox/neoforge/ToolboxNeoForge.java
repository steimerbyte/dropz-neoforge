package dev.lazurite.toolbox.neoforge;

import dev.lazurite.toolbox.api.event.ServerEvents;
import dev.lazurite.toolbox.impl.network.LazuritePayload;
import dev.lazurite.toolbox.impl.network.PacketRegistryImpl;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * NeoForge glue for the Lazurite toolbox.
 * <p>
 * The original implementation needed mixins into {@code MinecraftServer}, {@code ServerLevel},
 * {@code ServerEntity} and {@code PlayerList} to fire its lifecycle/tick events, and into the
 * packet listeners to dispatch custom payloads. NeoForge fires the events itself and dispatches
 * registered payloads, so only the entity-callback mixins (which have no event equivalent) stay.
 */
@Mod("toolbox")
public final class ToolboxNeoForge {

    public ToolboxNeoForge(IEventBus modBus) {
        modBus.addListener(ToolboxNeoForge::registerPayloads);

        final var bus = NeoForge.EVENT_BUS;

        bus.addListener((ServerAboutToStartEvent event) -> ServerEvents.Lifecycle.LOAD_SERVER.invoke(event.getServer()));
        bus.addListener((ServerStoppingEvent event) -> ServerEvents.Lifecycle.UNLOAD_SERVER.invoke(event.getServer()));
        bus.addListener((ServerTickEvent.Pre event) -> ServerEvents.Tick.START_SERVER_TICK.invoke(event.getServer()));
        bus.addListener((ServerTickEvent.Post event) -> ServerEvents.Tick.END_SERVER_TICK.invoke(event.getServer()));

        bus.addListener((LevelEvent.Load event) -> {
            if (event.getLevel() instanceof ServerLevel level) {
                ServerEvents.Lifecycle.LOAD_LEVEL.invoke(level.getServer(), level);
            }
        });
        bus.addListener((LevelEvent.Unload event) -> {
            if (event.getLevel() instanceof ServerLevel level) {
                ServerEvents.Lifecycle.UNLOAD_LEVEL.invoke(level.getServer(), level);
            }
        });
        bus.addListener((LevelTickEvent.Pre event) -> {
            if (event.getLevel() instanceof ServerLevel level) {
                ServerEvents.Tick.START_LEVEL_TICK.invoke(level);
            }
        });
        bus.addListener((LevelTickEvent.Post event) -> {
            if (event.getLevel() instanceof ServerLevel level) {
                ServerEvents.Tick.END_LEVEL_TICK.invoke(level);
            }
        });

        bus.addListener((EntityJoinLevelEvent event) -> {
            if (!event.getLevel().isClientSide()) {
                ServerEvents.Entity.LOAD.invoke(event.getEntity());
            }
        });

        bus.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                ServerEvents.Lifecycle.JOIN.invoke(player);
            }
        });
        bus.addListener((PlayerEvent.StartTracking event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                ServerEvents.Entity.START_TRACKING.invoke(event.getTarget(), player);
            }
        });
        bus.addListener((PlayerEvent.StopTracking event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                ServerEvents.Entity.STOP_TRACKING.invoke(event.getTarget(), player);
            }
        });

        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientBridges.register(bus);
        }
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playBidirectional(
                LazuritePayload.TYPE,
                LazuritePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        PacketRegistryImpl.dispatchServerbound(payload, player);
                    } else {
                        PacketRegistryImpl.dispatchClientbound(payload);
                    }
                }));
    }
}
