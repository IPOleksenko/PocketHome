package io.github.ipoleksenko.pockethome.mc1132.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.mc1132.legacyfabric.PocketHomeLevelManager;
import io.github.ipoleksenko.pockethome.mc1132.legacyfabric.PocketHomeMod;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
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

    @Inject(method = "onPlayerAction", at = @At("HEAD"))
    private void pockethome$action(PlayerActionC2SPacket pkt, CallbackInfo ci) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null && this.player != null) mgr.cancelPending(this.player, CancelReason.ATTACKED);
    }

    @Inject(method = "onPlayerInteractBlock", at = @At("HEAD"))
    private void pockethome$useBlock(PlayerInteractBlockC2SPacket pkt, CallbackInfo ci) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null && this.player != null) mgr.cancelPending(this.player, CancelReason.BLOCK_INTERACTION);
    }

    @Inject(method = "onPlayerInteractEntity", at = @At("HEAD"))
    private void pockethome$interactEntity(PlayerInteractEntityC2SPacket pkt, CallbackInfo ci) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null && this.player != null) mgr.cancelPending(this.player, CancelReason.ENTITY_INTERACTION);
    }
}
