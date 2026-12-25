package io.github.ipoleksenko.pockethome.mc1122.legacyfabric;

import net.minecraft.entity.EntityCategory;
import net.minecraft.server.world.ChunkGenerator;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Pure void ChunkGenerator for MC 1.12.2 Legacy Fabric. */
public final class PocketHomeChunkGenerator1122LF implements ChunkGenerator {
    private final World world;

    public PocketHomeChunkGenerator1122LF(World world) {
        this.world = world;
    }

    @Override
    public Chunk generate(int chunkX, int chunkZ) {
        Chunk chunk = new Chunk(this.world, chunkX, chunkZ);
        Arrays.fill(chunk.getBiomeArray(), (byte) Biome.getBiomeIndex(PocketHomeBiome1122LF.INSTANCE));
        chunk.populate();
        chunk.setTerrainPopulated(true);
        chunk.setLightPopulated(true);
        return chunk;
    }

    @Override public void populate(int x, int z) {}
    @Override public boolean method_11762(Chunk chunk, int x, int z) { return false; }
    @Override public List<Biome.SpawnEntry> getSpawnEntries(EntityCategory category, BlockPos pos) { return Collections.emptyList(); }
    @Override public BlockPos method_3866(World world, String name, BlockPos pos, boolean unexplored) { return null; }
    @Override public void method_4702(Chunk chunk, int x, int z) {}
    public boolean method_14387(World world, String name, BlockPos pos) { return false; }
}
