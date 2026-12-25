package io.github.ipoleksenko.pockethome.mc1122.ornithe;

import io.netty.buffer.Unpooled;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.c2s.play.CustomPayloadC2SPacket;

public final class PocketHomeClient1122 implements ClientModInitializer {
    public static KeyBinding TOGGLE_KEY;
    @Override public void onInitializeClient() { PocketHomeMod.getConfigStore(); }

    public static void onClientTick(Minecraft mc) {
        if (TOGGLE_KEY == null || mc.player == null || mc.world == null || mc.screen != null) return;
        while (TOGGLE_KEY.consumeClick()) {
            if (mc.getNetworkHandler() != null) {
                mc.getNetworkHandler().sendPacket(new CustomPayloadC2SPacket(PocketHomeMod.CHANNEL_TOGGLE, new PacketByteBuf(Unpooled.buffer(0))));
            }
        }
    }
}
