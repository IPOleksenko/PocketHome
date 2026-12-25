package io.github.ipoleksenko.pockethome.mc100.ornithe;

import net.minecraft.entity.mob.MobCategory;
import net.minecraft.util.ProgressListener;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkSource;
import net.minecraft.world.chunk.WorldChunk;

import java.util.Collections;
import java.util.List;

/**
 * Pure void chunk generator for Minecraft 1.0.0 (Ornithe).
 * Produces empty 16x128x16 chunks with zero terrain, caves, ores, structures, or mobs.
 */
public final class PocketHomeChunkSource100 implements ChunkSource {
    private final World world;

    public PocketHomeChunkSource100(World world) {
        this.world = world;
    }

    @Override
    public boolean hasChunk(int chunkX, int chunkZ) {
        return true;
    }

    @Override
    public WorldChunk getChunk(int chunkX, int chunkZ) {
        byte[] blocks = new byte[32768];
        WorldChunk chunk = new WorldChunk(this.world, blocks, chunkX, chunkZ);
        chunk.populateLight();
        return chunk;
    }

    @Override
    public WorldChunk loadChunk(int chunkX, int chunkZ) {
        return this.getChunk(chunkX, chunkZ);
    }

    @Override
    public void populateChunk(ChunkSource source, int chunkX, int chunkZ) {
        // Strictly empty — blocks all natural and third-party population.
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
        return "PocketHomeVoid100";
    }

    @Override
    public List getSpawnEntries(MobCategory category, int x, int y, int z) {
        return Collections.emptyList();
    }

    @Override
    public BlockPos findNearestStructure(World world, String name, int x, int y, int z) {
        return null;
    }
}
