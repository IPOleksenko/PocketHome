package io.github.ipoleksenko.pockethome.mc1152.fabric.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.mc1152.fabric.PocketHomeLevelManager;
import io.github.ipoleksenko.pockethome.mc1152.fabric.PocketHomeMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void pockethome$guardDamage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null) mgr.cancelPending(self, CancelReason.DAMAGED);
        if (PocketHomeProtectionPolicy.shouldCancelPlayerDamage(PocketHomeLevelManager.isPocketHomeLevel(self.getLevel()))) {
            cir.setReturnValue(false);
        }
    }
}
