package io.github.ipoleksenko.pockethome.mc1710.ornithe;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.network.packet.CustomPayloadPacket;

public final class PocketHomeClient1710 implements ClientModInitializer {
    public static KeyBinding TOGGLE_KEY;

    @Override public void onInitializeClient() { PocketHomeMod.getConfigStore(); }

    public static void onClientTick(Minecraft mc) {
        if (TOGGLE_KEY == null || mc.player == null || mc.world == null || mc.screen != null) return;
        while (TOGGLE_KEY.consumeClick()) {
            if (mc.getNetworkHandler() != null) {
                mc.getNetworkHandler().sendPacket(new CustomPayloadPacket(PocketHomeMod.CHANNEL_TOGGLE, new byte[0]));
            }
        }
    }
}