package io.github.ipoleksenko.pockethome.mc100.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc100.ornithe.PocketHomeWorldManager100;
import net.minecraft.world.NaturalSpawner;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Random;

@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private static void pockethome$noNaturalSpawns(World world, boolean spawnMonsters, boolean spawnAnimals, CallbackInfoReturnable<Integer> cir) {
        if (PocketHomeWorldManager100.isPocketHomeWorld(world)) {
            cir.setReturnValue(0);
        }
    }

    @Inject(method = "populateChunk", at = @At("HEAD"), cancellable = true)
    private static void pockethome$noPopulateMobs(World world, Biome biome, int x, int z, int dx, int dz, Random random, CallbackInfo ci) {
        if (PocketHomeWorldManager100.isPocketHomeWorld(world)) ci.cancel();
    }
}
