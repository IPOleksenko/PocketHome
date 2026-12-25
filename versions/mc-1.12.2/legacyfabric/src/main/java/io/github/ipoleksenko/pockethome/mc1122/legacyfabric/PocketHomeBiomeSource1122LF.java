package io.github.ipoleksenko.pockethome.mc1122.legacyfabric;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.SingletonBiomeSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Single-biome SingletonBiomeSource always returning PocketHomeBiome1122LF. */
public final class PocketHomeBiomeSource1122LF extends SingletonBiomeSource {
    private final Biome biome;

    public PocketHomeBiomeSource1122LF(Biome biome) {
        super();
        this.biome = biome;
    }

    @Override public List<Biome> method_11532() { return Collections.singletonList(this.biome); }
    @Override public Biome method_11535(BlockPos pos) { return this.biome; }
    @Override public Biome method_11536(BlockPos pos, Biome fallback) { return this.biome; }
    @Override public float method_11533(float f, int y) { return 0.0F; }
    @Override public Biome[] method_11537(Biome[] out, int x, int z, int w, int h) {
        if (out == null || out.length < w * h) out = new Biome[w * h];
        Arrays.fill(out, 0, w * h, this.biome); return out;
    }
    @Override public Biome[] method_11540(Biome[] out, int x, int z, int w, int h) { return method_11537(out, x, z, w, h); }
    @Override public Biome[] method_11538(Biome[] out, int x, int z, int w, int h, boolean cache) { return method_11537(out, x, z, w, h); }
    @Override public boolean method_3854(int x, int z, int radius, List<Biome> biomes) { return biomes != null && biomes.contains(this.biome); }
    @Override public BlockPos method_11534(int x, int z, int radius, List<Biome> biomes, Random r) { return biomes != null && biomes.contains(this.biome) ? new BlockPos(x, 0, z) : null; }
    @Override public void method_11539() {}
    @Override public boolean method_13697() { return true; }
    @Override public Biome method_13698() { return this.biome; }
}
