package io.github.ipoleksenko.pockethome.mc1201.fabric;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public final class PocketHomeNetworking {
    public static final ResourceLocation TOGGLE_REQUEST_ID = new ResourceLocation(PocketHomeConstants.MOD_ID, "toggle_request");
    public static final ResourceLocation REGISTER_DIM_ID = new ResourceLocation(PocketHomeConstants.MOD_ID, "register_dimension");
    public static final ResourceLocation CONFIG_SYNC_ID = new ResourceLocation(PocketHomeConstants.MOD_ID, "config_sync");

    private PocketHomeNetworking() {
    }

    public static void registerServerReceivers() {
        ServerPlayNetworking.registerGlobalReceiver(TOGGLE_REQUEST_ID, (server, player, handler, buf, responseSender) ->
            server.execute(() -> {
                PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
                if (mgr != null) mgr.requestToggle(player);
            })
        );
    }

    public static void sendRegisterDimension(ServerPlayer player, ResourceLocation dimId) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeResourceLocation(dimId);
        ServerPlayNetworking.send(player, REGISTER_DIM_ID, buf);
    }

    public static void sendConfigSync(ServerPlayer player, PocketHomeConfig cfg, boolean locked) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(cfg.getMaxBuildHeight());
        buf.writeVarInt(cfg.getPlatformSize());
        buf.writeVarInt(cfg.getBorderRadiusChunks());
        buf.writeVarInt(cfg.getTeleportDelaySeconds());
        buf.writeBoolean(locked);
        ServerPlayNetworking.send(player, CONFIG_SYNC_ID, buf);
    }

    public static final class ConfigSyncSnapshot {
        public final int maxBuildHeight;
        public final int platformSize;
        public final int borderRadiusChunks;
        public final int teleportDelaySeconds;
        public final boolean locked;

        public ConfigSyncSnapshot(int maxBuildHeight, int platformSize, int borderRadiusChunks, int teleportDelaySeconds, boolean locked) {
            this.maxBuildHeight = maxBuildHeight;
            this.platformSize = platformSize;
            this.borderRadiusChunks = borderRadiusChunks;
            this.teleportDelaySeconds = teleportDelaySeconds;
            this.locked = locked;
        }
    }
}
