package dev.lazurite.dropz;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;

@Mod(Dropz.MODID)
public final class DropzNeoForge {

    public DropzNeoForge(IEventBus modBus) {
        Dropz.initialize();

        if (FMLEnvironment.dist == Dist.CLIENT) {
            DropzClient.initialize();
        }
    }
}
