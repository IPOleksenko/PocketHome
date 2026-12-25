package io.github.ipoleksenko.pockethome.mc2641.fabric.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.mc2641.fabric.PocketHomeNetworking;
import io.github.ipoleksenko.pockethome.shared.unobf.mixin.ClientPacketListenerMixin;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class PocketHomeClient implements ClientModInitializer {
    public static final KeyMapping.Category POCKET_CATEGORY = KeyMapping.Category.register(
        Identifier.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "pockethome")
    );
    public static KeyMapping TOGGLE_KEY;

    @Override
    public void onInitializeClient() {
        TOGGLE_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.pockethome.toggle",
            InputConstants.Type.KEYBOARD,
            InputConstants.KEY_H,
            POCKET_CATEGORY
        ));

        ClientPlayNetworking.registerGlobalReceiver(PocketHomeNetworking.RegisterDimensionPayload.TYPE, (payload, ctx) ->
            ctx.client().execute(() -> {
                if (ctx.client().getConnection() != null) {
                    ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, payload.dimensionId());
                    ((ClientPacketListenerMixin) ctx.client().getConnection()).pockethome$getLevels().add(key);
                }
            })
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;
            while (TOGGLE_KEY.consumeClick()) {
                if (ClientPlayNetworking.canSend(PocketHomeNetworking.ToggleRequestPayload.TYPE)) {
                    ClientPlayNetworking.send(new PocketHomeNetworking.ToggleRequestPayload());
                }
            }
        });
    }
}
