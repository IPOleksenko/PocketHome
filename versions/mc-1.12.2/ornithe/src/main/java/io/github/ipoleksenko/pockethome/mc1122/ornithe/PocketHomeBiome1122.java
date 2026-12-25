package io.github.ipoleksenko.pockethome.mc1122.ornithe;

import net.minecraft.resource.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.VoidBiome;

import java.util.Random;

/**
 * Dedicated empty void biome registered under pockethome:pockethome on MC 1.12.2 Ornithe.
 */
public final class PocketHomeBiome1122 extends VoidBiome {
    public static final PocketHomeBiome1122 INSTANCE = registerSelf();

    private static PocketHomeBiome1122 registerSelf() {
        PocketHomeBiome1122 biome = new PocketHomeBiome1122();
        int freeId = -1;
        for (int i = 255; i >= 0; i--) {
            if (Biome.REGISTRY.get(i) == null) {
                freeId = i;
                break;
            }
        }
        if (freeId < 0) {
            throw new IllegalStateException("[PocketHome] No free Biome.REGISTRY ID on MC 1.12.2 Ornithe");
        }
        Biome.REGISTRY.register(freeId, new Identifier("pockethome", "pockethome"), biome);
        return biome;
    }

    private PocketHomeBiome1122() {
        super(new Biome.Settings("PocketHome"));
        this.monsterEntries.clear();
        this.passiveEntries.clear();
        this.waterEntries.clear();
        this.ambientEntries.clear();
    }

    @Override
    public void decorate(World world, Random random, BlockPos pos) {
        // Strictly empty.
    }
}
