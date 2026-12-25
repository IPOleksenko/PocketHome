package io.github.ipoleksenko.pockethome.mc1122.ornithe;

import io.github.ipoleksenko.pockethome.mc1122.ornithe.mixin.BiomeAccessor;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;

import java.util.Random;

/** Isolated empty void biome for MC 1.8.x Ornithe. */
public final class PocketHomeBiome1122 extends Biome {
    public static final PocketHomeBiome1122 INSTANCE = create();

    private static PocketHomeBiome1122 create() {
        Biome[] byId = BiomeAccessor.pockethome$getById();
        int slot = -1;
        for (int i = Math.min(127, byId.length - 1); i >= 0; i--) {
            if (byId[i] == null) { slot = i; break; }
        }
        if (slot < 0) {
            for (int i = byId.length - 1; i >= 0; i--) {
                if (byId[i] == null) { slot = i; break; }
            }
        }
        if (slot < 0) throw new IllegalStateException("[PocketHome] No free Biome.BY_ID slot on MC 1.8.x Ornithe");
        return new PocketHomeBiome1122(slot);
    }

    private PocketHomeBiome1122(int id) {
        super(id);
        this.setName("PocketHome");
        this.monsterEntries.clear();
        this.passiveEntries.clear();
        this.waterEntries.clear();
        this.ambientEntries.clear();
    }

    @Override public void decorate(World world, Random random, BlockPos pos) {}
}