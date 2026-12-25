package io.github.ipoleksenko.pockethome.mc1122.forge;

import net.minecraft.world.biome.BiomeGenBase;

public final class BiomePocketHome extends BiomeGenBase {
    public BiomePocketHome(int biomeId) {
        super(biomeId);
        this.setBiomeName("PocketHome");
        this.setDisableRain();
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
