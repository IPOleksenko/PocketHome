package io.github.ipoleksenko.pockethome.mc2641.fabric;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public final class PocketHomeNetworking {
    private static boolean registered = false;

    public record ToggleRequestPayload() implements CustomPacketPayload {
        public static final Type<ToggleRequestPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "toggle_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ToggleRequestPayload> CODEC =
            StreamCodec.unit(new ToggleRequestPayload());
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record RegisterDimensionPayload(Identifier dimensionId) implements CustomPacketPayload {
        public static final Type<RegisterDimensionPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "register_dim"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RegisterDimensionPayload> CODEC =
            StreamCodec.composite(Identifier.STREAM_CODEC, RegisterDimensionPayload::dimensionId, RegisterDimensionPayload::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void registerPayloads() {
        if (registered) return;
        registered = true;
        PayloadTypeRegistry.serverboundPlay().register(ToggleRequestPayload.TYPE, ToggleRequestPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RegisterDimensionPayload.TYPE, RegisterDimensionPayload.CODEC);
    }

    public static void sendRegisterDimension(ServerPlayer player, Identifier dimId) {
        if (ServerPlayNetworking.canSend(player, RegisterDimensionPayload.TYPE)) {
            ServerPlayNetworking.send(player, new RegisterDimensionPayload(dimId));
        }
    }
}
