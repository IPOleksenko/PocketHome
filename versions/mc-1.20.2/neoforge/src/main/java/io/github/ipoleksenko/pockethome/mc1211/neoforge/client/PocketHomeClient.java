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
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TickEvent;
import org.lwjgl.glfw.GLFW;

public final class PocketHomeClient {
    public static KeyMapping TOGGLE_KEY;
    private PocketHomeClient() {}

    public static void register(IEventBus modBus, ModContainer container) {
        modBus.addListener((RegisterDimensionSpecialEffectsEvent e) ->
            e.register(new ResourceLocation(PocketHomeConstants.MOD_ID, "pockethome"), new DimensionSpecialEffects.OverworldEffects())
        );
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            TOGGLE_KEY = new KeyMapping("key.pockethome.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.pockethome");
            e.register(TOGGLE_KEY);
        });
        NeoForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || TOGGLE_KEY == null) return;
            while (TOGGLE_KEY.consumeClick()) {
                PocketHomeNetworking.CHANNEL.sendToServer(new PocketHomeNetworking.ToggleRequestPacket());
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
}
