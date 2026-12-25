package io.github.ipoleksenko.pockethome.mc1165.fabric.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.mc1165.fabric.PocketHomeLevelManager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FoodData.class)
public abstract class FoodDataMixin {
    @Shadow private int foodLevel;
    @Shadow private float saturationLevel;
    @Shadow private float exhaustionLevel;
    @Shadow private int tickTimer;
    @Shadow private int lastFoodLevel;
    @Unique private boolean pockethome$inside = false;

    @Inject(method = "addExhaustion", at = @At("HEAD"), cancellable = true)
    private void pockethome$noExhaustion(float exhaustion, CallbackInfo ci) {
        if (pockethome$inside) ci.cancel();
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pockethome$tickPocketHomeFood(Player player, CallbackInfo ci) {
        boolean inside = PocketHomeLevelManager.isPocketHomeLevel(player.level);
        this.pockethome$inside = inside;
        if (!PocketHomeProtectionPolicy.shouldBlockHungerLoss(inside)) return;
        this.exhaustionLevel = 0.0F;
        this.lastFoodLevel = this.foodLevel;
        boolean naturalRegen = player.level.getGameRules().getBoolean(GameRules.RULE_NATURAL_REGENERATION);
        if (naturalRegen && PocketHomeProtectionPolicy.canNaturallyRegenerateHealth(true, this.foodLevel) && player.isHurt()) {
            this.tickTimer++;
            if (this.tickTimer >= 80) {
                player.heal(1.0F);
                this.tickTimer = 0;
            }
        } else {
            this.tickTimer = 0;
        }
        ci.cancel();
    }
}
