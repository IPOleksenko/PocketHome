package io.github.ipoleksenko.pockethome.mc2641.neoforge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.mc2641.neoforge.client.PocketHomeClient;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class PocketHomeNetworking {
    private PocketHomeNetworking() {}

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

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(ToggleRequestPayload.TYPE, ToggleRequestPayload.CODEC, (payload, ctx) ->
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && PocketHomeMod.getActiveLevelManager() != null) {
                    PocketHomeMod.getActiveLevelManager().requestToggle(sp);
                }
            })
        );
        registrar.playToClient(RegisterDimensionPayload.TYPE, RegisterDimensionPayload.CODEC, (payload, ctx) ->
            ctx.enqueueWork(() -> PocketHomeClient.onRegisterDimension(payload.dimensionId()))
        );
    }

    public static void sendRegisterDimension(ServerPlayer player, Identifier dimId) {
        PacketDistributor.sendToPlayer(player, new RegisterDimensionPayload(dimId));
    }
}
