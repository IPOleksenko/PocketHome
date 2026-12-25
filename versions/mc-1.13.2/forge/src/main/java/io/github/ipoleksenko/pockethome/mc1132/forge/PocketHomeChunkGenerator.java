package io.github.ipoleksenko.pockethome.mc1132.forge;

import net.minecraft.entity.EnumCreatureType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IWorld;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.provider.SingleBiomeProvider;
import net.minecraft.world.biome.provider.SingleBiomeProviderSettings;
import net.minecraft.world.chunk.IChunk;
import net.minecraft.world.gen.AbstractChunkGenerator;
import net.minecraft.world.gen.ChunkGenSettings;
import net.minecraft.world.gen.GenerationStage;
import net.minecraft.world.gen.WorldGenRegion;

import java.util.Collections;
import java.util.List;

/** Pure void ChunkGenerator for MC 1.13.2 Forge (zero Mixin). */
public final class PocketHomeChunkGenerator extends AbstractChunkGenerator<ChunkGenSettings> {
    private final ChunkGenSettings settings = new ChunkGenSettings();

    public PocketHomeChunkGenerator(IWorld world, Biome biome) {
        super(world, new SingleBiomeProvider(new SingleBiomeProviderSettings().setBiome(biome)));
    }

    @Override public void makeBase(IChunk chunk) {}
    @Override public void carve(WorldGenRegion region, GenerationStage.Carving step) {}
    @Override public void decorate(WorldGenRegion region) {}
    @Override public void spawnMobs(WorldGenRegion region) {}
    @Override public List<Biome.SpawnListEntry> getPossibleCreatures(EnumCreatureType category, BlockPos pos) { return Collections.emptyList(); }
    @Override public ChunkGenSettings getSettings() { return this.settings; }
    @Override public int spawnMobs(World world, boolean spawnHostile, boolean spawnPassive) { return 0; }
    @Override public double[] generateNoiseRegion(int x, int z) { return new double[0]; }
    @Override public int getGroundHeight() { return 0; }
    @Override public int getMaxHeight() { return 256; }
}
