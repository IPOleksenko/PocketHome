package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PistonBaseBlock.class)
public abstract class PistonBaseBlockMixin {
    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private static void pockethome$protectPlatformFromPistons(BlockState state, Level level, BlockPos pos,
                                                             Direction facing, boolean destroyBlocks,
                                                             Direction pistonFacing, CallbackInfoReturnable<Boolean> cir) {
        if (PocketHomeHooks.isPocketHomeWorld(level)
            && PocketHomeProtectionPolicy.shouldProtectBedrockBlock(pos.getX(), pos.getY(), pos.getZ(),
                PocketHomeHooks.getActiveConfig())) {
            PocketHomeGenerationGuard.recordBlockedPlatformWrite();
            cir.setReturnValue(false);
        }
    }
}
