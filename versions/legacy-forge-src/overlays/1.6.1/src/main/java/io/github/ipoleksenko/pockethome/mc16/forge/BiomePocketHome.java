package io.github.ipoleksenko.pockethome.mc16.forge;

import net.minecraft.world.biome.BiomeGenBase;

public final class BiomePocketHome extends BiomeGenBase {
    public BiomePocketHome(int biomeId) {
        super(biomeId);
        this.setBiomeName("PocketHome");
        this.rainfall = 0.0F;
        this.spawnableMonsterList.clear();
        this.spawnableCreatureList.clear();
        this.spawnableWaterCreatureList.clear();
        this.spawnableCaveCreatureList.clear();
        this.theBiomeDecorator.generateLakes = false;
    }
}
