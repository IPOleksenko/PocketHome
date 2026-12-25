package io.github.ipoleksenko.pockethome.mc1122.forge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import org.lwjgl.input.Keyboard;

public final class PocketHomeClientHandler {
    public static final KeyBinding TOGGLE_KEY = new KeyBinding("key.pockethome.toggle", Keyboard.KEY_H, "key.categories.pockethome");
    public static void register() { ClientRegistry.registerKeyBinding(TOGGLE_KEY); }

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        if (Minecraft.getMinecraft().thePlayer != null && TOGGLE_KEY.isPressed()) {
            PocketHomeNetwork.CHANNEL.sendToServer(new PocketHomeNetwork.ToggleRequestPacket());
        }
    }

    @SubscribeEvent
    public void onClientPlayerTick(net.minecraftforge.fml.common.gameevent.TickEvent.PlayerTickEvent event) {
        if (event.phase != net.minecraftforge.fml.common.gameevent.TickEvent.Phase.START || !event.player.worldObj.isRemote) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || event.player != mc.thePlayer) return;
        if ("PocketHome".equals(mc.theWorld.getBiome(mc.thePlayer.getPosition()).getBiomeName())
            && mc.gameSettings.keyBindSprint.isKeyDown()
            && mc.thePlayer.moveForward > 0.0F
            && !mc.thePlayer.isSneaking()
            && !mc.thePlayer.isHandActive()
            && !mc.thePlayer.isCollidedHorizontally) {
            mc.thePlayer.setSprinting(true);
        }
    }
}
