package io.github.ipoleksenko.pockethome.mc1132.legacyfabric;

import net.minecraft.class_3632;
import net.minecraft.class_3633;
import net.minecraft.class_3781;
import net.minecraft.class_3782;
import net.minecraft.class_3797;
import net.minecraft.class_3801;
import net.minecraft.class_4441;
import net.minecraft.entity.EntityCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IWorld;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;

import java.util.Collections;
import java.util.List;

/** Pure void ChunkGenerator for MC 1.13.2 Legacy Fabric. */
public final class PocketHomeChunkGenerator extends class_3782<class_3797> {
    private final class_3797 config = new class_3797();

    public PocketHomeChunkGenerator(IWorld world, Biome biome) {
        super(world, new class_3632(new class_3633().method_16498(biome)));
    }

    @Override public void method_17016(class_3781 chunk) {}
    @Override public void method_17019(class_4441 region, class_3801.class_3802 step) {}
    @Override public void method_17018(class_4441 region) {}
    @Override public void method_17023(class_4441 region) {}
    @Override public List<Biome.SpawnEntry> getSpawnEntries(EntityCategory category, BlockPos pos) { return Collections.emptyList(); }
    @Override public class_3797 method_17013() { return this.config; }
    @Override public int method_17014(World world, boolean spawnHostile, boolean spawnPassive) { return 0; }
    @Override public double[] method_17027(int x, int z) { return new double[0]; }
    @Override public int method_17025() { return 0; }
}
