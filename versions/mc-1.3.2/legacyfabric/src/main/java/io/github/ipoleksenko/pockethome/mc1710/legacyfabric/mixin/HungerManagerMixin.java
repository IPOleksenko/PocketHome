package io.github.ipoleksenko.pockethome.mc1710.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.mc1710.legacyfabric.PocketHomeServerManager1710LF;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.entity.player.PlayerEntity;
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
    @Shadow private int prevFoodLevel;
    @Unique private int pockethome$regenTimer;
    @Unique private boolean pockethome$inside;

    @Inject(method = "addExhaustion", at = @At("HEAD"), cancellable = true)
    private void pockethome$noExhaustion(float amount, CallbackInfo ci) {
        if (this.pockethome$inside) ci.cancel();
    }

    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void pockethome$tickFood(PlayerEntity player, CallbackInfo ci) {
        boolean inside = PocketHomeServerManager1710LF.isPocketHomeWorld(player.world);
        this.pockethome$inside = inside;
        if (!PocketHomeProtectionPolicy.shouldBlockHungerLoss(inside)) return;
        this.exhaustion = 0.0F;
        this.prevFoodLevel = this.foodLevel;
        if (PocketHomeProtectionPolicy.canNaturallyRegenerateHealth(true, this.foodLevel) && player.canFoodHeal()) {
            this.pockethome$regenTimer++;
            if (this.pockethome$regenTimer >= 80) {
                player.method_2667(1);
                this.pockethome$regenTimer = 0;
            }
        } else {
            this.pockethome$regenTimer = 0;
        }
        ci.cancel();
    }
}