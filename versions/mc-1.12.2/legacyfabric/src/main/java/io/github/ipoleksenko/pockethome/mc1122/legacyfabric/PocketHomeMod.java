package io.github.ipoleksenko.pockethome.mc1122.legacyfabric;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeLocalization;
import net.fabricmc.api.ModInitializer;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

public final class PocketHomeMod implements ModInitializer {
    public static final int VERSION_TOP_EXCLUSIVE_Y = 256;
    public static final String CHANNEL_TOGGLE = "pockethome:tgl";
    private static PocketHomeConfigStore configStore;

    @Override
    public void onInitialize() {
        Path configDir = Paths.get("config");
        PocketHomeLocalization.loadOverrides(configDir.resolve(PocketHomeConstants.MOD_ID).resolve("lang"), "en_us");
        configStore = new PocketHomeConfigStore(configDir.resolve(PocketHomeConstants.CONFIG_FILE_NAME), VERSION_TOP_EXCLUSIVE_Y);
        try { configStore.loadFromDisk(); } catch (IOException ignored) {}
        PocketHomeBiome1122LF unused = PocketHomeBiome1122LF.INSTANCE;
        System.out.println("[PocketHome] Initialized by " + PocketHomeConstants.AUTHOR + " (MC 1.12.2 Legacy Fabric, biome=" + unused + ")");
    }

    public static PocketHomeConfigStore getConfigStore() {
        if (configStore == null) {
            configStore = new PocketHomeConfigStore(Paths.get("config", PocketHomeConstants.CONFIG_FILE_NAME), VERSION_TOP_EXCLUSIVE_Y);
            try { configStore.loadFromDisk(); } catch (IOException ignored) {}
        }
        return configStore;
    }
}
