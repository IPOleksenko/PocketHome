package io.github.ipoleksenko.pockethome.mc1132.legacyfabric;

import net.minecraft.server.world.ChunkGenerator;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.dimension.Dimension;
import net.minecraft.world.dimension.DimensionType;

public final class PocketHomeDimension extends Dimension {
    private final DimensionType dimType;

    public PocketHomeDimension(DimensionType type) {
        this.dimType = type;
    }

    @Override protected void init() { this.hasNoSkylight = false; }
    @Override public ChunkGenerator<?> method_17193() { return new PocketHomeChunkGenerator(this.world, PocketHomeMod.POCKET_BIOME); }
    @Override public BlockPos method_17191(ChunkPos pos, boolean check) { return new BlockPos(0, 64, 0); }
    @Override public BlockPos method_17190(int x, int z, boolean check) { return new BlockPos(0, 64, 0); }
    @Override public float getSkyAngle(long time, float partial) {
        double d = MathHelper.fractionalPart((double) time / 24000.0 - 0.25);
        double e = 0.5 - Math.cos(d * Math.PI) / 2.0;
        return (float) (d * 2.0 + e) / 3.0F;
    }
    @Override public boolean isOverworld() { return true; }
    @Override public Vec3d getFogColor(float timeOfDay, float partial) {
        float f = MathHelper.clamp(MathHelper.cos(timeOfDay * ((float) Math.PI * 2.0F)) * 2.0F + 0.5F, 0.0F, 1.0F);
        return new Vec3d(0.7529412F * (f * 0.94F + 0.06F), 0.84705883F * (f * 0.94F + 0.06F), 1.0F * (f * 0.91F + 0.09F));
    }
    @Override public boolean canPlayersSleep() { return true; }
    @Override public boolean containsWorldSpawn() { return false; }
    @Override public boolean isFogThick(int x, int z) { return false; }
    @Override public DimensionType method_11789() { return this.dimType; }
}
