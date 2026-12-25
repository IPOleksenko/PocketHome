package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Inside PocketHome:
 * - Hunger and saturation never decrease.
 * - Exhaustion never accumulates.
 * - Eating food still restores hunger/saturation normally.
 * - Natural health regeneration occurs ONLY when food level is full (20).
 */
@Mixin(FoodData.class)
public abstract class FoodDataMixin {
    @Shadow private int foodLevel;
    @Shadow private float saturationLevel;
    @Shadow private float exhaustionLevel;
    @Shadow private int tickTimer;

    @Inject(method = "addExhaustion", at = @At("HEAD"), cancellable = true)
    private void pockethome$noExhaustion(float exhaustion, CallbackInfo ci) {
        // Player context checked in tick; exhaustion setter guarded conservatively when player is inside PocketHome.
        // We check the active level via thread-safe helper attached by Player tick mixin if present.
        if (pockethome$insidePocketHome) {
            ci.cancel();
        }
    }

    @Shadow private int lastFoodLevel;

    @org.spongepowered.asm.mixin.Unique
    private boolean pockethome$insidePocketHome = false;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void pockethome$tickPocketHomeFood(Player player, CallbackInfo ci) {
        boolean inside = PocketHomeHooks.isPocketHomeWorld(player.level());
        this.pockethome$insidePocketHome = inside;
        if (!PocketHomeProtectionPolicy.shouldBlockHungerLoss(inside)) {
            return;
        }
        this.exhaustionLevel = 0.0F;
        this.lastFoodLevel = this.foodLevel;

        // Allow natural health regeneration ONLY when food is full (20).
        boolean naturalRegen = false;
        if (player.level() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            naturalRegen = serverLevel.getGameRules().getBoolean(GameRules.RULE_NATURAL_REGENERATION);
        }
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
        // Cancel vanilla tick so foodLevel/saturation never drop and starvation damage never occurs.
        ci.cancel();
    }
}
