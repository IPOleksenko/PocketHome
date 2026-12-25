package io.github.ipoleksenko.pockethome.mc1211.neoforge.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.mc1211.neoforge.PocketHomeNetworking;
import io.github.ipoleksenko.pockethome.shared.modern.mixin.ClientPacketListenerMixin;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Client entrypoint for PocketHome (MC 1.21.1 NeoForge).
 * Uses NeoForge's built-in ConfigurationScreen backed by ModConfigSpec (no custom settings GUI).
 */
public final class PocketHomeClient {
    public static KeyMapping TOGGLE_KEY;
    public static volatile PocketHomeNetworking.ConfigSyncPayload SERVER_CONFIG_SNAPSHOT = null;

    private PocketHomeClient() {
    }

    public static void register(IEventBus modBus, ModContainer container) {
        modBus.addListener((RegisterDimensionSpecialEffectsEvent e) ->
            e.register(
                ResourceLocation.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "pockethome"),
                new DimensionSpecialEffects.OverworldEffects()
            )
        );
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            TOGGLE_KEY = new KeyMapping("key.pockethome.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.pockethome");
            e.register(TOGGLE_KEY);
        });
        // Built-in NeoForge Mods -> PocketHome -> Config screen (ConfigurationScreen).
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) {
                SERVER_CONFIG_SNAPSHOT = null;
                return;
            }
            if (TOGGLE_KEY != null) {
                while (TOGGLE_KEY.consumeClick()) sendToggleRequest();
            }
        });
    }

    public static void onRegisterDimension(ResourceLocation dimId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, dimId);
            ((ClientPacketListenerMixin) mc.getConnection()).pockethome$getLevels().add(key);
        }
    }

    public static void sendToggleRequest() {
        PacketDistributor.sendToServer(new PocketHomeNetworking.ToggleRequestPayload());
    }
}
