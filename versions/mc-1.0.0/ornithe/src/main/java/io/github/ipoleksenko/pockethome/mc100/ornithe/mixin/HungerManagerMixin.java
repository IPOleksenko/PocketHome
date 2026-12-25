package io.github.ipoleksenko.pockethome.mc100.ornithe.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.mc100.ornithe.PocketHomeWorldManager100;
import net.minecraft.entity.mob.player.HungerManager;
import net.minecraft.entity.mob.player.PlayerEntity;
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
    @Shadow private int starvationTimer;
    @Shadow private int lastFoodLevel;
    @Unique private boolean pockethome$inside = false;

    @Inject(method = "addExhaustion", at = @At("HEAD"), cancellable = true)
    private void pockethome$noExhaustion(float amount, CallbackInfo ci) {
        if (this.pockethome$inside) ci.cancel();
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pockethome$tickPocketHomeFood(PlayerEntity player, CallbackInfo ci) {
        boolean inside = PocketHomeWorldManager100.isPocketHomeWorld(player.world);
        this.pockethome$inside = inside;
        if (!PocketHomeProtectionPolicy.shouldBlockHungerLoss(inside)) return;
        this.exhaustion = 0.0F;
        this.lastFoodLevel = this.foodLevel;
        if (PocketHomeProtectionPolicy.canNaturallyRegenerateHealth(true, this.foodLevel) && player.getHealth() < 20) {
            this.starvationTimer++;
            if (this.starvationTimer >= 80) {
                player.heal(1);
                this.starvationTimer = 0;
            }
        } else {
            this.starvationTimer = 0;
        }
        ci.cancel();
    }
}
