package io.github.ipoleksenko.pockethome.mc1710.ornithe;

import net.minecraft.world.biome.source.FixedBiomeSource;
import net.minecraft.world.chunk.ChunkSource;
import net.minecraft.world.dimension.Dimension;

/** Isolated per-UUID Dimension for MC 1.6.x Ornithe (3-arg FixedBiomeSource). */
public final class PocketHomeDimension1710 extends Dimension {
    public PocketHomeDimension1710(int dimId) {
        this.id = dimId;
        this.noSky = false;
        this.yeetsWater = false;
    }

    @Override
    protected void initBiomeSource() {
        this.biomeSource = new FixedBiomeSource(PocketHomeBiome1710.INSTANCE, 0.5F, 0.5F);
        this.noSky = false;
    }

    @Override public ChunkSource createChunkGenerator() { return new PocketHomeChunkSource1710(this.world); }
    @Override public String getName() { return "PocketHome"; }
    @Override public boolean isNatural() { return true; }
    @Override public boolean isValidSpawnPoint(int x, int z) { return true; }
    @Override public boolean hasSpawnPoint() { return true; }
    @Override public int getMinSpawnY() { return 0; }
    @Override public boolean hasGround() { return false; }
    @Override public boolean hasFog() { return false; }
    @Override public double getFogSize() { return 1.0D; }
    @Override public boolean isFogThick(int x, int z) { return false; }
}