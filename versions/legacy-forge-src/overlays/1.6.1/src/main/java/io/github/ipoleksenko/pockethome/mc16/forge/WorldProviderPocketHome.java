package io.github.ipoleksenko.pockethome.mc16.forge;

import net.minecraft.world.WorldProvider;
import net.minecraft.world.biome.WorldChunkManagerHell;
import net.minecraft.world.chunk.IChunkProvider;

import java.util.UUID;

public final class WorldProviderPocketHome extends WorldProvider {
    @Override
    protected void registerWorldChunkManager() {
        this.worldChunkMgr = new WorldChunkManagerHell(PocketHomeMod.POCKET_BIOME, 0.0F, 0.0F);
        this.hasNoSky = false;
    }

    @Override public String getDimensionName() { return "PocketHome"; }

    // Forge binpatches add getSaveFolder()/getHorizon() on WorldProvider at runtime in 1.6.1-1.6.2
    public String getSaveFolder() {
        UUID owner = PocketHomeMod.getOwnerUuidForDimId(this.dimensionId);
        return owner == null ? "PocketHome/unknown" : "PocketHome/" + owner.toString().toLowerCase();
    }

    @Override public IChunkProvider createChunkGenerator() { return new ChunkProviderPocketHome(this.worldObj, PocketHomeMod.POCKET_BIOME.biomeID); }
    @Override public boolean isSurfaceWorld() { return true; }
    @Override public boolean canRespawnHere() { return true; }
    @Override public int getAverageGroundLevel() { return 0; }
    public double getHorizon() { return -64.0D; }
    @Override public double getVoidFogYFactor() { return 1.0D; }
    @Override public boolean doesXZShowFog(int x, int z) { return false; }
}
