package io.github.ipoleksenko.pockethome.mc1710.legacyfabric;

import io.github.ipoleksenko.pockethome.mc1710.legacyfabric.mixin.BiomeAccessor;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;

import java.util.Random;

/**
 * Isolated empty void biome for Minecraft 1.7.10 Legacy Fabric.
 */
public final class PocketHomeBiome1710LF extends Biome {
    public static final PocketHomeBiome1710LF INSTANCE = create();

    private static PocketHomeBiome1710LF create() {
        Biome[] biomes = BiomeAccessor.pockethome$getBiomes();
        int slot = -1;
        for (int i = Math.min(127, biomes.length - 1); i >= 0; i--) {
            if (biomes[i] == null) { slot = i; break; }
        }
        if (slot < 0) {
            for (int i = biomes.length - 1; i >= 0; i--) {
                if (biomes[i] == null) { slot = i; break; }
            }
        }
        if (slot < 0) {
            throw new IllegalStateException("[PocketHome] No free Biome.BIOMES slot available on MC 1.7.10 Legacy Fabric");
        }
        return new PocketHomeBiome1710LF(slot);
    }

    private PocketHomeBiome1710LF(int id) {
        super(id);
        this.setName("PocketHome");
        this.monsterEntries.clear();
        this.passiveEntries.clear();
        this.waterEntries.clear();
        this.flyingEntries.clear();
    }

    @Override
    public void decorate(World world, Random random, int x, int z) {
        // Strictly empty void biome.
    }
}
