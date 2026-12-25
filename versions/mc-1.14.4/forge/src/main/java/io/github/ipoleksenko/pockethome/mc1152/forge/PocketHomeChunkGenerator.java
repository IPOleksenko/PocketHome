package io.github.ipoleksenko.pockethome.mc1152.forge;

import net.minecraft.entity.EntityClassification;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IWorld;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.provider.SingleBiomeProvider;
import net.minecraft.world.biome.provider.SingleBiomeProviderSettings;
import net.minecraft.world.chunk.IChunk;
import net.minecraft.world.gen.ChunkGenerator;
import net.minecraft.world.gen.GenerationSettings;
import net.minecraft.world.gen.GenerationStage;
import net.minecraft.world.gen.Heightmap;
import net.minecraft.world.gen.WorldGenRegion;

import java.util.Collections;
import java.util.List;

/** Pure void ChunkGenerator for MC 1.14.4 Forge (zero Mixin). */
public final class PocketHomeChunkGenerator extends ChunkGenerator<GenerationSettings> {
    public PocketHomeChunkGenerator(IWorld world, Biome biome) {
        super(world, new SingleBiomeProvider(new SingleBiomeProviderSettings().setBiome(biome)), new GenerationSettings());
    }

    @Override public void generateSurface(IChunk chunk) {}
    @Override public void carve(IChunk chunk, GenerationStage.Carving step) {}
    @Override public void decorate(WorldGenRegion region) {}
    @Override public void spawnMobs(WorldGenRegion region) {}
    @Override public void generateStructureStarts(IWorld world, IChunk chunk) {}
    @Override public void makeBase(IWorld world, IChunk chunk) {}
    @Override public int getGroundHeight() { return 0; }
    @Override public int func_222529_a(int x, int z, Heightmap.Type type) { return 0; }
    @Override public List<Biome.SpawnListEntry> getPossibleCreatures(EntityClassification category, BlockPos pos) { return Collections.emptyList(); }
}
