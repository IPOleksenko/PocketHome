package io.github.ipoleksenko.pockethome.mc1201.fabric;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureFeatureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.StructureSettings;
import net.minecraft.world.level.levelgen.blending.Blender;

import java.util.Collections;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** Empty void ChunkGenerator for MC 1.18-1.18.1 (pre-Holder, StructureSettings). */
public final class PocketHomeChunkGenerator extends ChunkGenerator {
    public static final Codec<PocketHomeChunkGenerator> CODEC = RecordCodecBuilder.create(instance ->
        instance.group(Biome.CODEC.fieldOf("biome").forGetter(gen -> () -> gen.pocketBiome))
            .apply(instance, supplier -> new PocketHomeChunkGenerator(supplier.get()))
    );
    private final Biome pocketBiome;

    public PocketHomeChunkGenerator(Biome pocketBiome) {
        super(new FixedBiomeSource(pocketBiome), new StructureSettings(Optional.empty(), Collections.emptyMap()));
        this.pocketBiome = pocketBiome;
    }

    @Override protected Codec<? extends ChunkGenerator> codec() { return CODEC; }
    @Override public ChunkGenerator withSeed(long seed) { return this; }
    @Override public Climate.Sampler climateSampler() { return (x, y, z) -> Climate.target(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F); }
    @Override public void applyCarvers(WorldGenRegion level, long seed, BiomeManager biomeManager, StructureFeatureManager structureManager, ChunkAccess chunk, GenerationStep.Carving step) {}
    @Override public void buildSurface(WorldGenRegion level, StructureFeatureManager structureManager, ChunkAccess chunk) {}
    @Override public void spawnOriginalMobs(WorldGenRegion level) {}
    @Override public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureFeatureManager structureManager) {}
    @Override public void createStructures(net.minecraft.core.RegistryAccess registryAccess, StructureFeatureManager structureManager, ChunkAccess chunk, net.minecraft.world.level.levelgen.structure.templatesystem.StructureManager templateManager, long seed) {}
    @Override public void createReferences(WorldGenLevel level, StructureFeatureManager structureManager, ChunkAccess chunk) {}
    @Override public int getGenDepth() { return 384; }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Executor executor, Blender blender, StructureFeatureManager structureManager, ChunkAccess chunk) { return CompletableFuture.completedFuture(chunk); }
    @Override public int getSeaLevel() { return -64; }
    @Override public int getMinY() { return -64; }
    @Override public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level) { return 0; }
    @Override public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level) { return new NoiseColumn(level.getMinBuildHeight(), new BlockState[0]); }
    @Override public WeightedRandomList<MobSpawnSettings.SpawnerData> getMobsAt(Biome biome, StructureFeatureManager structureManager, MobCategory category, BlockPos pos) { return WeightedRandomList.create(); }
}
