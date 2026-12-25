package io.github.ipoleksenko.pockethome.mc100.ornithe;

import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;

import java.util.Random;

/**
 * Isolated empty biome for PocketHome on Minecraft 1.0.0 (Ornithe).
 * Allocates an unused slot in Biome.BY_ID dynamically without hardcoding an ID.
 */
public final class PocketHomeBiome100 extends Biome {
    public static final PocketHomeBiome100 INSTANCE = create();

    private static PocketHomeBiome100 create() {
        int slot = -1;
        for (int i = Biome.BY_ID.length - 1; i >= 0; i--) {
            if (Biome.BY_ID[i] == null) {
                slot = i;
                break;
            }
        }
        if (slot < 0) {
            throw new IllegalStateException("[PocketHome] No free Biome.BY_ID slot available in MC 1.0.0");
        }
        return new PocketHomeBiome100(slot);
    }

    private PocketHomeBiome100(int id) {
        super(id);
        this.setName("PocketHome");
        this.setBaseColor(0x6C9BF5);
        this.setMutatedColor(0x6C9BF5);
        if (this.monsterEntries != null) this.monsterEntries.clear();
        if (this.passiveEntries != null) this.passiveEntries.clear();
        if (this.waterEntries != null) this.waterEntries.clear();
    }

    @Override
    public void decorate(World world, Random random, int x, int z) {
        // Strictly empty void biome — no trees, ores, flowers, water, lava, or third-party decoration.
    }

    @Override
    public float getAnimalSpawnChance() {
        return 0.0F;
    }
}
