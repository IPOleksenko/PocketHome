package io.github.ipoleksenko.pockethome.mc1165.fabric;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureFeatureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.StructureSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureManager;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

/** Empty void ChunkGenerator for MC 1.16-1.16.1 (Biome.SpawnerData, 4-arg createStructures). */
public final class PocketHomeChunkGenerator extends ChunkGenerator {
    public static final Codec<PocketHomeChunkGenerator> CODEC = RecordCodecBuilder.create(instance ->
        instance.group(Biome.CODEC.fieldOf("biome").forGetter(gen -> gen.pocketBiome))
            .apply(instance, PocketHomeChunkGenerator::new)
    );
    private final Biome pocketBiome;

    public PocketHomeChunkGenerator(Biome pocketBiome) {
        super(new FixedBiomeSource(pocketBiome), new StructureSettings(Optional.empty(), Collections.emptyMap()));
        this.pocketBiome = pocketBiome;
    }

    @Override protected Codec<? extends ChunkGenerator> codec() { return CODEC; }
    @Override public ChunkGenerator withSeed(long seed) { return this; }
    @Override public void buildSurfaceAndBedrock(WorldGenRegion region, ChunkAccess chunk) {}
    @Override public void applyCarvers(long seed, BiomeManager biomeManager, ChunkAccess chunk, GenerationStep.Carving step) {}
    @Override public void applyBiomeDecoration(WorldGenRegion region, StructureFeatureManager structureManager) {}
    @Override public void spawnOriginalMobs(WorldGenRegion region) {}
    @Override public void createStructures(StructureFeatureManager structureManager, ChunkAccess chunk, StructureManager templateManager, long seed) {}
    @Override public void fillFromNoise(LevelAccessor level, StructureFeatureManager structureManager, ChunkAccess chunk) {}
    @Override public int getBaseHeight(int x, int z, Heightmap.Types type) { return 0; }
    @Override public BlockGetter getBaseColumn(int x, int z) { return new NoiseColumn(new BlockState[0]); }
    @Override public List<Biome.SpawnerData> getMobsAt(Biome biome, StructureFeatureManager structureManager, MobCategory category, BlockPos pos) { return Collections.emptyList(); }
}
