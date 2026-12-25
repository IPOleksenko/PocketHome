package io.github.ipoleksenko.pockethome.mc15.forge;

import net.minecraft.src.BiomeGenBase;

public final class BiomePocketHome extends BiomeGenBase {
    public BiomePocketHome(int biomeId) {
        super(biomeId);
        this.setBiomeName("PocketHome");
        this.rainfall = 0.0F;
        this.spawnableMonsterList.clear();
        this.spawnableCreatureList.clear();
        this.spawnableWaterCreatureList.clear();
        this.theBiomeDecorator.generateLakes = false;
    }
}