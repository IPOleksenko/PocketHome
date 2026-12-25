package io.github.ipoleksenko.pockethome.mc1710.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1710.legacyfabric.PocketHomeServerManager1710LF;
import net.minecraft.entity.MobSpawnerHelper;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Random;

@Mixin(MobSpawnerHelper.class)
public abstract class MobSpawnerHelperMixin {
    @Inject(method = "tickSpawners", at = @At("HEAD"), cancellable = true)
    private void pockethome$noNaturalSpawns(ServerWorld world, boolean spawnMonsters, boolean spawnAnimals, boolean spawnRare, CallbackInfoReturnable<Integer> cir) {
        if (PocketHomeServerManager1710LF.isPocketHomeWorld(world)) cir.setReturnValue(0);
    }

    @Inject(method = "spawnMobs", at = @At("HEAD"), cancellable = true)
    private static void pockethome$noPopulateMobs(World world, Biome biome, int x, int z, int dx, int dz, Random random, CallbackInfo ci) {
        if (PocketHomeServerManager1710LF.isPocketHomeWorld(world)) ci.cancel();
    }
}
