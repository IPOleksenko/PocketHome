package io.github.ipoleksenko.pockethome.mc1122.legacyfabric;

import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.VoidBiome;

import java.util.Random;

/** Dedicated empty void biome registered as pockethome:pockethome on MC 1.12.2 Legacy Fabric. */
public final class PocketHomeBiome1122LF extends VoidBiome {
    public static final PocketHomeBiome1122LF INSTANCE = registerSelf();

    private static PocketHomeBiome1122LF registerSelf() {
        PocketHomeBiome1122LF biome = new PocketHomeBiome1122LF();
        int freeId = -1;
        for (int i = 255; i >= 0; i--) {
            if (Biome.REGISTRY.getByRawId(i) == null) { freeId = i; break; }
        }
        if (freeId < 0) throw new IllegalStateException("[PocketHome] No free Biome.REGISTRY ID on MC 1.12.2 LF");
        Biome.REGISTRY.add(freeId, new Identifier("pockethome", "pockethome"), biome);
        return biome;
    }

    private PocketHomeBiome1122LF() {
        super(new Biome.Settings("PocketHome"));
        this.monsterEntries.clear();
        this.passiveEntries.clear();
        this.waterEntries.clear();
        this.flyingEntries.clear();
    }

    @Override public void decorate(World world, Random random, BlockPos pos) {}
}
