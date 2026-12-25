package io.github.ipoleksenko.pockethome.mc1143.fabric.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.mc1143.fabric.PocketHomeLevelManager;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HungerManager.class)
public abstract class FoodDataMixin {
    @Shadow private int foodLevel;
    @Shadow private float foodSaturationLevel;
    @Shadow private float exhaustion;
    @Shadow private int foodStarvationTimer;
    @Shadow private int prevFoodLevel;
    @Unique private boolean pockethome$inside = false;

    @Inject(method = "addExhaustion", at = @At("HEAD"), cancellable = true)
    private void pockethome$noExhaustion(float ex, CallbackInfo ci) { if (pockethome$inside) ci.cancel(); }

    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void pockethome$tickFood(PlayerEntity player, CallbackInfo ci) {
        boolean inside = PocketHomeLevelManager.isPocketHomeLevel(player.world);
        this.pockethome$inside = inside;
        if (!PocketHomeProtectionPolicy.shouldBlockHungerLoss(inside)) return;
        this.exhaustion = 0.0F;
        this.prevFoodLevel = this.foodLevel;
        boolean naturalRegen = player.world.getGameRules().getBoolean(GameRules.NATURAL_REGENERATION);
        if (naturalRegen && PocketHomeProtectionPolicy.canNaturallyRegenerateHealth(true, this.foodLevel) && player.canFoodHeal()) {
            this.foodStarvationTimer++;
            if (this.foodStarvationTimer >= 80) { player.heal(1.0F); this.foodStarvationTimer = 0; }
        } else {
            this.foodStarvationTimer = 0;
        }
        ci.cancel();
    }
}
