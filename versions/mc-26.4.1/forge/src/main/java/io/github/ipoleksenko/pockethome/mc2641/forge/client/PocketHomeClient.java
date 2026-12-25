package io.github.ipoleksenko.pockethome.mc2641.forge.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.mc2641.forge.PocketHomeNetworking;
import io.github.ipoleksenko.pockethome.shared.unobf.mixin.ClientPacketListenerMixin;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.network.PacketDistributor;

public final class PocketHomeClient {
    public static final KeyMapping.Category POCKET_CATEGORY = KeyMapping.Category.register(
        Identifier.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "pockethome")
    );
    public static KeyMapping TOGGLE_KEY;
    private PocketHomeClient() {}

    public static void register() {
        RegisterKeyMappingsEvent.BUS.addListener(e -> {
            TOGGLE_KEY = new KeyMapping("key.pockethome.toggle", InputConstants.Type.KEYBOARD, InputConstants.KEY_H, POCKET_CATEGORY);
            e.register(TOGGLE_KEY);
        });
        TickEvent.ClientTickEvent.Post.BUS.addListener(e -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || TOGGLE_KEY == null) return;
            while (TOGGLE_KEY.consumeClick()) {
                PocketHomeNetworking.CHANNEL.send(new PocketHomeNetworking.ToggleRequestPacket(), PacketDistributor.SERVER.noArg());
            }
        });
    }

    public static void onRegisterDimension(Identifier dimId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, dimId);
            ((ClientPacketListenerMixin) mc.getConnection()).pockethome$getLevels().add(key);
        }
    }
}