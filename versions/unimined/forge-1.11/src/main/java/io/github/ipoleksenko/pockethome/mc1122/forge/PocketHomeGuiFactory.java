package io.github.ipoleksenko.pockethome.mc1122.forge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.fml.client.IModGuiFactory;
import net.minecraftforge.fml.client.config.GuiConfig;

import java.util.Set;

public final class PocketHomeGuiFactory implements IModGuiFactory {
    @Override public void initialize(Minecraft minecraftInstance) {}
    public boolean hasConfigGui() { return true; }
    public GuiScreen createConfigGui(GuiScreen parentScreen) { return new PocketHomeConfigGui(parentScreen); }
    @Override public Class<? extends GuiScreen> mainConfigGuiClass() { return PocketHomeConfigGui.class; }
    @Override public Set<RuntimeOptionCategoryElement> runtimeGuiCategories() { return null; }
    @Override public RuntimeOptionGuiHandler getHandlerFor(RuntimeOptionCategoryElement element) { return null; }

    public static final class PocketHomeConfigGui extends GuiConfig {
        public PocketHomeConfigGui(GuiScreen parentScreen) {
            super(
                parentScreen,
                new ConfigElement(PocketHomeForgeConfig.CONFIG.getCategory(PocketHomeForgeConfig.CATEGORY_GENERAL)).getChildElements(),
                PocketHomeConstants.MOD_ID,
                true,
                true,
                "PocketHome Settings"
            );
        }
    }
}
