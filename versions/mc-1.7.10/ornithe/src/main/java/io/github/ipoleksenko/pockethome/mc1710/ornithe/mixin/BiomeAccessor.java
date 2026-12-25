package io.github.ipoleksenko.pockethome.mc1710.ornithe.mixin;

import net.minecraft.world.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Biome.class)
public interface BiomeAccessor {
    @Accessor("BY_ID")
    static Biome[] pockethome$getById() {
        throw new AssertionError();
    }
}
