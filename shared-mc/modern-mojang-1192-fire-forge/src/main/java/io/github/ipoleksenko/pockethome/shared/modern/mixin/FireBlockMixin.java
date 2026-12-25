package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge 1.19.2-1.20.4 FireBlock mixin (RandomSource + Forge-patched tryCatchFire). */
@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pockethome$blockFireSpread(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (PocketHomeProtectionPolicy.shouldBlockFireSpreadAndBurn(PocketHomeHooks.isPocketHomeWorld(level))) {
            PocketHomeGenerationGuard.recordBlockedFireSpread();
            ci.cancel();
        }
    }

    @Inject(method = "tryCatchFire", at = @At("HEAD"), cancellable = true, remap = false)
    private void pockethome$blockBurnOut(Level level, BlockPos pos, int chance, RandomSource random, int age, Direction face, CallbackInfo ci) {
        if (PocketHomeProtectionPolicy.shouldBlockFireSpreadAndBurn(PocketHomeHooks.isPocketHomeWorld(level))) {
            PocketHomeGenerationGuard.recordBlockedFireSpread();
            ci.cancel();
        }
    }
}
