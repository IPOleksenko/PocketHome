package io.github.ipoleksenko.pockethome.mc1710.legacyfabric;

import net.minecraft.util.math.Vec3i;
import net.minecraft.world.LayeredBiomeSource;
import net.minecraft.world.biome.Biome;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Single-biome LayeredBiomeSource always returning PocketHomeBiome1710LF.
 */
public final class PocketHomeBiomeSource1710LF extends LayeredBiomeSource {
    private final Biome biome;

    public PocketHomeBiomeSource1710LF(Biome biome) {
        super();
        this.biome = biome;
    }

    @Override
    public List getBiomes() {
        return Collections.singletonList(this.biome);
    }

    @Override
    public Biome method_3853(int x, int z) {
        return this.biome;
    }

    @Override
    public float[] method_3856(float[] out, int x, int z, int w, int h) {
        if (out == null || out.length < w * h) out = new float[w * h];
        Arrays.fill(out, 0, w * h, 0.0F);
        return out;
    }

    @Override
    public Biome[] method_3857(Biome[] out, int x, int z, int w, int h) {
        if (out == null || out.length < w * h) out = new Biome[w * h];
        Arrays.fill(out, 0, w * h, this.biome);
        return out;
    }

    @Override
    public Biome[] method_3861(Biome[] out, int x, int z, int w, int h) {
        return method_3857(out, x, z, w, h);
    }

    @Override
    public Biome[] method_3858(Biome[] out, int x, int z, int w, int h, boolean cache) {
        return method_3857(out, x, z, w, h);
    }

    @Override
    public Vec3i method_3855(int x, int z, int radius, List biomes, Random random) {
        return biomes != null && biomes.contains(this.biome) ? new Vec3i(x, 0, z) : null;
    }

    @Override
    public boolean isValid(int x, int z, int radius, List biomes) {
        return biomes != null && biomes.contains(this.biome);
    }

    @Override
    public void method_3859() {
    }
}
