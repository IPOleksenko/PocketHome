package io.github.ipoleksenko.pockethome.mc1143.fabric;

import net.minecraft.entity.EntityCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkRegion;
import net.minecraft.world.Heightmap;
import net.minecraft.world.IWorld;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.FixedBiomeSource;
import net.minecraft.world.biome.source.FixedBiomeSourceConfig;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.chunk.ChunkGeneratorConfig;
import net.minecraft.structure.StructureManager;

import java.util.Collections;
import java.util.List;

/** Pure void ChunkGenerator for MC 1.14-1.14.3 Fabric (Yarn). */
public final class PocketHomeChunkGenerator extends ChunkGenerator<ChunkGeneratorConfig> {
    public PocketHomeChunkGenerator(IWorld world, Biome biome) {
        super(world, new FixedBiomeSource(new FixedBiomeSourceConfig().setBiome(biome)), new ChunkGeneratorConfig());
    }

    @Override public void buildSurface(Chunk chunk) {}
    @Override public void carve(Chunk chunk, GenerationStep.Carver carver) {}
    @Override public void generateFeatures(ChunkRegion region) {}
    @Override public void setStructureStarts(Chunk chunk, ChunkGenerator<?> generator, StructureManager manager) {}
    @Override public void addStructureReferences(IWorld world, Chunk chunk) {}
    @Override public void populateNoise(IWorld world, Chunk chunk) {}
    @Override public int getSpawnHeight() { return 0; }
    @Override public int getSeaLevel() { return 0; }
    @Override public int getHeightOnGround(int x, int z, Heightmap.Type type) { return 0; }
    @Override public List<Biome.SpawnEntry> getEntitySpawnList(EntityCategory category, BlockPos pos) { return Collections.emptyList(); }
}
