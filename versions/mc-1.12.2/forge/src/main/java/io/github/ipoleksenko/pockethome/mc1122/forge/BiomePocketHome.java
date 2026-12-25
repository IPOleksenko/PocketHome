package io.github.ipoleksenko.pockethome.mc1122.forge;

import net.minecraft.world.biome.Biome;

/**
 * Custom biome pockethome:pockethome for Minecraft 1.12.2 Forge.
 * Has zero natural entity spawners and zero precipitation.
 */
public final class BiomePocketHome extends Biome {
    public BiomePocketHome() {
        super(new BiomeProperties("PocketHome")
            .setBaseHeight(0.0F)
            .setHeightVariation(0.0F)
            .setTemperature(0.8F)
            .setRainfall(0.0F)
            .setRainDisabled());
        this.setRegistryName("pockethome", "pockethome");
        this.spawnableMonsterList.clear();
        this.spawnableCreatureList.clear();
        this.spawnableWaterCreatureList.clear();
        this.spawnableCaveCreatureList.clear();
        this.decorator.treesPerChunk = -999;
        this.decorator.flowersPerChunk = 0;
        this.decorator.grassPerChunk = 0;
        this.decorator.mushroomsPerChunk = 0;
        this.decorator.reedsPerChunk = 0;
        this.decorator.cactiPerChunk = 0;
        this.decorator.generateFalls = false;
    }
}
