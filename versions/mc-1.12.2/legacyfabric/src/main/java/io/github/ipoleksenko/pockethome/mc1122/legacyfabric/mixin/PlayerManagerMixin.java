package io.github.ipoleksenko.pockethome.mc1122.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1122.legacyfabric.PocketHomeServerManager1122LF;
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
        PocketHomeServerManager1122LF mgr = PocketHomeServerManager1122LF.get();
        if (mgr != null && (PocketHomeServerManager1122LF.isPocketHomeWorld(from) || PocketHomeServerManager1122LF.isPocketHomeWorld(to))) {
            mgr.applyPendingTransfer(entity, to);
            ci.cancel();
        }
    }
}
