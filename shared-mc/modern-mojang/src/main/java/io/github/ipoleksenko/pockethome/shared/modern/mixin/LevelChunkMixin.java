package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Defense-in-depth at the LevelChunk level: intercepts direct chunk.setBlockState() calls
 * by third-party mods that bypass Level.setBlock().
 */
@Mixin(LevelChunk.class)
public abstract class LevelChunkMixin {
    @Shadow @Final Level level;

    @Inject(method = "setBlockState", at = @At("HEAD"), cancellable = true)
    private void pockethome$guardChunkSetBlockState(BlockPos pos, BlockState state, boolean isMoving,
                                                    CallbackInfoReturnable<BlockState> cir) {
        if (this.level.isClientSide() || !PocketHomeHooks.isPocketHomeWorld(this.level)) {
            return;
        }
        if (PocketHomeGenerationGuard.shouldBlockExternalGenerationWrite()) {
            PocketHomeGenerationGuard.recordBlockedChunkLoadWrite();
            cir.setReturnValue(null);
            return;
        }
        if (PocketHomeGenerationGuard.isAuthorizedWrite()) {
            return;
        }
        if (PocketHomeProtectionPolicy.shouldProtectBedrockBlock(pos.getX(), pos.getY(), pos.getZ(),
            PocketHomeHooks.getActiveConfig()) && !state.is(Blocks.BEDROCK)) {
            PocketHomeGenerationGuard.recordBlockedPlatformWrite();
            cir.setReturnValue(null);
        }
    }
}
