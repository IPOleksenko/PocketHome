package io.github.ipoleksenko.pockethome.mc100.ornithe;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeLocalization;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.options.KeyBinding;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

public final class PocketHomeClient100 implements ClientModInitializer {
    public static final int VERSION_TOP_EXCLUSIVE_Y = 128;
    public static KeyBinding TOGGLE_KEY;
    private static PocketHomeConfigStore configStore;

    @Override
    public void onInitializeClient() {
        Path configDir = Paths.get("config");
        PocketHomeLocalization.loadOverrides(configDir.resolve(PocketHomeConstants.MOD_ID).resolve("lang"), "en_us");
        configStore = new PocketHomeConfigStore(configDir.resolve(PocketHomeConstants.CONFIG_FILE_NAME), VERSION_TOP_EXCLUSIVE_Y);
        try {
            configStore.loadFromDisk();
        } catch (IOException e) {
            System.err.println("[PocketHome 1.0.0] Failed loading config: " + e.getMessage());
        }
        // Touch biome static initializer early so its free ID slot is allocated consistently.
        PocketHomeBiome100 unused = PocketHomeBiome100.INSTANCE;
        System.out.println("[PocketHome] Initialized by " + PocketHomeConstants.AUTHOR
            + " (MC 1.0.0 Ornithe, biomeId=" + unused.id + ", maxBuildCap=" + (VERSION_TOP_EXCLUSIVE_Y - 7) + ")");
    }

    public static PocketHomeConfigStore getConfigStore() {
        return configStore;
    }

    public static void onWorldStarted() {
        if (configStore == null) return;
        try {
            configStore.loadFromDisk();
        } catch (IOException ignored) {
        }
        configStore.lockForActiveWorld();
    }

    public static void onWorldStopped() {
        if (configStore != null) {
            configStore.unlockAfterWorldStopped();
        }
    }
}
