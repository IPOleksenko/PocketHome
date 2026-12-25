package io.github.ipoleksenko.pockethome.mc1201.forge.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.ipoleksenko.pockethome.mc1201.forge.PocketHomeNetworking;
import io.github.ipoleksenko.pockethome.shared.modern.mixin.ClientPacketListenerMixin;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fmlclient.registry.ClientRegistry;

public final class PocketHomeClient {
    public static KeyMapping TOGGLE_KEY;
    private PocketHomeClient() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((FMLClientSetupEvent e) -> {
            TOGGLE_KEY = new KeyMapping("key.pockethome.toggle", InputConstants.Type.KEYSYM, InputConstants.getKey("key.keyboard.h").getValue(), "key.categories.pockethome");
            ClientRegistry.registerKeyBinding(TOGGLE_KEY);
        });
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent e) -> {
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
            ResourceKey<Level> key = ResourceKey.create(Registry.DIMENSION_REGISTRY, dimId);
            ((ClientPacketListenerMixin) mc.getConnection()).pockethome$getLevels().add(key);
        }
    }
}
