package io.github.ipoleksenko.pockethome.mc1132.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1132.legacyfabric.PocketHomeLevelManager;
import net.minecraft.block.BlockState;
import net.minecraft.block.FireBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
    @Inject(method = "scheduledTick", at = @At("HEAD"), cancellable = true)
    private void pockethome$noSpread(BlockState state, World world, BlockPos pos, Random random, CallbackInfo ci) {
        if (PocketHomeLevelManager.isPocketHomeLevel(world)) ci.cancel();
    }

    @Inject(method = "trySpreadingFire", at = @At("HEAD"), cancellable = true)
    private void pockethome$noBurn(World world, BlockPos pos, int chance, Random random, int age, CallbackInfo ci) {
        if (PocketHomeLevelManager.isPocketHomeLevel(world)) ci.cancel();
    }
}
