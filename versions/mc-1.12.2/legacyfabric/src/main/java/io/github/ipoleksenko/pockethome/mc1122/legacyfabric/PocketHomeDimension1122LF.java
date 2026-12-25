package io.github.ipoleksenko.pockethome.mc1122.legacyfabric;

import io.github.ipoleksenko.pockethome.core.geometry.PlatformGeometry;
import net.minecraft.server.world.ChunkGenerator;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.dimension.Dimension;
import net.minecraft.world.dimension.DimensionType;

/** Isolated per-UUID Dimension for MC 1.12.2 Legacy Fabric. */
public final class PocketHomeDimension1122LF extends Dimension {
    private final int dimId;

    public PocketHomeDimension1122LF(int dimId) {
        this.dimId = dimId;
        this.isOverworld = true;
        this.hasNoSkylight = false;
        this.waterVaporizes = false;
    }

    public int getPocketDimId() { return this.dimId; }

    @Override
    protected void init() {
        this.field_4787 = new PocketHomeBiomeSource1122LF(PocketHomeBiome1122LF.INSTANCE);
        this.isOverworld = true;
        this.hasNoSkylight = false;
    }

    @Override public ChunkGenerator getChunkGenerator() { return new PocketHomeChunkGenerator1122LF(this.world); }
    @Override public DimensionType getDimensionType() { return DimensionType.OVERWORLD; }
    @Override public boolean canPlayersSleep() { return true; }
    @Override public boolean isSpawnableBlock(int x, int z) { return true; }
    @Override public boolean containsWorldSpawn() { return true; }
    @Override public int getAverageYLevel() { return 0; }
    @Override public boolean hasGround() { return false; }
    @Override public double method_3994() { return 1.0D; }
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
