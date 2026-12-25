package io.github.ipoleksenko.pockethome.mc1122.ornithe.mixin;

import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.mc1122.ornithe.PocketHomeMod;
import io.github.ipoleksenko.pockethome.mc1122.ornithe.PocketHomeServerManager1122;
import net.minecraft.network.packet.c2s.play.CustomPayloadC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerUseBlockC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerUseItemC2SPacket;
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
    private void pockethome$handleToggle(CustomPayloadC2SPacket packet, CallbackInfo ci) {
        if (PocketHomeMod.CHANNEL_TOGGLE.equals(packet.getChannel())) {
            if (PocketHomeServerManager1122.get() != null) PocketHomeServerManager1122.get().requestToggle(this.player);
            ci.cancel();
        }
    }

    @Inject(method = "handlePlayerUseBlock", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelBlock(PlayerUseBlockC2SPacket packet, CallbackInfo ci) {
        if (PocketHomeServerManager1122.get() != null && PocketHomeServerManager1122.get().cancelPending(this.player, CancelReason.BLOCK_INTERACTION)) ci.cancel();
    }

    @Inject(method = "handlePlayerUseItem", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelItem(PlayerUseItemC2SPacket packet, CallbackInfo ci) {
        if (PocketHomeServerManager1122.get() != null && PocketHomeServerManager1122.get().cancelPending(this.player, CancelReason.ITEM_USED)) ci.cancel();
    }

    @Inject(method = "handleInteractEntity", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelEntity(PlayerInteractEntityC2SPacket packet, CallbackInfo ci) {
        if (PocketHomeServerManager1122.get() != null && PocketHomeServerManager1122.get().cancelPending(this.player, CancelReason.ENTITY_INTERACTION)) ci.cancel();
    }
}
