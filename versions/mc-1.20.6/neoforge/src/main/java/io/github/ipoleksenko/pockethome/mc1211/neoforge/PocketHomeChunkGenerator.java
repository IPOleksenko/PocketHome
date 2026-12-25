package io.github.ipoleksenko.pockethome.mc1211.neoforge;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Strictly empty void ChunkGenerator for PocketHome.
 * Disables terrain, noise, surface rules, carvers, structures, features, biome decorations,
 * and natural mob spawns — preventing vanilla and standard third-party biome-injected generators
 * from ever running inside a PocketHome world.
 */
public final class PocketHomeChunkGenerator extends ChunkGenerator {
    public static final MapCodec<PocketHomeChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(instance ->
        instance.group(
            Biome.CODEC.fieldOf("biome").forGetter(gen -> gen.pocketBiome)
        ).apply(instance, PocketHomeChunkGenerator::new)
    );

    private final Holder<Biome> pocketBiome;

    public PocketHomeChunkGenerator(Holder<Biome> pocketBiome) {
        super(new FixedBiomeSource(pocketBiome));
        this.pocketBiome = pocketBiome;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public void applyCarvers(WorldGenRegion level, long seed, RandomState random, BiomeManager biomeManager,
                             StructureManager structureManager, ChunkAccess chunk, GenerationStep.Carving step) {
        // Intentionally empty: zero caves or carvers.
    }

    @Override
    public void buildSurface(WorldGenRegion level, StructureManager structureManager, RandomState random, ChunkAccess chunk) {
        // Intentionally empty: zero surface generation.
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion level) {
        // Intentionally empty: zero chunk-gen mob spawning.
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
        // Intentionally empty: blocks vanilla and third-party BiomeModifications / PlacedFeatures.
    }

    @Override
    public void createStructures(net.minecraft.core.RegistryAccess registryAccess,
                                 net.minecraft.world.level.chunk.ChunkGeneratorStructureState structureState,
                                 StructureManager structureManager,
                                 ChunkAccess chunk,
                                 net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templateManager) {
        // Intentionally empty: zero structures.
    }

    @Override
    public void createReferences(WorldGenLevel level, StructureManager structureManager, ChunkAccess chunk) {
        // Intentionally empty: zero structure references.
    }

    @Override
    public int getGenDepth() {
        return 384;
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(java.util.concurrent.Executor executor, Blender blender, RandomState random,
                                                        StructureManager structureManager, ChunkAccess chunk) {
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public int getSeaLevel() {
        return -64;
    }

    @Override
    public int getMinY() {
        return -64;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        return 0;
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        return new NoiseColumn(level.getMinBuildHeight(), new BlockState[0]);
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {
        info.add("PocketHome Void Generator (Biome: pockethome:pockethome)");
    }

    @Override
    public WeightedRandomList<MobSpawnSettings.SpawnerData> getMobsAt(Holder<Biome> biome, StructureManager structureManager,
                                                                      MobCategory category, BlockPos pos) {
        return WeightedRandomList.create();
    }

    public BiomeSource getPocketBiomeSource() {
        return this.biomeSource;
    }
}
