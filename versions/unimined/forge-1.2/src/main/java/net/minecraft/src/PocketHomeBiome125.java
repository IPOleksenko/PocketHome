package net.minecraft.src;

public final class PocketHomeBiome125 extends BiomeGenBase {
    public PocketHomeBiome125(int id) {
        super(id);
        this.setBiomeName("PocketHome");
        this.rainfall = 0.0F;
        this.spawnableMonsterList.clear();
        this.spawnableCreatureList.clear();
        this.spawnableWaterCreatureList.clear();
        this.biomeDecorator.treesPerChunk = -999;
        this.biomeDecorator.flowersPerChunk = 0;
        this.biomeDecorator.grassPerChunk = 0;
        this.biomeDecorator.mushroomsPerChunk = 0;
        this.biomeDecorator.reedsPerChunk = 0;
        this.biomeDecorator.cactiPerChunk = 0;
    }
}
