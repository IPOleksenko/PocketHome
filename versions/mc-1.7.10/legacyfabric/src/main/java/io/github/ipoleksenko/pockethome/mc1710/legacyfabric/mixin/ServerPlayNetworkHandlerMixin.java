package io.github.ipoleksenko.pockethome.mc1710.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.mc1710.legacyfabric.PocketHomeMod;
import io.github.ipoleksenko.pockethome.mc1710.legacyfabric.PocketHomeServerManager1710LF;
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
    private void pockethome$handleTogglePacket(CustomPayloadC2SPacket packet, CallbackInfo ci) {
        if (PocketHomeMod.CHANNEL_TOGGLE.equals(packet.getChannel())) {
            PocketHomeServerManager1710LF mgr = PocketHomeServerManager1710LF.get();
            if (mgr != null) mgr.requestToggle(this.player);
            ci.cancel();
        }
    }

    @Inject(method = "onPlayerInteractBlock", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelWarmupBlock(PlayerInteractBlockC2SPacket packet, CallbackInfo ci) {
        PocketHomeServerManager1710LF mgr = PocketHomeServerManager1710LF.get();
        if (mgr != null && mgr.cancelPending(this.player, CancelReason.BLOCK_INTERACTION)) ci.cancel();
    }

    @Inject(method = "onPlayerInteractEntity", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelWarmupEntity(PlayerInteractEntityC2SPacket packet, CallbackInfo ci) {
        PocketHomeServerManager1710LF mgr = PocketHomeServerManager1710LF.get();
        if (mgr != null && mgr.cancelPending(this.player, CancelReason.ENTITY_INTERACTION)) ci.cancel();
    }
}
