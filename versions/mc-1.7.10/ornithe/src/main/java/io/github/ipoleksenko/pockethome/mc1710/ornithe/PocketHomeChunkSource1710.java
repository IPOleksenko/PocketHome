package io.github.ipoleksenko.pockethome.mc1710.ornithe;

import net.minecraft.block.Block;
import net.minecraft.entity.living.mob.MobCategory;
import net.minecraft.util.ProgressListener;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkSource;
import net.minecraft.world.chunk.WorldChunk;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Pure void ChunkSource for Minecraft 1.7.10 Ornithe.
 */
public final class PocketHomeChunkSource1710 implements ChunkSource {
    private final World world;

    public PocketHomeChunkSource1710(World world) {
        this.world = world;
    }

    @Override
    public boolean hasChunk(int chunkX, int chunkZ) {
        return true;
    }

    @Override
    public WorldChunk getChunk(int chunkX, int chunkZ) {
        WorldChunk chunk = new WorldChunk(this.world, new Block[65536], chunkX, chunkZ);
        Arrays.fill(chunk.getBiomes(), (byte) PocketHomeBiome1710.INSTANCE.id);
        chunk.populateLight();
        chunk.terrainPopulated = true;
        chunk.lightPopulated = true;
        return chunk;
    }

    @Override
    public WorldChunk loadChunk(int chunkX, int chunkZ) {
        return getChunk(chunkX, chunkZ);
    }

    @Override
    public void populateChunk(ChunkSource source, int chunkX, int chunkZ) {
        // Strictly empty.
    }

    @Override
    public boolean save(boolean force, ProgressListener listener) {
        return true;
    }

    @Override
    public boolean tick() {
        return false;
    }

    @Override
    public boolean shouldSave() {
        return true;
    }

    @Override
    public String getDebugInfo() {
        return "PocketHomeVoid1710";
    }

    @Override
    public List getSpawnEntries(MobCategory category, int x, int y, int z) {
        return Collections.emptyList();
    }

    @Override
    public BlockPos findNearestStructure(World world, String name, int x, int y, int z) {
        return null;
    }

    @Override
    public int size() {
        return 0;
    }

    @Override
    public void placeStructures(int chunkX, int chunkZ) {
    }

    @Override
    public void flush() {
    }
}
