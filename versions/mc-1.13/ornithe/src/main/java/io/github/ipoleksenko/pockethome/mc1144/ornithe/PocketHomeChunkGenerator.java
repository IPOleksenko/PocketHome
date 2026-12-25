package io.github.ipoleksenko.pockethome.mc1144.ornithe;

import net.minecraft.entity.living.mob.MobCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.FixedBiomeSource;
import net.minecraft.world.biome.source.settings.FixedBiomeSourceSettings;
import net.minecraft.world.chunk.AbstractChunkGenerator;
import net.minecraft.world.chunk.ChunkAccess;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.WorldGenRegion;
import net.minecraft.world.gen.chunk.settings.BaseChunkGeneratorSettings;

import java.util.Collections;
import java.util.List;

/** Pure void AbstractChunkGenerator for MC 1.13-1.13.1 Ornithe (4-arg findNearestStructure). */
public final class PocketHomeChunkGenerator extends AbstractChunkGenerator<BaseChunkGeneratorSettings> {
    private final BaseChunkGeneratorSettings settings = new BaseChunkGeneratorSettings();

    public PocketHomeChunkGenerator(WorldAccess world, Biome biome) {
        super(world, new FixedBiomeSource(new FixedBiomeSourceSettings().setBiome(biome)));
    }

    @Override public void generate(ChunkAccess chunk) {}
    @Override public void carve(WorldGenRegion region, GenerationStep.Carving step) {}
    @Override public void decorate(WorldGenRegion region) {}
    @Override public void populate(WorldGenRegion region) {}
    @Override public List<Biome.SpawnEntry> getSpawnEntries(MobCategory category, BlockPos pos) { return Collections.emptyList(); }
    @Override public BlockPos findNearestStructure(World world, String name, BlockPos pos, int radius) { return null; }
    @Override public BaseChunkGeneratorSettings getSettings() { return this.settings; }
    @Override public int tickSpawners(World world, boolean spawnHostile, boolean spawnPassive) { return 0; }
    @Override public double[] getSurfaceNoise(int x, int z) { return new double[0]; }
    @Override public int getSpawnHeight() { return 0; }
    @Override public int getGenerationDepth() { return 256; }
}
