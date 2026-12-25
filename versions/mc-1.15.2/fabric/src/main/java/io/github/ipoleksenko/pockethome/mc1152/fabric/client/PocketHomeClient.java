package io.github.ipoleksenko.pockethome.mc1152.fabric.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.ipoleksenko.pockethome.mc1152.fabric.PocketHomeDimensionType;
import io.github.ipoleksenko.pockethome.mc1152.fabric.PocketHomeMod;
import io.netty.buffer.Unpooled;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

public final class PocketHomeClient implements ClientModInitializer {
    public static KeyMapping TOGGLE_KEY;

    @Override
    public void onInitializeClient() {
        TOGGLE_KEY = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.pockethome.toggle",
            InputConstants.Type.KEYSYM,
            InputConstants.getKey("key.keyboard.h").getValue(),
            "key.categories.pockethome"
        ));
        ClientPlayNetworking.registerGlobalReceiver(PocketHomeMod.REGISTER_DIM_ID, (client, handler, buf, responseSender) -> {
            int dimId = buf.readInt();
            UUID ownerUuid = new UUID(buf.readLong(), buf.readLong());
            client.execute(() -> PocketHomeDimensionType.getOrRegister(ownerUuid, dimId));
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || TOGGLE_KEY == null) return;
            while (TOGGLE_KEY.consumeClick()) {
                ClientPlayNetworking.send(PocketHomeMod.TOGGLE_REQUEST_ID, new FriendlyByteBuf(Unpooled.buffer()));
            }
        });
    }
}
