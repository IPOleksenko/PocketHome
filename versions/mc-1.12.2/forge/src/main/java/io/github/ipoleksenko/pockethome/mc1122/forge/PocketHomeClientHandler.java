package io.github.ipoleksenko.pockethome.mc1122.forge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import org.lwjgl.input.Keyboard;

/**
 * Registers configurable toggle keybind H under Options -> Controls -> PocketHome.
 * Mod settings use Forge's built-in Mods -> PocketHome -> Config (GuiConfig).
 */
public final class PocketHomeClientHandler {
    public static final KeyBinding TOGGLE_KEY = new KeyBinding("key.pockethome.toggle", Keyboard.KEY_H, "key.categories.pockethome");

    public static void register() {
        ClientRegistry.registerKeyBinding(TOGGLE_KEY);
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null) return;
        if (TOGGLE_KEY.isPressed()) {
            PocketHomeNetwork.CHANNEL.sendToServer(new PocketHomeNetwork.ToggleRequestPacket());
        }
    }

    @SubscribeEvent
    public void onClientPlayerTick(net.minecraftforge.fml.common.gameevent.TickEvent.PlayerTickEvent event) {
        if (event.phase != net.minecraftforge.fml.common.gameevent.TickEvent.Phase.START || !event.player.world.isRemote) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || event.player != mc.player) return;
        if ("PocketHome".equals(mc.world.getBiome(mc.player.getPosition()).getBiomeName())
            && mc.gameSettings.keyBindSprint.isKeyDown()
            && mc.player.moveForward > 0.0F
            && !mc.player.isSneaking()
            && !mc.player.isHandActive()
            && !mc.player.collidedHorizontally) {
            mc.player.setSprinting(true);
        }
    }
}
