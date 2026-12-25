package io.github.ipoleksenko.pockethome.mc1152.forge.client;

import io.github.ipoleksenko.pockethome.mc1152.forge.PocketHomeDimensionType;
import io.github.ipoleksenko.pockethome.mc1152.forge.PocketHomeNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.util.InputMappings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;

import java.util.UUID;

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

    public static void onRegisterDimension(UUID ownerUuid, int dimId) {
        PocketHomeDimensionType.getOrRegister(ownerUuid, dimId);
    }
}
