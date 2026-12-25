package io.github.ipoleksenko.pockethome.mc1122.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.mc1122.legacyfabric.PocketHomeServerManager1122LF;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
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
        PocketHomeServerManager1122LF mgr = PocketHomeServerManager1122LF.get();
        if (mgr != null && self instanceof ServerPlayerEntity) mgr.cancelPending((ServerPlayerEntity) self, CancelReason.DAMAGED);
        if (PocketHomeProtectionPolicy.shouldCancelPlayerDamage(PocketHomeServerManager1122LF.isPocketHomeWorld(self.world))) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "setPlayerSpawn", at = @At("HEAD"), cancellable = true)
    private void pockethome$blockBedSpawn(BlockPos pos, boolean forced, CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (PocketHomeProtectionPolicy.shouldBlockRespawnPointUpdate(PocketHomeServerManager1122LF.isPocketHomeWorld(self.world))) ci.cancel();
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelAttack(Entity target, CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        PocketHomeServerManager1122LF mgr = PocketHomeServerManager1122LF.get();
        if (mgr != null && self instanceof ServerPlayerEntity && mgr.cancelPending((ServerPlayerEntity) self, CancelReason.ATTACKED)) ci.cancel();
    }
}
