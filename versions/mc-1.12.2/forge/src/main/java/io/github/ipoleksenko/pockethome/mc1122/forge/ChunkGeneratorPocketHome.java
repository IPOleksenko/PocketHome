package io.github.ipoleksenko.pockethome.mc1122.forge;

import net.minecraft.entity.EnumCreatureType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.IChunkGenerator;

import java.util.Collections;
import java.util.List;

/**
 * Pure empty void IChunkGenerator for Minecraft 1.12.2 Forge.
 * Generates empty air chunks assigned exclusively to the pockethome:pockethome biome.
 */
public final class ChunkGeneratorPocketHome implements IChunkGenerator {
    private final World world;
    private final Biome pocketBiome;

    public ChunkGeneratorPocketHome(World world, Biome pocketBiome) {
        this.world = world;
        this.pocketBiome = pocketBiome;
    }

    @Override
    public Chunk generateChunk(int x, int z) {
        Chunk chunk = new Chunk(this.world, x, z);
        byte biomeId = (byte) Biome.getIdForBiome(this.pocketBiome);
        byte[] biomes = chunk.getBiomeArray();
        for (int i = 0; i < biomes.length; i++) {
            biomes[i] = biomeId;
        }
        chunk.generateSkylightMap();
        chunk.setTerrainPopulated(true);
        chunk.setLightPopulated(true);
        return chunk;
    }

    @Override
    public void populate(int x, int z) {
        // Intentionally empty: zero ores, trees, caves, structures, or decorations.
    }

    @Override
    public boolean generateStructures(Chunk chunkIn, int x, int z) {
        return false;
    }

    @Override
    public List<Biome.SpawnListEntry> getPossibleCreatures(EnumCreatureType creatureType, BlockPos pos) {
        return Collections.emptyList();
    }

    @Override
    public BlockPos getNearestStructurePos(World worldIn, String structureName, BlockPos position, boolean findUnexplored) {
        return null;
    }

    @Override
    public void recreateStructures(Chunk chunkIn, int x, int z) {
    }

    @Override
    public boolean isInsideStructure(World worldIn, String structureName, BlockPos pos) {
        return false;
    }
}
