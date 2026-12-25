package io.github.ipoleksenko.pockethome.mc1152.fabric.mixin;

import io.github.ipoleksenko.pockethome.mc1152.fabric.PocketHomeLevelManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pockethome$noFireSpread(BlockState state, ServerLevel level, BlockPos pos, Random random, CallbackInfo ci) {
        if (PocketHomeLevelManager.isPocketHomeLevel(level)) ci.cancel();
    }

    @Inject(method = "checkBurnOut", at = @At("HEAD"), cancellable = true)
    private void pockethome$noBurnOut(Level level, BlockPos pos, int chance, Random random, int age, CallbackInfo ci) {
        if (PocketHomeLevelManager.isPocketHomeLevel(level)) ci.cancel();
    }
}
