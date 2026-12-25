package io.github.ipoleksenko.pockethome.mc1710.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc1710.ornithe.PocketHomeServerManager1710;
import net.minecraft.entity.Entity;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerManager.class)
public abstract class PlayerManagerMixin {
    @Inject(
        method = "changeDimension(Lnet/minecraft/entity/Entity;ILnet/minecraft/server/world/ServerWorld;Lnet/minecraft/server/world/ServerWorld;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void pockethome$portalFreeTransfer(Entity entity, int fromDim, ServerWorld from, ServerWorld to, CallbackInfo ci) {
        PocketHomeServerManager1710 mgr = PocketHomeServerManager1710.get();
        if (mgr != null && (PocketHomeServerManager1710.isPocketHomeWorld(from) || PocketHomeServerManager1710.isPocketHomeWorld(to))) {
            mgr.applyPendingTransfer(entity, to);
            ci.cancel();
        }
    }
}
