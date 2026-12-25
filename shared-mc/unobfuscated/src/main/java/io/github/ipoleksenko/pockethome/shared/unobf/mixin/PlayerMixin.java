package io.github.ipoleksenko.pockethome.shared.unobf.mixin;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerMixin {
    @Inject(method = "hasEnoughFoodToDoExhaustiveManoeuvres", at = @At("HEAD"), cancellable = true)
    private void pockethome$allowSprintAtZeroFood(CallbackInfoReturnable<Boolean> cir) {
        Player self = (Player) (Object) this;
        boolean inside = PocketHomeConstants.isPocketHomeDimensionId(self.level().dimension().identifier().toString());
        if (PocketHomeProtectionPolicy.canSprintRegardlessOfFood(inside)) {
            cir.setReturnValue(true);
        }
    }
}
