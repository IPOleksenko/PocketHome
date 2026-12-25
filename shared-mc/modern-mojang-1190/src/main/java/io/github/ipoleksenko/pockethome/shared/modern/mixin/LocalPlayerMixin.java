package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.18.2-1.19.2 LocalPlayer: sprint food check lives inline inside aiStep().
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Redirect(
        method = "aiStep",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/food/FoodData;getFoodLevel()I"
        )
    )
    private int pockethome$allowSprintAtZeroFood(FoodData foodData) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        boolean inside = PocketHomeConstants.isPocketHomeDimensionId(self.level.dimension().location().toString());
        if (PocketHomeProtectionPolicy.canSprintRegardlessOfFood(inside)) {
            return 20;
        }
        return foodData.getFoodLevel();
    }
}
