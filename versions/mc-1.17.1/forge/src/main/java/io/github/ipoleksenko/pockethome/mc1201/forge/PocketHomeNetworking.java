package io.github.ipoleksenko.pockethome.mc1201.forge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.mc1201.forge.client.PocketHomeClient;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fmllegacy.network.NetworkDirection;
import net.minecraftforge.fmllegacy.network.NetworkEvent;
import net.minecraftforge.fmllegacy.network.NetworkRegistry;
import net.minecraftforge.fmllegacy.network.PacketDistributor;
import net.minecraftforge.fmllegacy.network.simple.SimpleChannel;

/**
 * Forge 1.17.1 SimpleChannel networking (net.minecraftforge.fmllegacy.network.*).
 */
public final class PocketHomeNetworking {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(PocketHomeConstants.MOD_ID, "main"),
        () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals
    );
    private static boolean registered = false;

    public static void register() {
        if (registered) return;
        registered = true;
        int id = 0;
        CHANNEL.messageBuilder(ToggleRequestPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
            .encoder((p, buf) -> {})
            .decoder(buf -> new ToggleRequestPacket())
            .consumer((p, ctxSupplier) -> {
                NetworkEvent.Context ctx = ctxSupplier.get();
                ctx.enqueueWork(() -> {
                    ServerPlayer sp = ctx.getSender();
                    if (sp != null && PocketHomeMod.getActiveLevelManager() != null) {
                        PocketHomeMod.getActiveLevelManager().requestToggle(sp);
                    }
                });
                ctx.setPacketHandled(true);
            }).add();
        CHANNEL.messageBuilder(RegisterDimPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((p, buf) -> buf.writeResourceLocation(p.dimId))
            .decoder(buf -> new RegisterDimPacket(buf.readResourceLocation()))
            .consumer((p, ctxSupplier) -> {
                NetworkEvent.Context ctx = ctxSupplier.get();
                ctx.enqueueWork(() -> PocketHomeClient.onRegisterDimension(p.dimId));
                ctx.setPacketHandled(true);
            }).add();
        CHANNEL.messageBuilder(ConfigSyncPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((p, buf) -> {
                buf.writeVarInt(p.maxBuildHeight);
                buf.writeVarInt(p.platformSize);
                buf.writeVarInt(p.borderRadiusChunks);
                buf.writeVarInt(p.teleportDelaySeconds);
                buf.writeBoolean(p.locked);
            })
            .decoder(buf -> new ConfigSyncPacket(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean()))
            .consumer((p, ctxSupplier) -> { ctxSupplier.get().setPacketHandled(true); })
            .add();
    }

    public static void sendRegisterDimension(ServerPlayer player, ResourceLocation dimId) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new RegisterDimPacket(dimId));
    }

    public static void sendConfigSync(ServerPlayer player, PocketHomeConfig cfg, boolean locked) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new ConfigSyncPacket(
            cfg.getMaxBuildHeight(), cfg.getPlatformSize(), cfg.getBorderRadiusChunks(), cfg.getTeleportDelaySeconds(), locked
        ));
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
