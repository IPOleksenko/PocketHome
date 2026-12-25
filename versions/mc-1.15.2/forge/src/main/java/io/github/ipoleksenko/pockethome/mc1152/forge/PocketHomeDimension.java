package io.github.ipoleksenko.pockethome.mc1152.forge;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.dimension.Dimension;
import net.minecraft.world.dimension.DimensionType;
import net.minecraft.world.gen.ChunkGenerator;

/** Empty void Dimension for MC 1.15.2 Forge. */
public final class PocketHomeDimension extends Dimension {
    private final DimensionType dimType;

    public PocketHomeDimension(World world, DimensionType type) {
        super(world, type, 0.0F);
        this.dimType = type;
    }

    @Override public ChunkGenerator<?> createChunkGenerator() {
        return new PocketHomeChunkGenerator(this.world, (net.minecraft.world.storage.WorldInfo) this.world.getWorldInfo(), PocketHomeMod.POCKET_BIOME);
    }
    @Override public BlockPos findSpawn(ChunkPos pos, boolean checkValid) { return new BlockPos(0, 64, 0); }
    @Override public BlockPos findSpawn(int x, int z, boolean checkValid) { return new BlockPos(0, 64, 0); }
    @Override public float calculateCelestialAngle(long worldTime, float partialTicks) {
        double d = MathHelper.frac((double) worldTime / 24000.0 - 0.25);
        double e = 0.5 - Math.cos(d * Math.PI) / 2.0;
        return (float) (d * 2.0 + e) / 3.0F;
    }
    @Override public boolean isSurfaceWorld() { return true; }
    @Override public Vec3d getFogColor(float celestialAngle, float partialTicks) {
        float f = MathHelper.clamp(MathHelper.cos(celestialAngle * ((float) Math.PI * 2.0F)) * 2.0F + 0.5F, 0.0F, 1.0F);
        return new Vec3d(0.7529412F * (f * 0.94F + 0.06F), 0.84705883F * (f * 0.94F + 0.06F), 1.0F * (f * 0.91F + 0.09F));
    }
    @Override public boolean canRespawnHere() { return false; }
    @Override public boolean doesXZShowFog(int x, int z) { return false; }
    @Override public DimensionType getType() { return this.dimType; }
}
