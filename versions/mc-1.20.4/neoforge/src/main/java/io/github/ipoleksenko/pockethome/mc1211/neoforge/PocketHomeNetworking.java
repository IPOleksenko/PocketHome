package io.github.ipoleksenko.pockethome.mc1211.neoforge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.mc1211.neoforge.client.PocketHomeClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlerEvent;
import net.neoforged.neoforge.network.registration.IPayloadRegistrar;

/**
 * NeoForge 20.4 (MC 1.20.4) networking using RegisterPayloadHandlerEvent.
 */
public final class PocketHomeNetworking {
    private PocketHomeNetworking() {}

    public static void registerPayloads(RegisterPayloadHandlerEvent event) {
        IPayloadRegistrar reg = event.registrar(PocketHomeConstants.MOD_ID).versioned("1");
        reg.play(ToggleRequestPayload.ID, ToggleRequestPayload::new, h -> h.server((payload, ctx) -> {
            ctx.workHandler().execute(() -> {
                if (ctx.player().orElse(null) instanceof ServerPlayer sp && PocketHomeMod.getActiveLevelManager() != null) {
                    PocketHomeMod.getActiveLevelManager().requestToggle(sp);
                }
            });
        }));
        reg.play(RegisterDimensionPayload.ID, RegisterDimensionPayload::new, h -> h.client((payload, ctx) ->
            ctx.workHandler().execute(() -> PocketHomeClient.onRegisterDimension(payload.dimensionId()))
        ));
        reg.play(ConfigSyncPayload.ID, ConfigSyncPayload::new, h -> h.client((payload, ctx) ->
            PocketHomeClient.SERVER_CONFIG_SNAPSHOT = payload
        ));
    }

    public static void sendRegisterDimension(ServerPlayer player, ResourceLocation dimId) {
        PacketDistributor.PLAYER.with(player).send(new RegisterDimensionPayload(dimId));
    }

    public static void sendConfigSync(ServerPlayer player, PocketHomeConfig cfg, boolean locked) {
        PacketDistributor.PLAYER.with(player).send(ConfigSyncPayload.fromConfig(cfg, locked));
    }

    public record ToggleRequestPayload() implements CustomPacketPayload {
        public static final ResourceLocation ID = new ResourceLocation(PocketHomeConstants.MOD_ID, "toggle_request");
        public ToggleRequestPayload(FriendlyByteBuf buf) { this(); }
        @Override public void write(FriendlyByteBuf buf) {}
        @Override public ResourceLocation id() { return ID; }
    }

    public record RegisterDimensionPayload(ResourceLocation dimensionId) implements CustomPacketPayload {
        public static final ResourceLocation ID = new ResourceLocation(PocketHomeConstants.MOD_ID, "register_dimension");
        public RegisterDimensionPayload(FriendlyByteBuf buf) { this(buf.readResourceLocation()); }
        @Override public void write(FriendlyByteBuf buf) { buf.writeResourceLocation(this.dimensionId); }
        @Override public ResourceLocation id() { return ID; }
    }

    public record ConfigSyncPayload(int maxBuildHeight, int platformSize, int borderRadiusChunks, int teleportDelaySeconds, boolean locked) implements CustomPacketPayload {
        public static final ResourceLocation ID = new ResourceLocation(PocketHomeConstants.MOD_ID, "config_sync");
        public ConfigSyncPayload(FriendlyByteBuf buf) { this(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean()); }
        @Override public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(maxBuildHeight); buf.writeVarInt(platformSize);
            buf.writeVarInt(borderRadiusChunks); buf.writeVarInt(teleportDelaySeconds); buf.writeBoolean(locked);
        }
        @Override public ResourceLocation id() { return ID; }
        public static ConfigSyncPayload fromConfig(PocketHomeConfig cfg, boolean locked) {
            return new ConfigSyncPayload(cfg.getMaxBuildHeight(), cfg.getPlatformSize(), cfg.getBorderRadiusChunks(), cfg.getTeleportDelaySeconds(), locked);
        }
    }
}
