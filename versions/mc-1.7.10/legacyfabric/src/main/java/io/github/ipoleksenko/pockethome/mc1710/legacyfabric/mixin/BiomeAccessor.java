package io.github.ipoleksenko.pockethome.mc1710.legacyfabric.mixin;

import net.minecraft.world.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Biome.class)
public interface BiomeAccessor {
    @Accessor("BIOMES")
    static Biome[] pockethome$getBiomes() {
        throw new AssertionError();
    }
}
