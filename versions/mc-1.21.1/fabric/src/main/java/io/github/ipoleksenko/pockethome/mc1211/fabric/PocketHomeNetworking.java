package io.github.ipoleksenko.pockethome.mc1211.fabric;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Typed CustomPacketPayload networking for PocketHome (MC 1.21.1).
 * Security: clients may only send an empty toggle request; UUID and config are strictly server-authoritative.
 */
public final class PocketHomeNetworking {
    private PocketHomeNetworking() {
    }

    public static void registerPayloads() {
        PayloadTypeRegistry.playC2S().register(ToggleRequestPayload.TYPE, ToggleRequestPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(RegisterDimensionPayload.TYPE, RegisterDimensionPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ConfigSyncPayload.TYPE, ConfigSyncPayload.CODEC);
    }

    /**
     * C2S: Empty toggle request. Server checks the authenticated player's UUID and state machine.
     */
    public record ToggleRequestPayload() implements CustomPacketPayload {
        public static final Type<ToggleRequestPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "toggle_request"));
        public static final StreamCodec<FriendlyByteBuf, ToggleRequestPayload> CODEC =
            StreamCodec.unit(new ToggleRequestPayload());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * S2C: Instructs the client to add a dynamically loaded PocketHome dimension key to its known level set
     * before teleporting into it.
     */
    public record RegisterDimensionPayload(ResourceLocation dimensionId) implements CustomPacketPayload {
        public static final Type<RegisterDimensionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "register_dimension"));
        public static final StreamCodec<FriendlyByteBuf, RegisterDimensionPayload> CODEC =
            StreamCodec.composite(
                ResourceLocation.STREAM_CODEC,
                RegisterDimensionPayload::dimensionId,
                RegisterDimensionPayload::new
            );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * S2C: Read-only snapshot of the server's locked PocketHome settings so the client GUI displays accurate values.
     */
    public record ConfigSyncPayload(
        int maxBuildHeight,
        int platformSize,
        int borderRadiusChunks,
        int teleportDelaySeconds,
        boolean locked
    ) implements CustomPacketPayload {
        public static final Type<ConfigSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "config_sync"));
        public static final StreamCodec<FriendlyByteBuf, ConfigSyncPayload> CODEC =
            StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ConfigSyncPayload::maxBuildHeight,
                ByteBufCodecs.VAR_INT, ConfigSyncPayload::platformSize,
                ByteBufCodecs.VAR_INT, ConfigSyncPayload::borderRadiusChunks,
                ByteBufCodecs.VAR_INT, ConfigSyncPayload::teleportDelaySeconds,
                ByteBufCodecs.BOOL, ConfigSyncPayload::locked,
                ConfigSyncPayload::new
            );

        public static ConfigSyncPayload fromConfig(PocketHomeConfig cfg, boolean locked) {
            return new ConfigSyncPayload(
                cfg.getMaxBuildHeight(),
                cfg.getPlatformSize(),
                cfg.getBorderRadiusChunks(),
                cfg.getTeleportDelaySeconds(),
                locked
            );
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
