package io.github.ipoleksenko.pockethome.mc1152.forge;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IWorld;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeManager;
import net.minecraft.world.biome.provider.SingleBiomeProvider;
import net.minecraft.world.biome.provider.SingleBiomeProviderSettings;
import net.minecraft.world.chunk.IChunk;
import net.minecraft.world.gen.ChunkGenerator;
import net.minecraft.world.gen.GenerationSettings;
import net.minecraft.world.gen.GenerationStage;
import net.minecraft.world.gen.Heightmap;
import net.minecraft.world.gen.WorldGenRegion;
import net.minecraft.world.gen.feature.template.TemplateManager;
import net.minecraft.world.storage.WorldInfo;
import net.minecraft.entity.EntityClassification;

import java.util.Collections;
import java.util.List;

/** Pure void ChunkGenerator for MC 1.15.2 Forge. */
public final class PocketHomeChunkGenerator extends ChunkGenerator<GenerationSettings> {
    public PocketHomeChunkGenerator(IWorld world, WorldInfo info, Biome biome) {
        super(world, new SingleBiomeProvider(new SingleBiomeProviderSettings(info).setBiome(biome)), new GenerationSettings());
    }

    @Override public void generateSurface(WorldGenRegion region, IChunk chunk) {}
    @Override public void generateCarvers(BiomeManager biomeManager, IChunk chunk, GenerationStage.Carving step) {}
    @Override public void decorate(WorldGenRegion region) {}
    @Override public void spawnMobs(WorldGenRegion region) {}
    @Override public void generateStructures(BiomeManager biomeManager, IChunk chunk, ChunkGenerator<?> generator, TemplateManager templateManager) {}
    @Override public void generateStructureStarts(IWorld world, IChunk chunk) {}
    @Override public void makeBase(IWorld world, IChunk chunk) {}
    @Override public int getGroundHeight() { return 0; }
    @Override public int getSeaLevel() { return 0; }
    @Override public int getHeight(int x, int z, Heightmap.Type type) { return 0; }
    @Override public List<Biome.SpawnListEntry> getPossibleCreatures(EntityClassification category, BlockPos pos) { return Collections.emptyList(); }
}
