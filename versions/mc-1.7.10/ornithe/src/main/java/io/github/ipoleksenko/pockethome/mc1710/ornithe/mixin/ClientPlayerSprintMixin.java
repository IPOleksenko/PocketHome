package io.github.ipoleksenko.pockethome.mc1710.ornithe.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.mc1710.ornithe.PocketHomeServerManager1710;
import net.minecraft.client.entity.living.player.InputClientPlayerEntity;
import net.minecraft.entity.living.player.HungerManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(InputClientPlayerEntity.class)
public abstract class ClientPlayerSprintMixin {
    @Redirect(
        method = "mobTick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/living/player/HungerManager;getFoodLevel()I")
    )
    private int pockethome$allowSprintAtZeroFood(HungerManager manager) {
        InputClientPlayerEntity self = (InputClientPlayerEntity) (Object) this;
        if (PocketHomeProtectionPolicy.canSprintRegardlessOfFood(PocketHomeServerManager1710.isPocketHomeWorld(self.world))) {
            return 20;
        }
        return manager.getFoodLevel();
    }
}
