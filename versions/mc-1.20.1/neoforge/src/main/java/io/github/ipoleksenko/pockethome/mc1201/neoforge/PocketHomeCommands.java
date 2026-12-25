package io.github.ipoleksenko.pockethome.mc1201.neoforge;

import com.mojang.brigadier.CommandDispatcher;
import io.github.ipoleksenko.pockethome.shared.modern.ModernMojangShared;
import net.minecraft.commands.CommandSourceStack;

public final class PocketHomeCommands {
    private PocketHomeCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        ModernMojangShared.registerCommands(
            dispatcher,
            PocketHomeMod.CONFIG_STORE,
            p -> { PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager(); if (mgr != null) mgr.requestToggle(p); },
            p -> { PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager(); if (mgr != null) mgr.executeReturn(p, "command_return"); },
            (p, target) -> { PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager(); if (mgr != null) mgr.requestExplicitEnter(p, target); },
            () -> { PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager(); return mgr == null ? 0 : mgr.getLoadedWorlds().size(); }
        );
    }
}
