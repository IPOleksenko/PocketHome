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
import org.lwjgl.glfw.GLFW;

/**
 * Client entrypoint for MC 1.21.9-1.21.10 NeoForge (KeyMapping.Category + ClientPacketDistributor).
 */
public final class PocketHomeClient {
    public static final KeyMapping.Category POCKET_CATEGORY = KeyMapping.Category.register(
        ResourceLocation.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "pockethome")
    );
    public static KeyMapping TOGGLE_KEY;
    public static volatile PocketHomeNetworking.ConfigSyncPayload SERVER_CONFIG_SNAPSHOT = null;

    private PocketHomeClient() {}

    public static void register(IEventBus modBus, ModContainer container) {
        modBus.addListener((RegisterDimensionSpecialEffectsEvent e) ->
            e.register(
                ResourceLocation.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "pockethome"),
                new DimensionSpecialEffects.OverworldEffects()
            )
        );
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            TOGGLE_KEY = new KeyMapping("key.pockethome.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, POCKET_CATEGORY);
            e.register(TOGGLE_KEY);
        });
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
        Object payload = new PocketHomeNetworking.ToggleRequestPayload();
        for (String clsName : new String[]{
            "net.neoforged.neoforge.client.network.ClientPacketDistributor",
            "net.neoforged.neoforge.network.PacketDistributor"
        }) {
            try {
                Class<?> cls = Class.forName(clsName);
                for (java.lang.reflect.Method m : cls.getMethods()) {
                    if (m.getName().equals("sendToServer") && m.getParameterCount() == 1) {
                        m.invoke(null, payload);
                        return;
                    }
                }
            } catch (ClassNotFoundException ignored) {
            } catch (Exception e) {
                throw new RuntimeException("Failed sending ToggleRequestPayload via " + clsName, e);
            }
        }
        throw new IllegalStateException("No NeoForge sendToServer method found");
    }
}
