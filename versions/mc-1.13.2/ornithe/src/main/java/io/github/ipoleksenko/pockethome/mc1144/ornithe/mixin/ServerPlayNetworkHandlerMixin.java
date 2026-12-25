package io.github.ipoleksenko.pockethome.mc1144.ornithe.mixin;

import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.mc1144.ornithe.PocketHomeLevelManager;
import io.github.ipoleksenko.pockethome.mc1144.ornithe.PocketHomeMod;
import net.minecraft.network.packet.c2s.play.PlayerHandActionC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerUseBlockC2SPacket;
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

    @Inject(method = "handlePlayerHandAction", at = @At("HEAD"))
    private void pockethome$action(PlayerHandActionC2SPacket pkt, CallbackInfo ci) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null && this.player != null) mgr.cancelPending(this.player, CancelReason.ATTACKED);
    }

    @Inject(method = "handlePlayerUseBlock", at = @At("HEAD"))
    private void pockethome$useBlock(PlayerUseBlockC2SPacket pkt, CallbackInfo ci) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null && this.player != null) mgr.cancelPending(this.player, CancelReason.BLOCK_INTERACTION);
    }

    @Inject(method = "handleInteractEntity", at = @At("HEAD"))
    private void pockethome$interactEntity(PlayerInteractEntityC2SPacket pkt, CallbackInfo ci) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null && this.player != null) mgr.cancelPending(this.player, CancelReason.ENTITY_INTERACTION);
    }
}
