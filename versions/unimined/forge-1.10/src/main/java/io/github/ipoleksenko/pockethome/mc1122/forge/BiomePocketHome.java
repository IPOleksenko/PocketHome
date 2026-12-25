package io.github.ipoleksenko.pockethome.mc1122.forge;

import net.minecraft.world.biome.Biome;

/** Custom biome pockethome:pockethome for MC 1.9-1.10.2 Forge. */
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
        this.theBiomeDecorator.treesPerChunk = -999;
        this.theBiomeDecorator.flowersPerChunk = 0;
        this.theBiomeDecorator.grassPerChunk = 0;
        this.theBiomeDecorator.mushroomsPerChunk = 0;
        this.theBiomeDecorator.reedsPerChunk = 0;
        this.theBiomeDecorator.cactiPerChunk = 0;
        this.theBiomeDecorator.generateLakes = false;
    }
}
