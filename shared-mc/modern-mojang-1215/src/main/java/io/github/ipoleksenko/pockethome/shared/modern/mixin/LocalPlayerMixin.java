package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Allows sprinting inside PocketHome even when the player's food bar is completely empty (0) on MC 1.21.5+.
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "hasEnoughFoodToSprint", at = @At("HEAD"), cancellable = true)
    private void pockethome$allowSprintAtZeroFood(CallbackInfoReturnable<Boolean> cir) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        boolean inside = PocketHomeConstants.isPocketHomeDimensionId(self.level().dimension().location().toString());
        if (PocketHomeProtectionPolicy.canSprintRegardlessOfFood(inside)) {
            cir.setReturnValue(true);
        }
    }
}
