package io.github.ipoleksenko.pockethome.mc1122.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc1122.ornithe.PocketHomeServerManager1122;
import net.minecraft.block.FireBlock;
import net.minecraft.block.state.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pockethome$noFireTick(World world, BlockPos pos, BlockState state, Random random, CallbackInfo ci) {
        if (PocketHomeServerManager1122.isPocketHomeWorld(world)) ci.cancel();
    }

    @Inject(method = "burnNeighbor", at = @At("HEAD"), cancellable = true)
    private void pockethome$noBurnNeighbor(World world, BlockPos pos, int chance, Random random, int age, CallbackInfo ci) {
        if (PocketHomeServerManager1122.isPocketHomeWorld(world)) ci.cancel();
    }
}
