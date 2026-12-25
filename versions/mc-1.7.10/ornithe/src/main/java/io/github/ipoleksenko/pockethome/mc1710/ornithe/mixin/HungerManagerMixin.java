package io.github.ipoleksenko.pockethome.mc1710.ornithe.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.mc1710.ornithe.PocketHomeServerManager1710;
import net.minecraft.entity.living.player.HungerManager;
import net.minecraft.entity.living.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HungerManager.class)
public abstract class HungerManagerMixin {
    @Shadow private int foodLevel;
    @Shadow private float exhaustion;
    @Shadow private int lastFoodLevel;
    @Unique private int pockethome$regenTimer;
    @Unique private boolean pockethome$inside;

    @Inject(method = "addExhaustion", at = @At("HEAD"), cancellable = true)
    private void pockethome$noExhaustion(float amount, CallbackInfo ci) {
        if (this.pockethome$inside) ci.cancel();
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pockethome$tickFood(PlayerEntity player, CallbackInfo ci) {
        boolean inside = PocketHomeServerManager1710.isPocketHomeWorld(player.world);
        this.pockethome$inside = inside;
        if (!PocketHomeProtectionPolicy.shouldBlockHungerLoss(inside)) return;
        this.exhaustion = 0.0F;
        this.lastFoodLevel = this.foodLevel;
        if (PocketHomeProtectionPolicy.canNaturallyRegenerateHealth(true, this.foodLevel) && player.needsHealing()) {
            this.pockethome$regenTimer++;
            if (this.pockethome$regenTimer >= 80) {
                player.heal(1.0F);
                this.pockethome$regenTimer = 0;
            }
        } else {
            this.pockethome$regenTimer = 0;
        }
        ci.cancel();
    }
}
