package io.github.ipoleksenko.pockethome.mc1143.fabric.client;

import io.github.ipoleksenko.pockethome.mc1143.fabric.PocketHomeDimensionType;
import io.github.ipoleksenko.pockethome.mc1143.fabric.PocketHomeMod;
import io.netty.buffer.Unpooled;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.PacketByteBuf;

import java.util.UUID;

public final class PocketHomeClient implements ClientModInitializer {
    public static KeyBinding TOGGLE_KEY;

    @Override
    public void onInitializeClient() {
        TOGGLE_KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.pockethome.toggle",
            InputUtil.Type.KEYSYM,
            InputUtil.fromName("key.keyboard.h").getKeyCode(),
            "key.categories.pockethome"
        ));
        ClientPlayNetworking.registerGlobalReceiver(PocketHomeMod.REGISTER_DIM_ID, (client, handler, buf, sender) -> {
            int dimId = buf.readInt();
            UUID ownerUuid = new UUID(buf.readLong(), buf.readLong());
            client.execute(() -> PocketHomeDimensionType.getOrRegister(ownerUuid, dimId));
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || TOGGLE_KEY == null) return;
            while (TOGGLE_KEY.wasPressed()) {
                ClientPlayNetworking.send(PocketHomeMod.TOGGLE_REQUEST_ID, new PacketByteBuf(Unpooled.buffer()));
            }
        });
    }
}
