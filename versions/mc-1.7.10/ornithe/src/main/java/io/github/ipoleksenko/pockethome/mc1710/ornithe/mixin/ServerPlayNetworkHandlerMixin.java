package io.github.ipoleksenko.pockethome.mc1710.ornithe.mixin;

import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.mc1710.ornithe.PocketHomeMod;
import io.github.ipoleksenko.pockethome.mc1710.ornithe.PocketHomeServerManager1710;
import net.minecraft.network.packet.c2s.play.CustomPayloadC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerUseC2SPacket;
import net.minecraft.server.entity.living.player.ServerPlayerEntity;
import net.minecraft.server.network.handler.ServerPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerMixin {
    @Shadow public ServerPlayerEntity player;

    @Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
    private void pockethome$handleTogglePacket(CustomPayloadC2SPacket packet, CallbackInfo ci) {
        if (PocketHomeMod.CHANNEL_TOGGLE.equals(packet.getChannel())) {
            PocketHomeServerManager1710 mgr = PocketHomeServerManager1710.get();
            if (mgr != null) mgr.requestToggle(this.player);
            ci.cancel();
        }
    }

    @Inject(method = "handlePlayerUse", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelWarmupUse(PlayerUseC2SPacket packet, CallbackInfo ci) {
        PocketHomeServerManager1710 mgr = PocketHomeServerManager1710.get();
        if (mgr != null && mgr.cancelPending(this.player, CancelReason.ITEM_USED)) {
            ci.cancel();
        }
    }

    @Inject(method = "handleInteractEntity", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelWarmupEntity(PlayerInteractEntityC2SPacket packet, CallbackInfo ci) {
        PocketHomeServerManager1710 mgr = PocketHomeServerManager1710.get();
        if (mgr != null && mgr.cancelPending(this.player, CancelReason.ENTITY_INTERACTION)) {
            ci.cancel();
        }
    }
}
