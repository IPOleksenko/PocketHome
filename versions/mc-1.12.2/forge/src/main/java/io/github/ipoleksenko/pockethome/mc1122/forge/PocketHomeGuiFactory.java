package io.github.ipoleksenko.pockethome.mc1122.forge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.fml.client.IModGuiFactory;
import net.minecraftforge.fml.client.config.GuiConfig;

import java.util.Set;

/**
 * Registers Forge's built-in GuiConfig screen under Mods -> PocketHome -> Config.
 */
public final class PocketHomeGuiFactory implements IModGuiFactory {
    @Override
    public void initialize(Minecraft minecraftInstance) {
    }

    @Override
    public boolean hasConfigGui() {
        return true;
    }

    @Override
    public GuiScreen createConfigGui(GuiScreen parentScreen) {
        return new GuiConfig(
            parentScreen,
            new ConfigElement(PocketHomeForgeConfig.CONFIG.getCategory(PocketHomeForgeConfig.CATEGORY_GENERAL)).getChildElements(),
            PocketHomeConstants.MOD_ID,
            true,
            true,
            "PocketHome Settings (Restart Required)"
        );
    }

    @Override
    public Set<RuntimeOptionCategoryElement> runtimeGuiCategories() {
        return null;
    }
}
