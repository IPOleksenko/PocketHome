package io.github.ipoleksenko.pockethome.mc1122.ornithe;

import net.minecraft.entity.living.mob.MobCategory;
import net.minecraft.util.ProgressListener;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.ChunkSource;
import net.minecraft.world.chunk.WorldChunk;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Pure void ChunkSource for MC 1.8.x Ornithe. */
public final class PocketHomeChunkGenerator1122 implements ChunkSource {
    private final World world;

    public PocketHomeChunkGenerator1122(World world) {
        this.world = world;
    }

    @Override public boolean hasChunk(int chunkX, int chunkZ) { return true; }

    @Override
    public WorldChunk getChunk(int chunkX, int chunkZ) {
        WorldChunk chunk = new WorldChunk(this.world, chunkX, chunkZ);
        Arrays.fill(chunk.getBiomes(), (byte) PocketHomeBiome1122.INSTANCE.id);
        chunk.populateLight();
        return chunk;
    }

    @Override public WorldChunk getChunk(BlockPos pos) { return getChunk(pos.getX() >> 4, pos.getZ() >> 4); }
    @Override public void populateChunk(ChunkSource source, int chunkX, int chunkZ) {}
    @Override public boolean populateChunkAfterTerrain(ChunkSource source, WorldChunk chunk, int x, int z) { return false; }
    @Override public boolean save(boolean force, ProgressListener listener) { return true; }
    @Override public boolean tick() { return false; }
    @Override public boolean shouldSave() { return true; }
    @Override public String getDebugInfo() { return "PocketHomeVoid189"; }
    @Override public List getSpawnEntries(MobCategory category, BlockPos pos) { return Collections.emptyList(); }
    @Override public BlockPos findNearestStructure(World world, String name, BlockPos pos) { return null; }
    @Override public int size() { return 0; }
    @Override public void placeStructures(WorldChunk chunk, int x, int z) {}
    @Override public void flush() {}
}