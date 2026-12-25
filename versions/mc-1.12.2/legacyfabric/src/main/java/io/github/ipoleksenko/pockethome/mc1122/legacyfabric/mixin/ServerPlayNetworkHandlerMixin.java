package io.github.ipoleksenko.pockethome.mc1122.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.mc1122.legacyfabric.PocketHomeMod;
import io.github.ipoleksenko.pockethome.mc1122.legacyfabric.PocketHomeServerManager1122LF;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.network.packet.c2s.play.CustomPayloadC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerMixin {
    @Shadow public ServerPlayerEntity player;

    @Inject(method = "onCustomPayload", at = @At("HEAD"), cancellable = true)
    private void pockethome$handleToggle(CustomPayloadC2SPacket packet, CallbackInfo ci) {
        if (PocketHomeMod.CHANNEL_TOGGLE.equals(packet.getChannel())) {
            if (PocketHomeServerManager1122LF.get() != null) PocketHomeServerManager1122LF.get().requestToggle(this.player);
            ci.cancel();
        }
    }

    @Inject(method = "onPlayerInteractBlock", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelBlock(PlayerInteractBlockC2SPacket packet, CallbackInfo ci) {
        if (PocketHomeServerManager1122LF.get() != null && PocketHomeServerManager1122LF.get().cancelPending(this.player, CancelReason.BLOCK_INTERACTION)) ci.cancel();
    }

    @Inject(method = "onPlayerInteractEntity", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelEntity(PlayerInteractEntityC2SPacket packet, CallbackInfo ci) {
        if (PocketHomeServerManager1122LF.get() != null && PocketHomeServerManager1122LF.get().cancelPending(this.player, CancelReason.ENTITY_INTERACTION)) ci.cancel();
    }
}
