package io.github.ipoleksenko.pockethome.mc1165.forge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.entity.EntityClassification;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.DynamicRegistries;
import net.minecraft.world.Blockreader;
import net.minecraft.world.IBlockReader;
import net.minecraft.world.IWorld;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeManager;
import net.minecraft.world.biome.MobSpawnInfo;
import net.minecraft.world.biome.provider.SingleBiomeProvider;
import net.minecraft.world.chunk.IChunk;
import net.minecraft.world.gen.ChunkGenerator;
import net.minecraft.world.gen.GenerationStage;
import net.minecraft.world.gen.Heightmap;
import net.minecraft.world.gen.WorldGenRegion;
import net.minecraft.world.gen.feature.structure.StructureManager;
import net.minecraft.world.gen.feature.template.TemplateManager;
import net.minecraft.world.gen.settings.DimensionStructuresSettings;
import net.minecraft.block.BlockState;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

public final class PocketHomeChunkGenerator extends ChunkGenerator {
    public static final Codec<PocketHomeChunkGenerator> CODEC = RecordCodecBuilder.create(instance ->
        instance.group(
            Biome.CODEC.fieldOf("biome").forGetter(gen -> gen.pocketBiome)
        ).apply(instance, PocketHomeChunkGenerator::new)
    );

    private final Supplier<Biome> pocketBiome;

    public PocketHomeChunkGenerator(Supplier<Biome> pocketBiome) {
        super(new SingleBiomeProvider(pocketBiome), new DimensionStructuresSettings(Optional.empty(), Collections.emptyMap()));
        this.pocketBiome = pocketBiome;
    }

    @Override
    protected Codec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public ChunkGenerator withSeed(long seed) {
        return this;
    }

    @Override
    public void buildSurfaceAndBedrock(WorldGenRegion region, IChunk chunk) {
    }

    @Override
    public void applyCarvers(long seed, BiomeManager biomeManager, IChunk chunk, GenerationStage.Carving step) {
    }

    @Override
    public void applyBiomeDecoration(WorldGenRegion region, StructureManager structureManager) {
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
    }

    @Override
    public void createStructures(DynamicRegistries registries, StructureManager structureManager,
                                 IChunk chunk, TemplateManager templateManager, long seed) {
    }

    @Override
    public void fillFromNoise(IWorld level, StructureManager structureManager, IChunk chunk) {
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Type type) {
        return 0;
    }

    @Override
    public IBlockReader getBaseColumn(int x, int z) {
        return new Blockreader(new BlockState[0]);
    }

    @Override
    public List<MobSpawnInfo.Spawners> getMobsAt(Biome biome, StructureManager structureManager,
                                                 EntityClassification category, BlockPos pos) {
        return Collections.emptyList();
    }
}
