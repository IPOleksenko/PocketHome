package io.github.ipoleksenko.pockethome.mc2641.forge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.mc2641.forge.client.PocketHomeClient;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

public final class PocketHomeNetworking {
    private static final int PROTOCOL = 1;
    public static final SimpleChannel CHANNEL = ChannelBuilder.named(
        Identifier.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "main")
    ).networkProtocolVersion(PROTOCOL).simpleChannel();
    private static boolean registered = false;

    public static void register() {
        if (registered) return;
        registered = true;
        CHANNEL.messageBuilder(ToggleRequestPacket.class)
            .encoder((p, buf) -> {})
            .decoder(buf -> new ToggleRequestPacket())
            .consumerMainThread((p, ctx) -> {
                ServerPlayer sp = ctx.getSender();
                if (sp != null && PocketHomeMod.getActiveLevelManager() != null) {
                    PocketHomeMod.getActiveLevelManager().requestToggle(sp);
                }
            }).add();
        CHANNEL.messageBuilder(RegisterDimPacket.class)
            .encoder((p, buf) -> buf.writeIdentifier(p.dimId))
            .decoder(buf -> new RegisterDimPacket(buf.readIdentifier()))
            .consumerMainThread((p, ctx) -> PocketHomeClient.onRegisterDimension(p.dimId))
            .add();
    }

    public static void sendRegisterDimension(ServerPlayer player, Identifier dimId) {
        CHANNEL.send(new RegisterDimPacket(dimId), PacketDistributor.PLAYER.with(player));
    }

    public static final class ToggleRequestPacket {}
    public static final class RegisterDimPacket {
        public final Identifier dimId;
        public RegisterDimPacket(Identifier dimId) { this.dimId = dimId; }
    }
}