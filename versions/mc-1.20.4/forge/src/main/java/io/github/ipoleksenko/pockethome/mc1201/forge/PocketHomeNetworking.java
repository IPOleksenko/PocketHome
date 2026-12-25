package io.github.ipoleksenko.pockethome.mc1201.forge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.mc1201.forge.client.PocketHomeClient;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

/**
 * Forge 1.20.2-1.20.4 networking (ChannelBuilder + CustomPayloadEvent.Context).
 */
public final class PocketHomeNetworking {
    private static final int PROTOCOL = 1;
    public static final SimpleChannel CHANNEL = ChannelBuilder
        .named(new ResourceLocation(PocketHomeConstants.MOD_ID, "main"))
        .networkProtocolVersion(PROTOCOL)
        .simpleChannel();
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
            .encoder((p, buf) -> buf.writeResourceLocation(p.dimId))
            .decoder(buf -> new RegisterDimPacket(buf.readResourceLocation()))
            .consumerMainThread((p, ctx) -> PocketHomeClient.onRegisterDimension(p.dimId))
            .add();
        CHANNEL.messageBuilder(ConfigSyncPacket.class)
            .encoder((p, buf) -> {
                buf.writeVarInt(p.maxBuildHeight);
                buf.writeVarInt(p.platformSize);
                buf.writeVarInt(p.borderRadiusChunks);
                buf.writeVarInt(p.teleportDelaySeconds);
                buf.writeBoolean(p.locked);
            })
            .decoder(buf -> new ConfigSyncPacket(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean()))
            .consumerMainThread((p, ctx) -> {})
            .add();
    }

    public static void sendRegisterDimension(ServerPlayer player, ResourceLocation dimId) {
        CHANNEL.send(new RegisterDimPacket(dimId), PacketDistributor.PLAYER.with(player));
    }

    public static void sendConfigSync(ServerPlayer player, PocketHomeConfig cfg, boolean locked) {
        CHANNEL.send(new ConfigSyncPacket(
            cfg.getMaxBuildHeight(), cfg.getPlatformSize(), cfg.getBorderRadiusChunks(), cfg.getTeleportDelaySeconds(), locked
        ), PacketDistributor.PLAYER.with(player));
    }

    public static final class ToggleRequestPacket {}
    public static final class RegisterDimPacket {
        public final ResourceLocation dimId;
        public RegisterDimPacket(ResourceLocation dimId) { this.dimId = dimId; }
    }
    public static final class ConfigSyncPacket {
        public final int maxBuildHeight, platformSize, borderRadiusChunks, teleportDelaySeconds;
        public final boolean locked;
        public ConfigSyncPacket(int maxBuildHeight, int platformSize, int borderRadiusChunks, int teleportDelaySeconds, boolean locked) {
            this.maxBuildHeight = maxBuildHeight; this.platformSize = platformSize;
            this.borderRadiusChunks = borderRadiusChunks; this.teleportDelaySeconds = teleportDelaySeconds; this.locked = locked;
        }
    }
}
