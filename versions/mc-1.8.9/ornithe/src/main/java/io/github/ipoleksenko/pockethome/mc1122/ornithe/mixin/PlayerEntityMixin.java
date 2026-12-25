package io.github.ipoleksenko.pockethome.mc1122.ornithe.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.mc1122.ornithe.PocketHomeServerManager1122;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.server.entity.living.player.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin {
    @Inject(method = "damage", at = @At("HEAD"), cancellable = true)
    private void pockethome$guardDamage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        PocketHomeServerManager1122 mgr = PocketHomeServerManager1122.get();
        if (mgr != null && self instanceof ServerPlayerEntity) mgr.cancelPending((ServerPlayerEntity) self, CancelReason.DAMAGED);
        if (PocketHomeProtectionPolicy.shouldCancelPlayerDamage(PocketHomeServerManager1122.isPocketHomeWorld(self.world))) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "setSpawnPoint", at = @At("HEAD"), cancellable = true)
    private void pockethome$blockBedSpawn(BlockPos pos, boolean forced, CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (PocketHomeProtectionPolicy.shouldBlockRespawnPointUpdate(PocketHomeServerManager1122.isPocketHomeWorld(self.world))) ci.cancel();
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelAttack(Entity target, CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        PocketHomeServerManager1122 mgr = PocketHomeServerManager1122.get();
        if (mgr != null && self instanceof ServerPlayerEntity && mgr.cancelPending((ServerPlayerEntity) self, CancelReason.ATTACKED)) ci.cancel();
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelInteract(Entity target, CallbackInfoReturnable<Boolean> cir) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        PocketHomeServerManager1122 mgr = PocketHomeServerManager1122.get();
        if (mgr != null && self instanceof ServerPlayerEntity && mgr.cancelPending((ServerPlayerEntity) self, CancelReason.ENTITY_INTERACTION)) {
            cir.setReturnValue(false);
        }
    }
}