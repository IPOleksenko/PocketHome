package io.github.ipoleksenko.pockethome.mc1144.ornithe;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.ChunkGenerator;
import net.minecraft.world.dimension.Dimension;
import net.minecraft.world.dimension.DimensionType;

public final class PocketHomeDimension extends Dimension {
    private final int dimId;

    public PocketHomeDimension(int dimId) {
        this.dimId = dimId;
    }

    public int getPocketDimId() { return this.dimId; }

    @Override protected void initBiomeSource() { this.hasSkyLight = true; }
    @Override public ChunkGenerator<?> createChunkGenerator() { return new PocketHomeChunkGenerator(this.world, PocketHomeMod.POCKET_BIOME); }
    @Override public BlockPos findValidSpawnPoint(ChunkPos pos, boolean check) { return new BlockPos(0, 64, 0); }
    @Override public BlockPos findValidSpawnPos(int x, int z, boolean check) { return new BlockPos(0, 64, 0); }
    @Override public float getTimeOfDay(long time, float partial) {
        double d = MathHelper.fractionalPart((double) time / 24000.0 - 0.25);
        double e = 0.5 - Math.cos(d * Math.PI) / 2.0;
        return (float) (d * 2.0 + e) / 3.0F;
    }
    @Override public boolean isNatural() { return true; }
    @Override public Vec3d getFogColor(float timeOfDay, float partial) {
        float f = MathHelper.clamp(MathHelper.cos(timeOfDay * ((float) Math.PI * 2.0F)) * 2.0F + 0.5F, 0.0F, 1.0F);
        return new Vec3d(0.7529412F * (f * 0.94F + 0.06F), 0.84705883F * (f * 0.94F + 0.06F), 1.0F * (f * 0.91F + 0.09F));
    }
    @Override public boolean hasSpawnPoint() { return true; }
    @Override public boolean isFogThick(int x, int z) { return false; }
    @Override public DimensionType getType() { return DimensionType.OVERWORLD; }
}
