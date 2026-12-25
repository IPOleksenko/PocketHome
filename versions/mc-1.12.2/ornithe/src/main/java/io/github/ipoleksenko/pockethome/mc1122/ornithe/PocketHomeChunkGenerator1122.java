package io.github.ipoleksenko.pockethome.mc1122.ornithe;

import net.minecraft.entity.living.mob.MobCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.ChunkGenerator;
import net.minecraft.world.chunk.WorldChunk;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Pure void ChunkGenerator for MC 1.12.2 Ornithe. */
public final class PocketHomeChunkGenerator1122 implements ChunkGenerator {
    private final World world;

    public PocketHomeChunkGenerator1122(World world) {
        this.world = world;
    }

    @Override
    public WorldChunk generateChunk(int chunkX, int chunkZ) {
        WorldChunk chunk = new WorldChunk(this.world, chunkX, chunkZ);
        Arrays.fill(chunk.getBiomes(), (byte) Biome.getId(PocketHomeBiome1122.INSTANCE));
        chunk.populateLight();
        chunk.setTerrainPopulated(true);
        chunk.setLightPopulated(true);
        return chunk;
    }

    @Override public void populateChunk(int chunkX, int chunkZ) {}
    @Override public boolean populateChunkAfterTerrain(WorldChunk chunk, int x, int z) { return false; }
    @Override public List<Biome.SpawnEntry> getSpawnEntries(MobCategory category, BlockPos pos) { return Collections.emptyList(); }
    @Override public BlockPos findNearestStructure(World world, String name, BlockPos pos, boolean unexplored) { return null; }
    @Override public void placeStructures(WorldChunk chunk, int x, int z) {}
    public boolean isInsideStructure(World world, String name, BlockPos pos) { return false; }
}
