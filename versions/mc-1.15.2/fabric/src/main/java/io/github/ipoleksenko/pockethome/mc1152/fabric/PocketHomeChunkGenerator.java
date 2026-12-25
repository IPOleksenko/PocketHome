package io.github.ipoleksenko.pockethome.mc1152.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.biome.FixedBiomeSourceSettings;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.ChunkGeneratorSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureManager;

import java.util.Collections;
import java.util.List;

/** Empty void ChunkGenerator for MC 1.14.4-1.15.2 (pre-DataPack). */
public final class PocketHomeChunkGenerator extends ChunkGenerator<ChunkGeneratorSettings> {
    public PocketHomeChunkGenerator(Level level, Biome biome) {
        super(level, new FixedBiomeSource(new FixedBiomeSourceSettings(level.getLevelData()).setBiome(biome)), new ChunkGeneratorSettings());
    }

    @Override public void buildSurfaceAndBedrock(WorldGenRegion region, ChunkAccess chunk) {}
    @Override public void applyCarvers(BiomeManager biomeManager, ChunkAccess chunk, GenerationStep.Carving step) {}
    @Override public void applyBiomeDecoration(WorldGenRegion region) {}
    @Override public void spawnOriginalMobs(WorldGenRegion region) {}
    @Override public void createStructures(BiomeManager biomeManager, ChunkAccess chunk, ChunkGenerator<?> generator, StructureManager templateManager) {}
    @Override public void createReferences(LevelAccessor level, ChunkAccess chunk) {}
    @Override public void fillFromNoise(LevelAccessor level, ChunkAccess chunk) {}
    @Override public int getSpawnHeight() { return 0; }
    @Override public int getSeaLevel() { return 0; }
    @Override public int getBaseHeight(int x, int z, Heightmap.Types type) { return 0; }
    @Override public List<Biome.SpawnerData> getMobsAt(MobCategory category, BlockPos pos) { return Collections.emptyList(); }
}
