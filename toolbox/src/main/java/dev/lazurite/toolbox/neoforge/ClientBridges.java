package dev.lazurite.toolbox.neoforge;

import dev.lazurite.toolbox.api.event.ClientEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Bridges the client half of {@link ClientEvents} onto NeoForge's client events. Only loaded on
 * the physical client (see {@link ToolboxNeoForge}).
 */
final class ClientBridges {

    static void register(IEventBus bus) {
        bus.addListener((ClientTickEvent.Pre event) -> ClientEvents.Tick.START_CLIENT_TICK.invoke(Minecraft.getInstance()));
        bus.addListener((ClientTickEvent.Post event) -> ClientEvents.Tick.END_CLIENT_TICK.invoke(Minecraft.getInstance()));

        bus.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> {
            final var client = Minecraft.getInstance();
            ClientEvents.Lifecycle.PRE_LOGIN.invoke(client);
            ClientEvents.Lifecycle.POST_LOGIN.invoke(client, client.level, client.player);
        });
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut event) ->
                ClientEvents.Lifecycle.DISCONNECT.invoke(Minecraft.getInstance(), Minecraft.getInstance().level));

        bus.addListener((LevelEvent.Load event) -> {
            if (event.getLevel() instanceof ClientLevel level) {
                ClientEvents.Lifecycle.LOAD_LEVEL.invoke(Minecraft.getInstance(), level);
            }
        });
        bus.addListener((LevelTickEvent.Pre event) -> {
            if (event.getLevel() instanceof ClientLevel level) {
                ClientEvents.Tick.START_LEVEL_TICK.invoke(level);
            }
        });
        bus.addListener((LevelTickEvent.Post event) -> {
            if (event.getLevel() instanceof ClientLevel level) {
                ClientEvents.Tick.END_LEVEL_TICK.invoke(level);
            }
        });

        bus.addListener((RenderLevelStageEvent event) -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                ClientEvents.Render.BEFORE_DEBUG.invoke(
                        event.getPoseStack(), event.getCamera(), Minecraft.getInstance().level,
                        event.getPartialTick().getGameTimeDeltaPartialTick(false));
            }
        });
    }

    private ClientBridges() { }
}
