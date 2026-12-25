package io.github.ipoleksenko.pockethome.mc1152.forge.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.mc1152.forge.PocketHomeLevelManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.FoodStats;
import net.minecraft.world.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FoodStats.class)
public abstract class FoodDataMixin {
    @Shadow private int foodLevel;
    @Shadow private float foodSaturationLevel;
    @Shadow private float foodExhaustionLevel;
    @Shadow private int foodTimer;
    @Shadow private int prevFoodLevel;
    @Unique private boolean pockethome$inside = false;

    @Inject(method = "addExhaustion", at = @At("HEAD"), cancellable = true)
    private void pockethome$noExhaustion(float exhaustion, CallbackInfo ci) {
        if (pockethome$inside) ci.cancel();
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pockethome$tickPocketHomeFood(PlayerEntity player, CallbackInfo ci) {
        boolean inside = PocketHomeLevelManager.isPocketHomeLevel(player.world);
        this.pockethome$inside = inside;
        if (!PocketHomeProtectionPolicy.shouldBlockHungerLoss(inside)) return;
        this.foodExhaustionLevel = 0.0F;
        this.prevFoodLevel = this.foodLevel;
        boolean naturalRegen = player.world.getGameRules().getBoolean(GameRules.NATURAL_REGENERATION);
        if (naturalRegen && PocketHomeProtectionPolicy.canNaturallyRegenerateHealth(true, this.foodLevel) && player.shouldHeal()) {
            this.foodTimer++;
            if (this.foodTimer >= 80) {
                player.heal(1.0F);
                this.foodTimer = 0;
            }
        } else {
            this.foodTimer = 0;
        }
        ci.cancel();
    }
}
