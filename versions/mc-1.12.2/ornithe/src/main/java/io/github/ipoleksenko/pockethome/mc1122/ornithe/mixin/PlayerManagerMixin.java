package io.github.ipoleksenko.pockethome.mc1122.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc1122.ornithe.PocketHomeServerManager1122;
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
        PocketHomeServerManager1122 mgr = PocketHomeServerManager1122.get();
        if (mgr != null && (PocketHomeServerManager1122.isPocketHomeWorld(from) || PocketHomeServerManager1122.isPocketHomeWorld(to))) {
            mgr.applyPendingTransfer(entity, to);
            ci.cancel();
        }
    }
}
