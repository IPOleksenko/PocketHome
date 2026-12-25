package io.github.ipoleksenko.pockethome.shared.unobf.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void pockethome$negateAllDamage(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (PocketHomeProtectionPolicy.shouldCancelPlayerDamage(PocketHomeHooks.isPocketHomeWorld(level))) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "setRespawnPosition", at = @At("HEAD"), cancellable = true)
    private void pockethome$blockBedRespawn(ServerPlayer.RespawnConfig config, boolean sendMessage, CallbackInfo ci) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (PocketHomeProtectionPolicy.shouldBlockRespawnPointUpdate(PocketHomeHooks.isPocketHomeWorld(self.level()))) {
            ci.cancel();
        }
    }
}
