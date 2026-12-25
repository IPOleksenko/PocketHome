package io.github.ipoleksenko.pockethome.mc1710.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1710.legacyfabric.PocketHomeServerManager1710LF;
import net.minecraft.block.FireBlock;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
    @Inject(method = "onTick", at = @At("HEAD"), cancellable = true)
    private void pockethome$noFireTick(World world, int x, int y, int z, Random random, CallbackInfo ci) {
        if (PocketHomeServerManager1710LF.isPocketHomeWorld(world)) ci.cancel();
    }

    @Inject(method = "method_316", at = @At("HEAD"), cancellable = true)
    private void pockethome$noBurnNeighbor(World world, int x, int y, int z, int chance, Random random, int age, CallbackInfo ci) {
        if (PocketHomeServerManager1710LF.isPocketHomeWorld(world)) ci.cancel();
    }
}
