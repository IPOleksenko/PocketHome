package io.github.ipoleksenko.pockethome.mc1211.forge.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.mc1211.forge.PocketHomeNetworking;
import io.github.ipoleksenko.pockethome.shared.modern.mixin.ClientPacketListenerMixin;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Client entrypoint for MC 1.21.9-1.21.10 Forge (EventBus 7 + KeyMapping.Category).
 */
public final class PocketHomeClient {
    public static final KeyMapping.Category POCKET_CATEGORY = KeyMapping.Category.register(
        ResourceLocation.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "pockethome")
    );
    public static KeyMapping TOGGLE_KEY;
    private PocketHomeClient() {}

    public static void register(BusGroup modBusGroup) {
        RegisterKeyMappingsEvent.getBus(modBusGroup).addListener(e -> {
            TOGGLE_KEY = new KeyMapping("key.pockethome.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, POCKET_CATEGORY);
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

    public static void onRegisterDimension(ResourceLocation dimId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, dimId);
            ((ClientPacketListenerMixin) mc.getConnection()).pockethome$getLevels().add(key);
        }
    }
}
