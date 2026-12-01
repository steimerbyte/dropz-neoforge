package dev.lazurite.dropz.util;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lazurite.dropz.Dropz;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;

public final class Config {
    public static boolean dropzEnabled = true;
    public static float yeetMultiplier = 1.0f;
    public static boolean doItemCombination = true;
    public static boolean doBuoyancy = true;

    static {
        // Must stay below the fields: read() writes the file when it is missing, and a reader that
        // runs before the initialisers would persist zeros and disable these features on next start.
        read();
    }

    public static Path getPath() {
        return FMLPaths.CONFIGDIR.get().resolve("dropz.json");
    }

    public static void write() {
        final var path = getPath();
        final var config = new JsonObject();

        config.addProperty("yeetMultiplier", yeetMultiplier);
        config.addProperty("doItemCombination", doItemCombination);
        config.addProperty("doBuoyancy", doBuoyancy);

        try {
            Files.writeString(path, config.toString());
        } catch (IOException e) {
            Dropz.LOGGER.warn("Failed to write config file at: {}", path.toAbsolutePath());
        }
    }

    public static void read() {
        final var path = getPath();

        if (!Files.exists(path)) {
            write();
            return;
        }

        try {
            final var config = JsonParser.parseReader(new InputStreamReader(Files.newInputStream(path))).getAsJsonObject();
            yeetMultiplier = config.get("yeetMultiplier").getAsFloat();
            doItemCombination = config.get("doItemCombination").getAsBoolean();
            doBuoyancy = config.get("doBuoyancy").getAsBoolean();
        } catch (IOException | RuntimeException e) {
            Dropz.LOGGER.warn("Failed to read config file at: {}", path.toAbsolutePath());
        }
    }

    private Config() { }
}
