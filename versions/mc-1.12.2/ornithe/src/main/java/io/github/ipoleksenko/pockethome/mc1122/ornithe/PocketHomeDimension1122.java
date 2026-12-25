package io.github.ipoleksenko.pockethome.mc1122.ornithe;

import io.github.ipoleksenko.pockethome.core.geometry.PlatformGeometry;
import net.minecraft.world.biome.source.FixedBiomeSource;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.chunk.ChunkGenerator;
import net.minecraft.world.dimension.Dimension;
import net.minecraft.world.dimension.DimensionType;

/**
 * Isolated per-UUID Dimension for MC 1.12.2 Ornithe (no enum surgery required via DimensionTypeMixin).
 */
public final class PocketHomeDimension1122 extends Dimension {
    private final int dimId;

    public PocketHomeDimension1122(int dimId) {
        this.dimId = dimId;
        this.hasSkyLight = true;
        this.hasCeiling = false;
        this.yeetsWater = false;
    }

    public int getPocketDimId() { return this.dimId; }

    @Override
    protected void initBiomeSource() {
        this.biomeSource = new FixedBiomeSource(PocketHomeBiome1122.INSTANCE);
        this.hasSkyLight = true;
    }

    @Override public ChunkGenerator createChunkGenerator() { return new PocketHomeChunkGenerator1122(this.world); }
    @Override public DimensionType getType() { return DimensionType.OVERWORLD; }
    @Override public boolean isNatural() { return true; }
    @Override public boolean isValidSpawnPoint(int x, int z) { return true; }
    @Override public boolean hasSpawnPoint() { return true; }
    @Override public int getMinSpawnY() { return 0; }
    @Override public boolean hasGround() { return false; }
    @Override public double getFogSize() { return 1.0D; }
    @Override public boolean isFogThick(int x, int z) { return false; }

    @Override
    public WorldBorder createWorldBorder() {
        WorldBorder border = new WorldBorder();
        border.setCenter(0.0, 0.0);
        border.setSize(PlatformGeometry.borderDiameterBlocks(PocketHomeMod.getConfigStore().getActiveConfig().getBorderRadiusChunks()));
        border.setDamagePerBlock(0.0);
        return border;
    }
}
