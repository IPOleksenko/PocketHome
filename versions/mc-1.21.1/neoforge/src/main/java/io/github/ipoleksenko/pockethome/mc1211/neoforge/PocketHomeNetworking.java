package io.github.ipoleksenko.pockethome.mc1211.neoforge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.mc1211.neoforge.client.PocketHomeClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class PocketHomeNetworking {
    private PocketHomeNetworking() {
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(
            ToggleRequestPayload.TYPE,
            ToggleRequestPayload.CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
                    if (mgr != null) mgr.requestToggle(sp);
                }
            })
        );
        registrar.playToClient(
            RegisterDimensionPayload.TYPE,
            RegisterDimensionPayload.CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> PocketHomeClient.onRegisterDimension(payload.dimensionId()))
        );
        registrar.playToClient(
            ConfigSyncPayload.TYPE,
            ConfigSyncPayload.CODEC,
            (payload, ctx) -> PocketHomeClient.SERVER_CONFIG_SNAPSHOT = payload
        );
    }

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

    public record RegisterDimensionPayload(ResourceLocation dimensionId) implements CustomPacketPayload {
        public static final Type<RegisterDimensionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "register_dimension"));
        public static final StreamCodec<FriendlyByteBuf, RegisterDimensionPayload> CODEC =
            StreamCodec.composite(ResourceLocation.STREAM_CODEC, RegisterDimensionPayload::dimensionId, RegisterDimensionPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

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
                cfg.getMaxBuildHeight(), cfg.getPlatformSize(), cfg.getBorderRadiusChunks(),
                cfg.getTeleportDelaySeconds(), locked
            );
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
