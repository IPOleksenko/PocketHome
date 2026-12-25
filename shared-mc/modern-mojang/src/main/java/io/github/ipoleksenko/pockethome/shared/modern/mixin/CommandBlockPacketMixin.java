package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSetCommandBlockPacket;
import net.minecraft.network.protocol.game.ServerboundSetCommandMinecartPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Strictly enforces that ONLY the owner UUID of a PocketHome world can edit/program command blocks
 * or command block minecarts inside that world (no bypass for other players or forged packets).
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class CommandBlockPacketMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "handleSetCommandBlock", at = @At("HEAD"), cancellable = true)
    private void pockethome$restrictCommandBlockEdit(ServerboundSetCommandBlockPacket packet, CallbackInfo ci) {
        if (PocketHomeHooks.isPocketHomeWorld(this.player.level())) {
            String dimId = this.player.level().dimension().location().toString();
            boolean isOwner = PocketHomeAccessControl.isStrictOwnerOfDimension(this.player.getUUID(), dimId);
            if (PocketHomeProtectionPolicy.shouldBlockCommandBlockInteraction(true, isOwner)) {
                this.player.sendSystemMessage(Component.literal("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN));
                ci.cancel();
            }
        }
    }

    @Inject(method = "handleSetCommandMinecart", at = @At("HEAD"), cancellable = true)
    private void pockethome$restrictCommandMinecartEdit(ServerboundSetCommandMinecartPacket packet, CallbackInfo ci) {
        if (PocketHomeHooks.isPocketHomeWorld(this.player.level())) {
            String dimId = this.player.level().dimension().location().toString();
            boolean isOwner = PocketHomeAccessControl.isStrictOwnerOfDimension(this.player.getUUID(), dimId);
            if (PocketHomeProtectionPolicy.shouldBlockCommandBlockInteraction(true, isOwner)) {
                this.player.sendSystemMessage(Component.literal("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN));
                ci.cancel();
            }
        }
    }
}
