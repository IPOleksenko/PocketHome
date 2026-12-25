package io.github.ipoleksenko.pockethome.mc1165.forge.client;

import io.github.ipoleksenko.pockethome.mc1165.forge.PocketHomeNetworking;
import io.github.ipoleksenko.pockethome.mc1165.forge.mixin.ClientPacketListenerMixin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.util.InputMappings;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;

public final class PocketHomeClient {
    public static KeyBinding TOGGLE_KEY;
    private PocketHomeClient() {}

    public static void register() {
        TOGGLE_KEY = new KeyBinding("key.pockethome.toggle", InputMappings.Type.KEYSYM, InputMappings.getInputByName("key.keyboard.h").getKeyCode(), "key.categories.pockethome");
        ClientRegistry.registerKeyBinding(TOGGLE_KEY);
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || TOGGLE_KEY == null) return;
            while (TOGGLE_KEY.isPressed()) {
                PocketHomeNetworking.CHANNEL.sendToServer(new PocketHomeNetworking.TogglePacket());
            }
        });
    }

    public static void onRegisterDimension(ResourceLocation dimId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            RegistryKey<World> key = RegistryKey.func_240903_a_(Registry.WORLD_KEY, dimId);
            ((ClientPacketListenerMixin) mc.getConnection()).pockethome$getLevels().add(key);
        }
    }
}
