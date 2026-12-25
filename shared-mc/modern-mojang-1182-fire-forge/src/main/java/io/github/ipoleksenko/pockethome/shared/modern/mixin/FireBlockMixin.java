package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

/**
 * Forge 1.17-1.18.2 FireBlock mixin (java.util.Random + 6-arg checkBurnOut with Direction).
 */
@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pockethome$blockFireSpread(BlockState state, ServerLevel level, BlockPos pos, Random random, CallbackInfo ci) {
        if (PocketHomeProtectionPolicy.shouldBlockFireSpreadAndBurn(PocketHomeHooks.isPocketHomeWorld(level))) {
            PocketHomeGenerationGuard.recordBlockedFireSpread();
            ci.cancel();
        }
    }

    @Inject(method = "tryCatchFire", at = @At("HEAD"), cancellable = true, remap = false)
    private void pockethome$blockBurnOut(Level level, BlockPos pos, int chance, Random random, int age, Direction face, CallbackInfo ci) {
        if (PocketHomeProtectionPolicy.shouldBlockFireSpreadAndBurn(PocketHomeHooks.isPocketHomeWorld(level))) {
            PocketHomeGenerationGuard.recordBlockedFireSpread();
            ci.cancel();
        }
    }
}
