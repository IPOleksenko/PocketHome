package io.github.ipoleksenko.pockethome.mc1143.fabric;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.dimension.Dimension;
import net.minecraft.world.dimension.DimensionType;
import net.minecraft.world.gen.chunk.ChunkGenerator;

public final class PocketHomeDimension extends Dimension {
    private final DimensionType dimType;

    public PocketHomeDimension(World world, DimensionType type) {
        super(world, type);
        this.dimType = type;
    }

    @Override public ChunkGenerator<?> createChunkGenerator() { return new PocketHomeChunkGenerator(this.world, PocketHomeMod.POCKET_BIOME); }
    @Override public BlockPos getSpawningBlockInChunk(ChunkPos pos, boolean checkValid) { return new BlockPos(0, 64, 0); }
    @Override public BlockPos getTopSpawningBlockPosition(int x, int z, boolean checkValid) { return new BlockPos(0, 64, 0); }
    @Override public float getSkyAngle(long timeOfDay, float tickDelta) {
        double d = MathHelper.fractionalPart((double) timeOfDay / 24000.0 - 0.25);
        double e = 0.5 - Math.cos(d * Math.PI) / 2.0;
        return (float) (d * 2.0 + e) / 3.0F;
    }
    @Override public boolean hasVisibleSky() { return true; }
    @Override public Vec3d getFogColor(float skyAngle, float tickDelta) {
        float f = MathHelper.clamp(MathHelper.cos(skyAngle * ((float) Math.PI * 2.0F)) * 2.0F + 0.5F, 0.0F, 1.0F);
        return new Vec3d(0.7529412F * (f * 0.94F + 0.06F), 0.84705883F * (f * 0.94F + 0.06F), 1.0F * (f * 0.91F + 0.09F));
    }
    @Override public boolean canPlayersSleep() { return false; }
    @Override public boolean shouldRenderFog(int x, int z) { return false; }
    @Override public DimensionType getType() { return this.dimType; }
}
