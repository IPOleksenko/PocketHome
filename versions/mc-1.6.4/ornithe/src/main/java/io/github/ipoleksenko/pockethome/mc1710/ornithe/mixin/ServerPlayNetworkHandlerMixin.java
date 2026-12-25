package io.github.ipoleksenko.pockethome.mc1710.ornithe.mixin;

import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.mc1710.ornithe.PocketHomeMod;
import io.github.ipoleksenko.pockethome.mc1710.ornithe.PocketHomeServerManager1710;
import net.minecraft.network.packet.CustomPayloadPacket;
import net.minecraft.network.packet.PlayerInteractEntityPacket;
import net.minecraft.network.packet.PlayerUsePacket;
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
    private void pockethome$handleTogglePacket(CustomPayloadPacket packet, CallbackInfo ci) {
        if (PocketHomeMod.CHANNEL_TOGGLE.equals(packet.channel)) {
            PocketHomeServerManager1710 mgr = PocketHomeServerManager1710.get();
            if (mgr != null) mgr.requestToggle(this.player);
            ci.cancel();
        }
    }

    @Inject(method = "handlePlayerUse", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelWarmupUse(PlayerUsePacket packet, CallbackInfo ci) {
        PocketHomeServerManager1710 mgr = PocketHomeServerManager1710.get();
        if (mgr != null && mgr.cancelPending(this.player, CancelReason.ITEM_USED)) ci.cancel();
    }

    @Inject(method = "handleInteractEntity", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelWarmupEntity(PlayerInteractEntityPacket packet, CallbackInfo ci) {
        PocketHomeServerManager1710 mgr = PocketHomeServerManager1710.get();
        if (mgr != null && mgr.cancelPending(this.player, CancelReason.ENTITY_INTERACTION)) ci.cancel();
    }
}