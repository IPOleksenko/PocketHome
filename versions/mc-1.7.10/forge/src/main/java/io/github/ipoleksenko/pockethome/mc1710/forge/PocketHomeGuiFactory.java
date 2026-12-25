package io.github.ipoleksenko.pockethome.mc1710.forge;

import cpw.mods.fml.client.IModGuiFactory;
import cpw.mods.fml.client.config.GuiConfig;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.common.config.ConfigElement;

import java.util.Set;

/**
 * Registers Forge 1.7.10's built-in GuiConfig screen under Mods -> PocketHome -> Config.
 */
public final class PocketHomeGuiFactory implements IModGuiFactory {
    @Override
    public void initialize(Minecraft minecraftInstance) {
    }

    @Override
    public Class<? extends GuiScreen> mainConfigGuiClass() {
        return PocketHomeConfigGui.class;
    }

    @Override
    public Set<RuntimeOptionCategoryElement> runtimeGuiCategories() {
        return null;
    }

    @Override
    public RuntimeOptionGuiHandler getHandlerFor(RuntimeOptionCategoryElement element) {
        return null;
    }

    public static final class PocketHomeConfigGui extends GuiConfig {
        public PocketHomeConfigGui(GuiScreen parentScreen) {
            super(
                parentScreen,
                new ConfigElement(PocketHomeForgeConfig.CONFIG.getCategory(PocketHomeForgeConfig.CATEGORY_GENERAL)).getChildElements(),
                PocketHomeConstants.MOD_ID,
                true,
                true,
                "PocketHome Settings (Restart Required)"
            );
        }
    }
}
