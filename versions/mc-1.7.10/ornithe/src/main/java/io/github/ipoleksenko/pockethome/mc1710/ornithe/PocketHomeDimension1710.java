package io.github.ipoleksenko.pockethome.mc1710.ornithe;

import net.minecraft.world.biome.source.FixedBiomeSource;
import net.minecraft.world.chunk.ChunkSource;
import net.minecraft.world.dimension.Dimension;

/**
 * Isolated per-UUID Dimension for Minecraft 1.7.10 Ornithe.
 * Suppresses void fog completely while preserving open sky, sun/moon, clouds, and normal sleep cycle.
 */
public final class PocketHomeDimension1710 extends Dimension {
    public PocketHomeDimension1710(int dimId) {
        this.id = dimId;
        this.noSky = false;
        this.yeetsWater = false;
    }

    @Override
    protected void initBiomeSource() {
        this.biomeSource = new FixedBiomeSource(PocketHomeBiome1710.INSTANCE, 0.0F);
        this.noSky = false;
    }

    @Override
    public ChunkSource createChunkGenerator() {
        return new PocketHomeChunkSource1710(this.world);
    }

    @Override
    public String getName() {
        return "PocketHome";
    }

    @Override
    public boolean isNatural() {
        return true; // Beds sleep & skip night cleanly; setSpawnPoint is blocked separately.
    }

    @Override
    public boolean isValidSpawnPoint(int x, int z) {
        return true;
    }

    @Override
    public boolean hasSpawnPoint() {
        return true;
    }

    @Override
    public int getMinSpawnY() {
        return 0;
    }

    @Override
    public boolean hasGround() {
        return false;
    }

    @Override
    public boolean hasFog() {
        return false;
    }

    @Override
    public double getFogSize() {
        return 1.0D; // Eliminates void fog at Y=0.
    }

    @Override
    public boolean isFogThick(int x, int z) {
        return false;
    }
}
