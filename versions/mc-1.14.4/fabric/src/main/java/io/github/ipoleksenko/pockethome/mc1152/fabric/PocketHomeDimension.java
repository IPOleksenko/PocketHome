package io.github.ipoleksenko.pockethome.mc1152.fabric;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.Dimension;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;

/** Empty void Dimension for MC 1.14.4 (2-arg Dimension super ctor). */
public final class PocketHomeDimension extends Dimension {
    private final DimensionType dimType;

    public PocketHomeDimension(Level level, DimensionType type) {
        super(level, type);
        this.dimType = type;
    }

    @Override public ChunkGenerator<?> createRandomLevelGenerator() {
        return new PocketHomeChunkGenerator(this.level, PocketHomeMod.POCKET_BIOME);
    }
    @Override public BlockPos getSpawnPosInChunk(ChunkPos pos, boolean checkValid) { return new BlockPos(0, 64, 0); }
    @Override public BlockPos getValidSpawnPosition(int x, int z, boolean checkValid) { return new BlockPos(0, 64, 0); }
    @Override public float getTimeOfDay(long dayTime, float partialTick) {
        double d = Mth.frac((double) dayTime / 24000.0 - 0.25);
        double e = 0.5 - Math.cos(d * Math.PI) / 2.0;
        return (float) (d * 2.0 + e) / 3.0F;
    }
    @Override public boolean isNaturalDimension() { return true; }
    @Override public Vec3 getFogColor(float timeOfDay, float partialTick) {
        float f = Mth.clamp(Mth.cos(timeOfDay * ((float) Math.PI * 2.0F)) * 2.0F + 0.5F, 0.0F, 1.0F);
        return new Vec3(0.7529412F * (f * 0.94F + 0.06F), 0.84705883F * (f * 0.94F + 0.06F), 1.0F * (f * 0.91F + 0.09F));
    }
    @Override public boolean mayRespawn() { return false; }
    @Override public boolean isFoggyAt(int x, int z) { return false; }
    @Override public DimensionType getType() { return this.dimType; }
}
