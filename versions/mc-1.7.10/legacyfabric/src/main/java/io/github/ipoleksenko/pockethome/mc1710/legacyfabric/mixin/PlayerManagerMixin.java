package io.github.ipoleksenko.pockethome.mc1710.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1710.legacyfabric.PocketHomeServerManager1710LF;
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
        method = "method_4399(Lnet/minecraft/entity/Entity;ILnet/minecraft/server/world/ServerWorld;Lnet/minecraft/server/world/ServerWorld;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void pockethome$portalFreeTransfer(Entity entity, int fromDim, ServerWorld from, ServerWorld to, CallbackInfo ci) {
        PocketHomeServerManager1710LF mgr = PocketHomeServerManager1710LF.get();
        if (mgr != null && (PocketHomeServerManager1710LF.isPocketHomeWorld(from) || PocketHomeServerManager1710LF.isPocketHomeWorld(to))) {
            mgr.applyPendingTransfer(entity, to);
            ci.cancel();
        }
    }
}
