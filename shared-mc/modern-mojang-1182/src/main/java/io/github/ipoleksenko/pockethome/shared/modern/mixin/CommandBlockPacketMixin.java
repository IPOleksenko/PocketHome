package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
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

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class CommandBlockPacketMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "handleSetCommandBlock", at = @At("HEAD"), cancellable = true)
    private void pockethome$restrictCommandBlockEdit(ServerboundSetCommandBlockPacket packet, CallbackInfo ci) {
        if (PocketHomeHooks.isPocketHomeWorld(this.player.level)) {
            String dimId = this.player.level.dimension().location().toString();
            boolean isOwner = PocketHomeAccessControl.isStrictOwnerOfDimension(this.player.getUUID(), dimId);
            if (PocketHomeProtectionPolicy.shouldBlockCommandBlockInteraction(true, isOwner)) {
                this.player.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN), net.minecraft.Util.NIL_UUID);
                ci.cancel();
            }
        }
    }

    @Inject(method = "handleSetCommandMinecart", at = @At("HEAD"), cancellable = true)
    private void pockethome$restrictCommandMinecartEdit(ServerboundSetCommandMinecartPacket packet, CallbackInfo ci) {
        if (PocketHomeHooks.isPocketHomeWorld(this.player.level)) {
            String dimId = this.player.level.dimension().location().toString();
            boolean isOwner = PocketHomeAccessControl.isStrictOwnerOfDimension(this.player.getUUID(), dimId);
            if (PocketHomeProtectionPolicy.shouldBlockCommandBlockInteraction(true, isOwner)) {
                this.player.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN), net.minecraft.Util.NIL_UUID);
                ci.cancel();
            }
        }
    }
}
