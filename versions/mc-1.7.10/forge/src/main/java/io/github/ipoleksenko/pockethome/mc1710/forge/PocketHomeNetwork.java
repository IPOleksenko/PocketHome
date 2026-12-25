package io.github.ipoleksenko.pockethome.mc1710.forge;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

/**
 * Custom packet channel for H keybind toggle so repeated presses never trigger vanilla chat-spam disconnects.
 */
public final class PocketHomeNetwork {
    public static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel(PocketHomeConstants.MOD_ID);

    public static void register() {
        CHANNEL.registerMessage(ToggleRequestHandler.class, ToggleRequestPacket.class, 0, Side.SERVER);
    }

    public static final class ToggleRequestPacket implements IMessage {
        public ToggleRequestPacket() {
        }

        @Override
        public void fromBytes(ByteBuf buf) {
        }

        @Override
        public void toBytes(ByteBuf buf) {
        }
    }

    public static final class ToggleRequestHandler implements IMessageHandler<ToggleRequestPacket, IMessage> {
        @Override
        public IMessage onMessage(ToggleRequestPacket message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            MinecraftServer server = MinecraftServer.getServer();
            if (player != null && server != null) {
                PocketHomeMod.requestToggle(server, player);
            }
            return null;
        }
    }
}
