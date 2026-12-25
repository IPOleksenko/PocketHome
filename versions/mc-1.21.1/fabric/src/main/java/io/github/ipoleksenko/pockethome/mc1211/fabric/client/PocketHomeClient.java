package io.github.ipoleksenko.pockethome.mc1211.fabric.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.mc1211.fabric.PocketHomeNetworking;
import io.github.ipoleksenko.pockethome.shared.modern.mixin.ClientPacketListenerMixin;
import io.github.ipoleksenko.pockethome.shared.modern.mixin.DimensionSpecialEffectsAccessor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.lwjgl.glfw.GLFW;

/**
 * Client entrypoint for PocketHome (MC 1.21.1 Fabric):
 * - Registers Overworld-style DimensionSpecialEffects under pockethome:pockethome (sun, moon, sky, zero void fog)
 * - Registers toggle hotkey (default H) in Options -> Controls -> PocketHome
 * - Mod configuration uses standard Fabric Mod Menu + Cloth Config (no custom settings GUI)
 */
public final class PocketHomeClient implements ClientModInitializer {
    public static KeyMapping TOGGLE_KEY;
    public static volatile PocketHomeNetworking.ConfigSyncPayload SERVER_CONFIG_SNAPSHOT = null;

    @Override
    public void onInitializeClient() {
        DimensionSpecialEffectsAccessor.pockethome$getEffects().put(
            ResourceLocation.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "pockethome"),
            new DimensionSpecialEffects.OverworldEffects()
        );

        TOGGLE_KEY = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.pockethome.toggle",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H,
            "key.categories.pockethome"
        ));

        ClientPlayNetworking.registerGlobalReceiver(PocketHomeNetworking.RegisterDimensionPayload.TYPE, (payload, context) -> {
            context.client().execute(() -> {
                if (context.client().getConnection() != null) {
                    ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, payload.dimensionId());
                    ((ClientPacketListenerMixin) context.client().getConnection()).pockethome$getLevels().add(key);
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(PocketHomeNetworking.ConfigSyncPayload.TYPE, (payload, context) -> {
            SERVER_CONFIG_SNAPSHOT = payload;
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) {
                SERVER_CONFIG_SNAPSHOT = null;
                return;
            }
            while (TOGGLE_KEY.consumeClick()) {
                sendToggleRequest();
            }
        });
    }

    public static void sendToggleRequest() {
        if (ClientPlayNetworking.canSend(PocketHomeNetworking.ToggleRequestPayload.TYPE)) {
            ClientPlayNetworking.send(new PocketHomeNetworking.ToggleRequestPayload());
        }
    }

    public static boolean isPlayerInsidePocketHome() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null
            && PocketHomeConstants.isPocketHomeDimensionId(mc.level.dimension().location().toString());
    }

    public static boolean isWorldRunning() {
        return Minecraft.getInstance().level != null || Minecraft.getInstance().getSingleplayerServer() != null;
    }

    public static PocketHomeConfig getDisplayConfig() {
        PocketHomeConfig local = io.github.ipoleksenko.pockethome.mc1211.fabric.PocketHomeMod.CONFIG_STORE.getActiveConfig();
        PocketHomeNetworking.ConfigSyncPayload sync = SERVER_CONFIG_SNAPSHOT;
        if (sync != null && Minecraft.getInstance().level != null) {
            return new PocketHomeConfig(
                sync.maxBuildHeight(),
                sync.platformSize(),
                sync.borderRadiusChunks(),
                sync.teleportDelaySeconds(),
                local.getExtraBlocks()
            );
        }
        return local;
    }
}
