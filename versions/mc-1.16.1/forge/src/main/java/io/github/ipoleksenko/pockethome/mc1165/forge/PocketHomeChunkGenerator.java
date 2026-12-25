package io.github.ipoleksenko.pockethome.mc1165.forge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityClassification;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Blockreader;
import net.minecraft.world.IBlockReader;
import net.minecraft.world.IWorld;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeManager;
import net.minecraft.world.biome.provider.SingleBiomeProvider;
import net.minecraft.world.chunk.IChunk;
import net.minecraft.world.gen.ChunkGenerator;
import net.minecraft.world.gen.GenerationStage;
import net.minecraft.world.gen.Heightmap;
import net.minecraft.world.gen.WorldGenRegion;
import net.minecraft.world.gen.feature.structure.StructureManager;
import net.minecraft.world.gen.feature.template.TemplateManager;
import net.minecraft.world.gen.settings.DimensionStructuresSettings;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

public final class PocketHomeChunkGenerator extends ChunkGenerator {
    public static final Codec<PocketHomeChunkGenerator> CODEC = RecordCodecBuilder.create(instance ->
        instance.group(Biome.field_235051_b_.fieldOf("biome").forGetter(gen -> gen.pocketBiome))
            .apply(instance, PocketHomeChunkGenerator::new)
    );
    private final Biome pocketBiome;

    public PocketHomeChunkGenerator(Biome pocketBiome) {
        super(new SingleBiomeProvider(pocketBiome), new DimensionStructuresSettings(Optional.empty(), Collections.emptyMap()));
        this.pocketBiome = pocketBiome;
    }

    @Override protected Codec<? extends ChunkGenerator> func_230347_a_() { return CODEC; }
    @Override public ChunkGenerator func_230349_a_(long seed) { return this; }
    @Override public void generateSurface(WorldGenRegion region, IChunk chunk) {}
    @Override public void func_230350_a_(long seed, BiomeManager biomeManager, IChunk chunk, GenerationStage.Carving step) {}
    @Override public void func_230351_a_(WorldGenRegion region, StructureManager structureManager) {}
    @Override public void func_230354_a_(WorldGenRegion region) {}
    @Override public void func_235954_a_(StructureManager structureManager, IChunk chunk, TemplateManager templateManager, long seed) {}
    @Override public void func_235953_a_(IWorld level, StructureManager structureManager, IChunk chunk) {}
    @Override public void func_230352_b_(IWorld level, StructureManager structureManager, IChunk chunk) {}
    @Override public int getHeight(int x, int z, Heightmap.Type type) { return 0; }
    @Override public IBlockReader func_230348_a_(int x, int z) { return new Blockreader(new BlockState[0]); }
    @Override public List<Biome.SpawnListEntry> func_230353_a_(Biome biome, StructureManager structureManager, EntityClassification category, BlockPos pos) { return Collections.emptyList(); }
}
