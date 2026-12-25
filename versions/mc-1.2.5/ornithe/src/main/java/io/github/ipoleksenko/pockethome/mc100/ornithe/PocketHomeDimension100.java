package io.github.ipoleksenko.pockethome.mc100.ornithe;

import net.minecraft.world.biome.source.FixedBiomeSource;
import net.minecraft.world.chunk.ChunkCache;
import net.minecraft.world.chunk.ChunkSource;
import net.minecraft.world.chunk.storage.ChunkStorage;
import net.minecraft.world.dimension.Dimension;

/** Isolated PocketHome dimension for MC 1.2.x Ornithe. */
public final class PocketHomeDimension100 extends Dimension {
    public PocketHomeDimension100() {
        this.yeetsWater = false;
        this.noSky = false;
        this.id = 0;
    }

    @Override
    protected void initBiomeSource() {
        this.biomeSource = new FixedBiomeSource(PocketHomeBiome100.INSTANCE, 0.5F, 0.5F);
    }

    @Override
    public ChunkSource createChunkGenerator() {
        ChunkStorage chunkStorage = this.world.getStorage().getChunkStorage(this);
        return new ChunkCache(this.world, chunkStorage, new PocketHomeChunkSource100(this.world));
    }

    @Override public boolean isValidSpawnPoint(int x, int z) { return true; }
    @Override public boolean hasGround() { return false; }
    @Override public boolean hasSpawnPoint() { return true; }
    @Override public float getCloudHeight() { return 108.0F; }
}