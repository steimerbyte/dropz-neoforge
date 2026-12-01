package dev.lazurite.rayon.impl.bullet.natives;

import com.jme3.system.JmeSystem;
import com.jme3.system.NativeLibraryLoader;
import dev.lazurite.rayon.impl.Rayon;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Copies the bundled Libbulletjme natives next to the game and loads them.
 * <p>
 * The library is loaded with {@link System#load} instead of jme3's {@code NativeLibraryLoader}:
 * that loader looks for the binary inside the java library's own jar, which ships no natives, and
 * fails silently when the java.util.logging bridge is muted.
 */
public class NativeLoader {

    public static void load() {
        final var fileName = getPlatformSpecificName();
        final var nativesFolder = getGameDir().resolve("natives");
        final var destination = nativesFolder.resolve(fileName);

        try {
            Files.createDirectories(nativesFolder);

            try (InputStream resource = NativeLoader.class.getResourceAsStream("/assets/natives/" + fileName)) {
                if (resource == null) {
                    throw new IOException("native " + fileName + " is not in the mod jar");
                }

                Files.copy(resource, destination, StandardCopyOption.REPLACE_EXISTING);
            }

            Rayon.LOGGER.info("Loading bullet natives from {}", destination.toAbsolutePath());

            // Loaded from inside the physics library: System.load binds the natives to the
            // calling class's loader, and that class lives in the library's own module.
            if (!NativeLibraryLoader.loadLibbulletjme(true, nativesFolder.toFile(), "Release", "Sp")) {
                throw new IOException("NativeLibraryLoader refused " + destination);
            }
        } catch (IOException | UnsatisfiedLinkError e) {
            throw new RuntimeException("Unable to load bullet natives from " + destination, e);
        }
    }

    static Path getGameDir() {
        return FMLPaths.GAMEDIR.get();
    }

    static String getPlatformSpecificName() {
        final var platform = JmeSystem.getPlatform();

        final var name = switch (platform) {
            case Windows32, Windows64 -> "bulletjme.dll";
            case Android_ARM7, Android_ARM8, Linux_ARM32, Linux_ARM64, Linux32, Linux64 -> "libbulletjme.so";
            case MacOSX32, MacOSX64, MacOSX_ARM64 -> "libbulletjme.dylib";
            default -> throw new RuntimeException("Invalid platform " + platform);
        };

        return platform + "ReleaseSp_" + name;
    }
}
