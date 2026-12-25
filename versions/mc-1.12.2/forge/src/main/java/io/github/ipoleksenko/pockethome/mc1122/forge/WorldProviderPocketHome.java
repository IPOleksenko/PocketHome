package io.github.ipoleksenko.pockethome.mc1122.forge;

import net.minecraft.world.DimensionType;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.biome.BiomeProviderSingle;
import net.minecraft.world.gen.IChunkGenerator;

import java.util.UUID;

/**
 * Isolated per-UUID WorldProvider for Minecraft 1.12.2 Forge:
 * - Saves directly under saves/PocketHome/<UUID>/ via getSaveFolder()
 * - Eliminates void fog & bottom horizon darkness at Y = 0
 * - Provides normal open sky, sun, moon, clouds, and daylight cycle
 */
public final class WorldProviderPocketHome extends WorldProvider {
    @Override
    protected void init() {
        this.biomeProvider = new BiomeProviderSingle(PocketHomeMod.POCKET_BIOME);
        this.hasSkyLight = true;
    }

    @Override
    public DimensionType getDimensionType() {
        return PocketHomeMod.POCKET_DIM_TYPE;
    }

    @Override
    public String getSaveFolder() {
        UUID owner = PocketHomeMod.getOwnerUuidForDimId(this.getDimension());
        return owner == null ? "PocketHome/unknown" : "PocketHome/" + owner.toString().toLowerCase();
    }

    @Override
    public IChunkGenerator createChunkGenerator() {
        return new ChunkGeneratorPocketHome(this.world, PocketHomeMod.POCKET_BIOME);
    }

    @Override
    public boolean isSurfaceWorld() {
        return true;
    }

    @Override
    public boolean canRespawnHere() {
        return true; // Allow normal bed sleep without exploding; PlayerSetSpawnEvent prevents any spawnpoint change or reset.
    }

    @Override
    public int getAverageGroundLevel() {
        return 0;
    }

    @Override
    public double getHorizon() {
        return -64.0D; // Removes dark horizon band at Y=0.
    }

    @Override
    public double getVoidFogYFactor() {
        return 1.0D; // Completely eliminates void fog at Y=0.
    }

    @Override
    public boolean doesXZShowFog(int x, int z) {
        return false;
    }
}
