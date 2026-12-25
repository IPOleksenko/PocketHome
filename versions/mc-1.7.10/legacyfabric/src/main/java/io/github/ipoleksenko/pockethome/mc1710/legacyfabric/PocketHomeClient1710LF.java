package io.github.ipoleksenko.pockethome.mc1710.legacyfabric;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.network.packet.c2s.play.CustomPayloadC2SPacket;

public final class PocketHomeClient1710LF implements ClientModInitializer {
    public static KeyBinding TOGGLE_KEY;

    @Override
    public void onInitializeClient() {
        PocketHomeMod.getConfigStore();
    }

    public static void onClientTick(MinecraftClient mc) {
        if (TOGGLE_KEY == null || mc.field_3805 == null || mc.world == null || mc.currentScreen != null) return;
        while (TOGGLE_KEY.wasPressed()) {
            if (mc.getNetworkHandler() != null) {
                mc.getNetworkHandler().sendPacket(new CustomPayloadC2SPacket(PocketHomeMod.CHANNEL_TOGGLE, new byte[0]));
            }
        }
    }
}
