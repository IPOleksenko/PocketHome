package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Allows intentional mob spawning via spawn eggs inside PocketHome using pure Sponge Mixin (no MixinExtras dependency).
 */
@Mixin(SpawnEggItem.class)
public abstract class SpawnEggItemMixin {
    @Inject(method = "useOn", at = @At("HEAD"))
    private void pockethome$enterSpawnEggUseOn(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        PocketHomeGenerationGuard.enterIntentionalSpawn();
    }

    @Inject(method = "useOn", at = @At("RETURN"))
    private void pockethome$exitSpawnEggUseOn(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        PocketHomeGenerationGuard.exitIntentionalSpawn();
    }

    @Inject(method = "use", at = @At("HEAD"))
    private void pockethome$enterSpawnEggUse(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<?> cir) {
        PocketHomeGenerationGuard.enterIntentionalSpawn();
    }

    @Inject(method = "use", at = @At("RETURN"))
    private void pockethome$exitSpawnEggUse(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<?> cir) {
        PocketHomeGenerationGuard.exitIntentionalSpawn();
    }
}
