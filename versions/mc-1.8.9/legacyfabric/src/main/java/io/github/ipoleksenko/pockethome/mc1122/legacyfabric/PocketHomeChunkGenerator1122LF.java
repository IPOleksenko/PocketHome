package io.github.ipoleksenko.pockethome.mc1122.legacyfabric;

import net.minecraft.entity.EntityCategory;
import net.minecraft.util.ProgressListener;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Pure void ChunkProvider for MC 1.8.x Legacy Fabric. */
public final class PocketHomeChunkGenerator1122LF implements ChunkProvider {
    private final World world;

    public PocketHomeChunkGenerator1122LF(World world) {
        this.world = world;
    }

    @Override public boolean chunkExists(int x, int z) { return true; }

    @Override
    public Chunk getChunk(int x, int z) {
        Chunk chunk = new Chunk(this.world, x, z);
        Arrays.fill(chunk.getBiomeArray(), (byte) PocketHomeBiome1122LF.INSTANCE.id);
        chunk.method_3922();
        chunk.setTerrainPopulated(true);
        chunk.setLightPopulated(true);
        return chunk;
    }

    @Override public Chunk getChunk(BlockPos pos) { return getChunk(pos.getX() >> 4, pos.getZ() >> 4); }
    @Override public void decorateChunk(ChunkProvider provider, int x, int z) {}
    @Override public boolean isChunkModified(ChunkProvider provider, Chunk chunk, int x, int z) { return false; }
    @Override public boolean saveChunks(boolean saveAll, ProgressListener progress) { return true; }
    @Override public boolean tickChunks() { return false; }
    @Override public boolean isSavingEnabled() { return true; }
    @Override public String getChunkProviderName() { return "PocketHomeVoid189LF"; }
    @Override public List getSpawnEntries(EntityCategory category, BlockPos pos) { return Collections.emptyList(); }
    @Override public BlockPos getNearestStructurePos(World world, String name, BlockPos pos) { return null; }
    @Override public int getLoadedChunksCount() { return 0; }
    @Override public void handleInitialLoad(Chunk chunk, int x, int z) {}
    @Override public void flushChunks() {}
}