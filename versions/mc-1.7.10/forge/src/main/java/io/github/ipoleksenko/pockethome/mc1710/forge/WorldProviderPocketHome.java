package io.github.ipoleksenko.pockethome.mc1710.forge;

import net.minecraft.world.WorldProvider;
import net.minecraft.world.biome.WorldChunkManagerHell;
import net.minecraft.world.chunk.IChunkProvider;

import java.util.UUID;

/**
 * Isolated per-UUID WorldProvider for Minecraft 1.7.10 Forge:
 * - Separate save directory at saves/PocketHome/<UUID>/ via getSaveFolder()
 * - Eliminates void fog & dark horizon band at Y=0
 * - Preserves full open sky, sun, moon, clouds, and day/night cycle
 */
public final class WorldProviderPocketHome extends WorldProvider {
    @Override
    protected void registerWorldChunkManager() {
        this.worldChunkMgr = new WorldChunkManagerHell(PocketHomeMod.POCKET_BIOME, 0.0F);
        this.hasNoSky = false;
    }

    @Override
    public String getDimensionName() {
        return "PocketHome";
    }

    @Override
    public String getSaveFolder() {
        UUID owner = PocketHomeMod.getOwnerUuidForDimId(this.dimensionId);
        return owner == null ? "PocketHome/unknown" : "PocketHome/" + owner.toString().toLowerCase();
    }

    @Override
    public IChunkProvider createChunkGenerator() {
        return new ChunkProviderPocketHome(this.worldObj, PocketHomeMod.POCKET_BIOME.biomeID);
    }

    @Override
    public boolean isSurfaceWorld() {
        return true;
    }

    @Override
    public boolean canRespawnHere() {
        return true; // Allow normal bed sleep without exploding; spawnpoint snapshot guard prevents touching spawnpoint.
    }

    @Override
    public int getAverageGroundLevel() {
        return 0;
    }

    @Override
    public double getHorizon() {
        return -64.0D;
    }

    @Override
    public double getVoidFogYFactor() {
        return 1.0D; // Eliminates void fog at Y=0.
    }

    @Override
    public boolean doesXZShowFog(int x, int z) {
        return false;
    }
}
