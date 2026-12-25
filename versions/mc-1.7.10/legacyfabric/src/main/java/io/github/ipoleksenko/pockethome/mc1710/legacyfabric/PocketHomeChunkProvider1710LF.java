package io.github.ipoleksenko.pockethome.mc1710.legacyfabric;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityCategory;
import net.minecraft.util.ProgressListener;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Pure void ChunkProvider for Minecraft 1.7.10 Legacy Fabric.
 */
public final class PocketHomeChunkProvider1710LF implements ChunkProvider {
    private final World world;

    public PocketHomeChunkProvider1710LF(World world) {
        this.world = world;
    }

    @Override public boolean chunkExists(int x, int z) { return true; }

    @Override
    public Chunk getChunk(int x, int z) {
        Chunk chunk = new Chunk(this.world, new Block[65536], x, z);
        Arrays.fill(chunk.getBiomeArray(), (byte) PocketHomeBiome1710LF.INSTANCE.id);
        chunk.method_3922();
        chunk.terrainPopulated = true;
        chunk.lightPopulated = true;
        return chunk;
    }

    @Override public Chunk getOrGenerateChunk(int x, int z) { return getChunk(x, z); }
    @Override public void decorateChunk(ChunkProvider provider, int x, int z) {}
    @Override public boolean saveChunks(boolean saveAll, ProgressListener progress) { return true; }
    @Override public boolean tickChunks() { return false; }
    @Override public boolean isSavingEnabled() { return true; }
    @Override public String getChunkProviderName() { return "PocketHomeVoid1710LF"; }
    @Override public List method_3865(EntityCategory category, int x, int y, int z) { return Collections.emptyList(); }
    @Override public Vec3i getFeatureLocation(World world, String name, int x, int y, int z) { return null; }
    @Override public int getLoadedChunksCount() { return 0; }
    @Override public void method_4702(int x, int z) {}
    @Override public void flushChunks() {}
}
