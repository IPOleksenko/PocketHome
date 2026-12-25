package io.github.ipoleksenko.pockethome.mc1122.forge;

import net.minecraft.world.DimensionType;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.biome.BiomeProviderSingle;
import net.minecraft.world.chunk.IChunkGenerator;

import java.util.UUID;

public final class WorldProviderPocketHome extends WorldProvider {
    @Override public void createBiomeProvider() {
        this.biomeProvider = new BiomeProviderSingle(PocketHomeMod.POCKET_BIOME);
        this.hasNoSky = false;
    }
    @Override public DimensionType getDimensionType() { return PocketHomeMod.POCKET_DIM_TYPE; }
    @Override public String getSaveFolder() {
        UUID owner = PocketHomeMod.getOwnerUuidForDimId(this.getDimension());
        return owner == null ? "PocketHome/unknown" : "PocketHome/" + owner.toString().toLowerCase();
    }
    @Override public IChunkGenerator createChunkGenerator() { return new ChunkGeneratorPocketHome(this.worldObj, PocketHomeMod.POCKET_BIOME); }
    @Override public boolean isSurfaceWorld() { return true; }
    @Override public boolean canRespawnHere() { return true; }
    @Override public int getAverageGroundLevel() { return 0; }
    @Override public double getHorizon() { return -64.0D; }
    @Override public double getVoidFogYFactor() { return 1.0D; }
    @Override public boolean doesXZShowFog(int x, int z) { return false; }
}
