package io.github.ipoleksenko.pockethome.mc1710.ornithe;

import io.github.ipoleksenko.pockethome.mc1710.ornithe.mixin.BiomeAccessor;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;

import java.util.Random;

/**
 * Isolated empty void biome for Minecraft 1.7.10 Ornithe.
 * Dynamically acquires a free slot in Biome.BY_ID without hardcoding a biome ID.
 */
public final class PocketHomeBiome1710 extends Biome {
    public static final PocketHomeBiome1710 INSTANCE = create();

    private static PocketHomeBiome1710 create() {
        Biome[] byId = BiomeAccessor.pockethome$getById();
        int slot = -1;
        for (int i = Math.min(127, byId.length - 1); i >= 0; i--) {
            if (byId[i] == null) {
                slot = i;
                break;
            }
        }
        if (slot < 0) {
            for (int i = byId.length - 1; i >= 0; i--) {
                if (byId[i] == null) {
                    slot = i;
                    break;
                }
            }
        }
        if (slot < 0) {
            throw new IllegalStateException("[PocketHome] No free Biome.BY_ID slot available on MC 1.7.10 Ornithe");
        }
        return new PocketHomeBiome1710(slot);
    }

    private PocketHomeBiome1710(int id) {
        super(id);
        this.setName("PocketHome");
        this.monsterEntries.clear();
        this.passiveEntries.clear();
        this.waterEntries.clear();
        this.ambientEntries.clear();
    }

    @Override
    public void decorate(World world, Random random, int x, int z) {
        // Strictly empty — zero terrain, ores, caves, trees, or third-party decoration.
    }
}
