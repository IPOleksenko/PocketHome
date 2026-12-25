package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * FoodData mixin for Minecraft 1.21.2+ where tick takes ServerPlayer and lastFoodLevel was removed.
 */
@Mixin(FoodData.class)
public abstract class FoodDataMixin {
    @Shadow private int foodLevel;
    @Shadow private float exhaustionLevel;
    @Shadow private int tickTimer;

    @Unique
    private boolean pockethome$insidePocketHome = false;

    @Inject(method = "addExhaustion", at = @At("HEAD"), cancellable = true)
    private void pockethome$noExhaustion(float exhaustion, CallbackInfo ci) {
        if (this.pockethome$insidePocketHome) {
            ci.cancel();
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pockethome$tickPocketHomeFood(ServerPlayer player, CallbackInfo ci) {
        boolean inside = PocketHomeHooks.isPocketHomeWorld(player.level());
        this.pockethome$insidePocketHome = inside;
        if (!PocketHomeProtectionPolicy.shouldBlockHungerLoss(inside)) {
            return;
        }
        this.exhaustionLevel = 0.0F;

        boolean naturalRegen = player.level() instanceof net.minecraft.server.level.ServerLevel sl
            && sl.getGameRules().getBoolean(GameRules.RULE_NATURAL_REGENERATION);
        if (naturalRegen
            && PocketHomeProtectionPolicy.canNaturallyRegenerateHealth(true, this.foodLevel)
            && player.isHurt()) {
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
