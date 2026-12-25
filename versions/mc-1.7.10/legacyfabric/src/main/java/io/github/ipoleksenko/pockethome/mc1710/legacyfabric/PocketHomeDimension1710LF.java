package io.github.ipoleksenko.pockethome.mc1710.legacyfabric;

import net.minecraft.world.chunk.ChunkProvider;
import net.minecraft.world.dimension.Dimension;

/**
 * Isolated per-UUID Dimension for Minecraft 1.7.10 Legacy Fabric.
 */
public final class PocketHomeDimension1710LF extends Dimension {
    public PocketHomeDimension1710LF(int dimId) {
        this.dimensionType = dimId;
        this.hasNoSkylight = false;
        this.waterVaporizes = false;
    }

    @Override
    protected void init() {
        this.biomeSource = new PocketHomeBiomeSource1710LF(PocketHomeBiome1710LF.INSTANCE);
        this.hasNoSkylight = false;
    }

    @Override public ChunkProvider createChunkGenerator() { return new PocketHomeChunkProvider1710LF(this.world); }
    @Override public String getName() { return "PocketHome"; }
    @Override public boolean canPlayersSleep() { return true; }
    @Override public boolean isSpawnableBlock(int x, int z) { return true; }
    @Override public boolean containsWorldSpawn() { return true; }
    @Override public int getAverageYLevel() { return 0; }
    @Override public boolean hasGround() { return false; }
    @Override public boolean hasVoidFog() { return false; }
    @Override public double method_3994() { return 1.0D; }
    @Override public boolean isFogThick(int x, int z) { return false; }
}
