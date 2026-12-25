package io.github.ipoleksenko.pockethome.mc2641.neoforge;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

/**
 * Pure empty void ChunkGenerator for Minecraft 26.4.1 (unobfuscated Java 25).
 * Blocks all terrain, caves, carvers, structures, features, biome decorations, and natural spawns.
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
    public void spawnOriginalMobs(WorldGenRegion level) {
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
    }

    @Override
    public CompletableFuture<ChunkAccess> createStructures(
        net.minecraft.core.HolderGetter.Provider registries,
        net.minecraft.world.level.chunk.ChunkGeneratorStructureState structureState,
        StructureManager structureManager,
        ChunkAccess chunk,
        net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templateManager,
        net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> levelKey
    ) {
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public void createReferences(WorldGenLevel level, StructureManager structureManager, ChunkAccess chunk) {
    }

    @Override
    public CompletableFuture<ChunkAccess> buildTerrain(
        ChunkAccess chunk,
        Blender blender,
        RandomState randomState,
        StructureManager structureManager,
        WorldGenRegion region,
        Set<Holder<Biome>> biomes
    ) {
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public int getGenDepth() {
        return 384;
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
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor height, RandomState randomState) {
        return new NoiseColumn(height.getMinY(), 0);
    }

    @Override
    public void addDebugScreenInfo(
        BiConsumer<String, String> info,
        RandomState randomState,
        BlockPos pos,
        SamplerContext samplerContext
    ) {
        info.accept("PocketHome", "Void Generator (pockethome:pockethome)");
    }

    public WeightedList<MobSpawnSettings.SpawnerData> getMobsAt(
        Holder<Biome> biome,
        StructureManager structureManager,
        MobCategory category,
        BlockPos pos
    ) {
        return WeightedList.of();
    }
}
