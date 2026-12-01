package dev.lazurite.rayon.impl.bullet.thread.util;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;

public class ClientUtil {

    public static boolean isClient() {
        return FMLEnvironment.dist == Dist.CLIENT;
    }

    public static boolean isPaused() {
        if (isClient()) {
            return Minecraft.getInstance().isPaused();
        }

        return false;
    }

    public static boolean isConnectedToServer() {
        if (isClient()) {
            return Minecraft.getInstance().getConnection() != null;
        }

        return false;
    }
}
