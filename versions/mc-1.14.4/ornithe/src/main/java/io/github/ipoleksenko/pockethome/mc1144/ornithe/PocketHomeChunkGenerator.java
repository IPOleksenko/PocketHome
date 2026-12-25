package io.github.ipoleksenko.pockethome.mc1144.ornithe;

import net.minecraft.entity.living.mob.MobCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.FixedBiomeSource;
import net.minecraft.world.biome.source.settings.FixedBiomeSourceSettings;
import net.minecraft.world.chunk.AbstractChunkGenerator;
import net.minecraft.world.chunk.ChunkAccess;
import net.minecraft.world.chunk.HeightMap;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.WorldGenRegion;
import net.minecraft.world.gen.chunk.settings.BaseChunkGeneratorSettings;
import net.minecraft.world.gen.structure.template.StructureManager;

import java.util.Collections;
import java.util.List;

/** Pure void AbstractChunkGenerator for MC 1.14.4 Ornithe. */
public final class PocketHomeChunkGenerator extends AbstractChunkGenerator<BaseChunkGeneratorSettings> {
    public PocketHomeChunkGenerator(WorldAccess world, Biome biome) {
        super(world, new FixedBiomeSource(new FixedBiomeSourceSettings().setBiome(biome)), new BaseChunkGeneratorSettings());
    }

    @Override public void m_64016995(ChunkAccess chunk) {}
    @Override public void m_62068603(ChunkAccess chunk, GenerationStep.Carving step) {}
    @Override public void m_54880533(WorldGenRegion region) {}
    @Override public void m_31974134(WorldGenRegion region) {}
    @Override public void m_49110382(ChunkAccess chunk, AbstractChunkGenerator<?> gen, StructureManager mgr) {}
    @Override public void m_99640899(WorldAccess world, ChunkAccess chunk) {}
    @Override public void m_77550574(WorldAccess world, ChunkAccess chunk) {}
    @Override public int m_91293047() { return 0; }
    @Override public int m_11324881() { return 0; }
    @Override public int m_07203520(int x, int z, HeightMap.Type type) { return 0; }
    @Override public List<Biome.SpawnEntry> getSpawnEntries(MobCategory category, BlockPos pos) { return Collections.emptyList(); }
}
