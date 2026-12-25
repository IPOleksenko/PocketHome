package io.github.ipoleksenko.pockethome.mc1165.fabric.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.ipoleksenko.pockethome.mc1165.fabric.PocketHomeMod;
import io.github.ipoleksenko.pockethome.mc1165.fabric.mixin.ClientPacketListenerMixin;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.lwjgl.glfw.GLFW;

public final class PocketHomeClient implements ClientModInitializer {
    public static KeyMapping TOGGLE_KEY;

    @Override
    public void onInitializeClient() {
        TOGGLE_KEY = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.pockethome.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.pockethome"
        ));

        ClientPlayNetworking.registerGlobalReceiver(PocketHomeMod.REGISTER_DIM_ID, (client, handler, buf, responseSender) -> {
            ResourceLocation dimId = buf.readResourceLocation();
            client.execute(() -> {
                if (client.getConnection() != null) {
                    ResourceKey<Level> key = ResourceKey.create(Registry.DIMENSION_REGISTRY, dimId);
                    ((ClientPacketListenerMixin) client.getConnection()).pockethome$getLevels().add(key);
                }
            });
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;
            while (TOGGLE_KEY.consumeClick()) {
                if (ClientPlayNetworking.canSend(PocketHomeMod.TOGGLE_REQUEST_ID)) {
                    ClientPlayNetworking.send(PocketHomeMod.TOGGLE_REQUEST_ID, PacketByteBufs.empty());
                }
            }
        });
    }
}
