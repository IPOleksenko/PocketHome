package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Prevents vanilla's global Overworld ClientboundSetTimePacket broadcast from overwriting
 * the independent day/night time displayed to players currently inside PocketHome.
 */
@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
    @Shadow public List<ServerPlayer> players;

    @Inject(method = "broadcastAll(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true)
    private void pockethome$isolateTimeBroadcast(Packet<?> packet, CallbackInfo ci) {
        if (!(packet instanceof ClientboundSetTimePacket)) {
            return;
        }
        boolean anyInside = false;
        for (ServerPlayer player : this.players) {
            if (PocketHomeHooks.isPocketHomeWorld(player.level())) {
                anyInside = true;
                break;
            }
        }
        if (!anyInside) {
            return;
        }
        // Only send the Overworld time packet to players outside PocketHome; each PocketHome ticks & syncs its own time.
        for (ServerPlayer player : this.players) {
            ServerLevel lvl = (ServerLevel) player.level();
            if (!PocketHomeHooks.isPocketHomeWorld(lvl)) {
                player.connection.send(packet);
            }
        }
        ci.cancel();
    }
}
