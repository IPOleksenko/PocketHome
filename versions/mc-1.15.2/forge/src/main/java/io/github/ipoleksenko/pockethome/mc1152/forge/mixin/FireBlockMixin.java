package io.github.ipoleksenko.pockethome.mc1152.forge.mixin;

import io.github.ipoleksenko.pockethome.mc1152.forge.PocketHomeLevelManager;
import net.minecraft.block.BlockState;
import net.minecraft.block.FireBlock;
import net.minecraft.util.Direction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.server.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pockethome$noFireSpread(BlockState state, ServerWorld level, BlockPos pos, Random random, CallbackInfo ci) {
        if (PocketHomeLevelManager.isPocketHomeLevel(level)) ci.cancel();
    }

    @Inject(method = "tryCatchFire", at = @At("HEAD"), cancellable = true, remap = false)
    private void pockethome$noBurnOut(World level, BlockPos pos, int chance, Random random, int age, Direction face, CallbackInfo ci) {
        if (PocketHomeLevelManager.isPocketHomeLevel(level)) ci.cancel();
    }
}
