package io.github.ipoleksenko.pockethome.mc1201.forge.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.mc1201.forge.PocketHomeNetworking;
import io.github.ipoleksenko.pockethome.shared.modern.mixin.ClientPacketListenerMixin;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class PocketHomeClient {
    public static KeyMapping TOGGLE_KEY;
    private PocketHomeClient() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterDimensionSpecialEffectsEvent e) ->
            e.register(new ResourceLocation(PocketHomeConstants.MOD_ID, "pockethome"), new DimensionSpecialEffects.OverworldEffects())
        );
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            TOGGLE_KEY = new KeyMapping("key.pockethome.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.pockethome");
            e.register(TOGGLE_KEY);
        });
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || TOGGLE_KEY == null) return;
            while (TOGGLE_KEY.consumeClick()) {
                PocketHomeNetworking.CHANNEL.send(new PocketHomeNetworking.ToggleRequestPacket(), PacketDistributor.SERVER.noArg());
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
