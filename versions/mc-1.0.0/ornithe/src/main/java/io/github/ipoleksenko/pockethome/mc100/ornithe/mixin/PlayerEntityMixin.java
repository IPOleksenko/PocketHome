package io.github.ipoleksenko.pockethome.mc100.ornithe.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.mc100.ornithe.PocketHomeWorldManager100;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.util.math.Vec3i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin {
    @Inject(method = "takeDamage", at = @At("HEAD"), cancellable = true)
    private void pockethome$guardDamage(DamageSource source, int amount, CallbackInfoReturnable<Boolean> cir) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        PocketHomeWorldManager100 mgr = PocketHomeWorldManager100.get();
        if (mgr != null) mgr.cancelPending(CancelReason.DAMAGED);
        if (PocketHomeProtectionPolicy.shouldCancelPlayerDamage(PocketHomeWorldManager100.isPocketHomeWorld(self.world))) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "setSpawnPoint", at = @At("HEAD"), cancellable = true)
    private void pockethome$blockBedSpawnChange(Vec3i pos, CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (PocketHomeProtectionPolicy.shouldBlockRespawnPointUpdate(PocketHomeWorldManager100.isPocketHomeWorld(self.world))) {
            ci.cancel();
        }
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelWarmupAttack(Entity target, CallbackInfo ci) {
        PocketHomeWorldManager100 mgr = PocketHomeWorldManager100.get();
        if (mgr != null && mgr.cancelPending(CancelReason.ATTACKED)) {
            ci.cancel();
        }
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelWarmupInteract(Entity target, CallbackInfo ci) {
        PocketHomeWorldManager100 mgr = PocketHomeWorldManager100.get();
        if (mgr != null && mgr.cancelPending(CancelReason.ENTITY_INTERACTION)) {
            ci.cancel();
        }
    }
}
