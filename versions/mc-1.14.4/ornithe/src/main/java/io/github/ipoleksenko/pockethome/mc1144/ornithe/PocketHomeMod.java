package io.github.ipoleksenko.pockethome.mc1144.ornithe;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeLocalization;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resource.Identifier;
import net.minecraft.util.registry.Registry;
import net.minecraft.block.Blocks;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.surface.BaseSurfaceBuilderConfiguration;
import net.minecraft.world.gen.surface.SurfaceBuilder;

import java.nio.file.Path;

public final class PocketHomeMod implements ModInitializer {
    public static final int VERSION_TOP_EXCLUSIVE_Y = 256;
    public static Biome POCKET_BIOME;
    public static PocketHomeConfigStore CONFIG_STORE;
    private static volatile PocketHomeLevelManager activeLevelManager;

    public static PocketHomeLevelManager getActiveLevelManager() { return activeLevelManager; }
    public static void setActiveLevelManager(PocketHomeLevelManager mgr) { activeLevelManager = mgr; }

    @Override
    public void onInitialize() {
        Path configDir = FabricLoader.getInstance().getConfigDir();
        PocketHomeLocalization.loadOverrides(configDir.resolve(PocketHomeConstants.MOD_ID).resolve("lang"), "en_us");
        CONFIG_STORE = new PocketHomeConfigStore(configDir.resolve(PocketHomeConstants.CONFIG_FILE_NAME), VERSION_TOP_EXCLUSIVE_Y);
        try { CONFIG_STORE.loadFromDisk(); } catch (Exception e) { System.err.println("[PocketHome] Config load failed: " + e.getMessage()); }

        POCKET_BIOME = Registry.register(Registry.BIOME, new Identifier(PocketHomeConstants.MOD_ID, "pockethome"),
            new Biome(new Biome.Builder()
                .m_93942393(SurfaceBuilder.NOPE, new BaseSurfaceBuilderConfiguration(Blocks.AIR.defaultState(), Blocks.AIR.defaultState(), Blocks.AIR.defaultState()))
                .setPrecipitation(Biome.Precipitation.NONE)
                .setBiomeCategory(Biome.BiomeCategory.NONE)
                .setDepth(0.0F).setScale(0.0F).setTemperature(0.5F).setDownfall(0.0F)
                .setWaterColor(4159204).setWaterFogColor(329011)
            ) {});
        System.out.println("[PocketHome] Initialized by " + PocketHomeConstants.AUTHOR + " (MC 1.13-1.14.4 Ornithe)");
    }
}
