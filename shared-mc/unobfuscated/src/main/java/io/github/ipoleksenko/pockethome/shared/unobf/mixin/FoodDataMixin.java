package io.github.ipoleksenko.pockethome.shared.unobf.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FoodData.class)
public abstract class FoodDataMixin {
    @Shadow private int foodLevel;
    @Shadow private float exhaustionLevel;
    @Shadow private int tickTimer;
    @Unique private boolean pockethome$inside = false;

    @Inject(method = "addExhaustion", at = @At("HEAD"), cancellable = true)
    private void pockethome$noExhaustion(float exhaustion, CallbackInfo ci) {
        if (pockethome$inside) ci.cancel();
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pockethome$tickFood(ServerPlayer player, CallbackInfo ci) {
        boolean inside = PocketHomeHooks.isPocketHomeWorld(player.level());
        this.pockethome$inside = inside;
        if (!PocketHomeProtectionPolicy.shouldBlockHungerLoss(inside)) return;
        this.exhaustionLevel = 0.0F;
        boolean regen = Boolean.TRUE.equals(player.level().getGameRules().get(GameRules.NATURAL_HEALTH_REGENERATION));
        if (regen && PocketHomeProtectionPolicy.canNaturallyRegenerateHealth(true, this.foodLevel) && player.getHealth() < player.getMaxHealth()) {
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
