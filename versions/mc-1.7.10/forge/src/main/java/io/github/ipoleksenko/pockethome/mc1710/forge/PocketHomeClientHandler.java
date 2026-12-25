package io.github.ipoleksenko.pockethome.mc1710.forge;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;

/**
 * Registers configurable toggle keybind H under Options -> Controls -> PocketHome.
 */
public final class PocketHomeClientHandler {
    public static final KeyBinding TOGGLE_KEY = new KeyBinding("key.pockethome.toggle", Keyboard.KEY_H, "key.categories.pockethome");

    public static void register() {
        ClientRegistry.registerKeyBinding(TOGGLE_KEY);
        cpw.mods.fml.common.FMLCommonHandler.instance().bus().register(new PocketHomeClientHandler());
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        if (TOGGLE_KEY.isPressed()) {
            PocketHomeNetwork.CHANNEL.sendToServer(new PocketHomeNetwork.ToggleRequestPacket());
        }
    }

    @SubscribeEvent
    public void onClientPlayerTick(cpw.mods.fml.common.gameevent.TickEvent.PlayerTickEvent event) {
        if (event.phase != cpw.mods.fml.common.gameevent.TickEvent.Phase.START || !event.player.worldObj.isRemote) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || event.player != mc.thePlayer) return;
        if ("PocketHome".equals(mc.theWorld.getBiomeGenForCoords((int) Math.floor(mc.thePlayer.posX), (int) Math.floor(mc.thePlayer.posZ)).biomeName)
            && mc.gameSettings.keyBindSprint.getIsKeyPressed()
            && mc.thePlayer.moveForward > 0.0F
            && !mc.thePlayer.isSneaking()
            && !mc.thePlayer.isUsingItem()
            && !mc.thePlayer.isCollidedHorizontally) {
            mc.thePlayer.setSprinting(true);
        }
    }
}
