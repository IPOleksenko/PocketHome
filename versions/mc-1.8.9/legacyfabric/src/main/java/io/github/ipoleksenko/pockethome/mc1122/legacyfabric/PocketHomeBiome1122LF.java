package io.github.ipoleksenko.pockethome.mc1122.legacyfabric;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;

import java.util.Random;

/** Isolated empty void biome for MC 1.8.x Legacy Fabric. */
public final class PocketHomeBiome1122LF extends Biome {
    public static final PocketHomeBiome1122LF INSTANCE = create();

    private static PocketHomeBiome1122LF create() {
        Biome[] biomes = Biome.getBiomes();
        int slot = -1;
        for (int i = Math.min(127, biomes.length - 1); i >= 0; i--) {
            if (biomes[i] == null) { slot = i; break; }
        }
        if (slot < 0) {
            for (int i = biomes.length - 1; i >= 0; i--) {
                if (biomes[i] == null) { slot = i; break; }
            }
        }
        if (slot < 0) throw new IllegalStateException("[PocketHome] No free Biome slot on MC 1.8.x LF");
        return new PocketHomeBiome1122LF(slot);
    }

    private PocketHomeBiome1122LF(int id) {
        super(id);
        this.setName("PocketHome");
        this.monsterEntries.clear();
        this.passiveEntries.clear();
        this.waterEntries.clear();
        this.flyingEntries.clear();
    }

    @Override public void decorate(World world, Random random, BlockPos pos) {}
}