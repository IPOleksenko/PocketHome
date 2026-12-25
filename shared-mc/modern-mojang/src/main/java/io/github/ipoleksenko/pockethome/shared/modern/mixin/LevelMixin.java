package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Core block-level protection inside PocketHome:
 * 1. Protects the Y=0 square bedrock platform against ANY setBlock (players, mobs, mods, commands, pistons).
 * 2. Blocks external writes injected during worldgen features or chunk-load events without touching player builds.
 * 3. Enforces maxBuildHeight ceiling for unauthorized placements (when not an authorized internal write).
 */
@Mixin(Level.class)
public abstract class LevelMixin {

    @Inject(
        method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private void pockethome$guardSetBlock(BlockPos pos, BlockState state, int flags, int recursionLeft,
                                          CallbackInfoReturnable<Boolean> cir) {
        Level self = (Level) (Object) this;
        if (self.isClientSide() || !PocketHomeHooks.isPocketHomeWorld(self)) {
            return;
        }
        if (PocketHomeGenerationGuard.shouldBlockExternalGenerationWrite()) {
            PocketHomeGenerationGuard.recordBlockedChunkLoadWrite();
            cir.setReturnValue(false);
            return;
        }
        if (PocketHomeGenerationGuard.isAuthorizedWrite()) {
            return;
        }
        var cfg = PocketHomeHooks.getActiveConfig();
        if (PocketHomeProtectionPolicy.shouldProtectBedrockBlock(pos.getX(), pos.getY(), pos.getZ(), cfg)
            && !state.is(Blocks.BEDROCK)) {
            PocketHomeGenerationGuard.recordBlockedPlatformWrite();
            cir.setReturnValue(false);
            return;
        }
        if (PocketHomeProtectionPolicy.isAboveMaxBuildHeight(pos.getY(), cfg) && !state.isAir()) {
            cir.setReturnValue(false);
        }
    }
}
