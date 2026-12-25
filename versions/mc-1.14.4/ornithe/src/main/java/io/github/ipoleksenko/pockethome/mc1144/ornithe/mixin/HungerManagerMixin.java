package io.github.ipoleksenko.pockethome.mc1144.ornithe.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.mc1144.ornithe.PocketHomeLevelManager;
import net.minecraft.entity.living.player.HungerManager;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.world.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HungerManager.class)
public abstract class HungerManagerMixin {
    @Shadow private int foodLevel;
    @Shadow private float saturationLevel;
    @Shadow private float exhaustion;
    @Shadow private int starvationTimer;
    @Shadow private int lastFoodLevel;
    @Unique private boolean pockethome$inside = false;

    @Inject(method = "addExhaustion", at = @At("HEAD"), cancellable = true)
    private void pockethome$noExhaustion(float ex, CallbackInfo ci) { if (pockethome$inside) ci.cancel(); }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pockethome$tickFood(PlayerEntity player, CallbackInfo ci) {
        boolean inside = PocketHomeLevelManager.isPocketHomeLevel(player.world);
        this.pockethome$inside = inside;
        if (!PocketHomeProtectionPolicy.shouldBlockHungerLoss(inside)) return;
        this.exhaustion = 0.0F;
        this.lastFoodLevel = this.foodLevel;
        boolean regen = player.world.getGameRules().getBoolean(GameRules.NATURAL_REGENERATION);
        if (regen && PocketHomeProtectionPolicy.canNaturallyRegenerateHealth(true, this.foodLevel) && player.needsHealing()) {
            this.starvationTimer++;
            if (this.starvationTimer >= 80) { player.heal(1.0F); this.starvationTimer = 0; }
        } else {
            this.starvationTimer = 0;
        }
        ci.cancel();
    }
}
