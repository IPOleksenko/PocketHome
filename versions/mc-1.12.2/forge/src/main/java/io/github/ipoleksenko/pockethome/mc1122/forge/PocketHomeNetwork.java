package io.github.ipoleksenko.pockethome.mc1122.forge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * Dedicated Forge network channel for keybind teleport requests.
 * Avoids sending chat commands (which fail in non-cheat Survival and trigger vanilla spam-kick disconnect).
 */
public final class PocketHomeNetwork {
    public static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel(PocketHomeConstants.MOD_ID);
    private static boolean registered = false;

    public static void register() {
        if (registered) return;
        registered = true;
        CHANNEL.registerMessage(ToggleRequestHandler.class, ToggleRequestPacket.class, 0, Side.SERVER);
    }

    public static final class ToggleRequestPacket implements IMessage {
        public ToggleRequestPacket() {}
        @Override public void fromBytes(ByteBuf buf) {}
        @Override public void toBytes(ByteBuf buf) {}
    }

    public static final class ToggleRequestHandler implements IMessageHandler<ToggleRequestPacket, IMessage> {
        @Override
        public IMessage onMessage(ToggleRequestPacket message, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().player;
            final MinecraftServer server = player.getServer();
            if (server != null) {
                server.addScheduledTask(new Runnable() {
                    @Override
                    public void run() {
                        PocketHomeMod.requestToggle(server, player);
                    }
                });
            }
            return null;
        }
    }
}
