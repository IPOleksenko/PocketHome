package io.github.ipoleksenko.pockethome.mc16.forge;

import cpw.mods.fml.client.registry.KeyBindingRegistry;
import cpw.mods.fml.common.ITickHandler;
import cpw.mods.fml.common.TickType;
import cpw.mods.fml.common.network.PacketDispatcher;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.network.packet.Packet250CustomPayload;
import org.lwjgl.input.Keyboard;

import java.util.EnumSet;

public final class PocketHomeClientHandler extends KeyBindingRegistry.KeyHandler {
    public static final KeyBinding TOGGLE_KEY = new KeyBinding("Enter / Return PocketHome", Keyboard.KEY_H);

    public PocketHomeClientHandler() {
        super(new KeyBinding[]{TOGGLE_KEY}, new boolean[]{false});
    }

    @Override public String getLabel() { return "PocketHomeKeyHandler"; }
    @Override public EnumSet<TickType> ticks() { return EnumSet.of(TickType.CLIENT); }

    @Override
    public void keyDown(EnumSet<TickType> types, KeyBinding kb, boolean tickEnd, boolean isRepeat) {
        if (tickEnd && !isRepeat && kb == TOGGLE_KEY) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.thePlayer != null && mc.currentScreen == null) {
                PacketDispatcher.sendPacketToServer(new Packet250CustomPayload(PocketHomeMod.CHANNEL_NAME, new byte[]{1}));
            }
        }
    }

    @Override public void keyUp(EnumSet<TickType> types, KeyBinding kb, boolean tickEnd) {}

    public static final class SprintTickHandler implements ITickHandler {
        @Override public EnumSet<TickType> ticks() { return EnumSet.of(TickType.CLIENT); }
        @Override public String getLabel() { return "PocketHomeSprintTick"; }
        @Override public void tickStart(EnumSet<TickType> type, Object... tickData) {}

        @Override
        public void tickEnd(EnumSet<TickType> type, Object... tickData) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.thePlayer == null || mc.theWorld == null) return;
            if ("PocketHome".equals(mc.theWorld.getBiomeGenForCoords((int) Math.floor(mc.thePlayer.posX), (int) Math.floor(mc.thePlayer.posZ)).biomeName)
                && Keyboard.isKeyDown(Keyboard.KEY_LCONTROL)
                && mc.thePlayer.moveForward > 0.0F
                && !mc.thePlayer.isSneaking()
                && !mc.thePlayer.isUsingItem()
                && !mc.thePlayer.isCollidedHorizontally) {
                mc.thePlayer.setSprinting(true);
            }
        }
    }
}
