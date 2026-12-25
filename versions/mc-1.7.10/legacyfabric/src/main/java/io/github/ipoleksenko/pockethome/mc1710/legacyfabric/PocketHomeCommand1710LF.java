package io.github.ipoleksenko.pockethome.mc1710.legacyfabric;

import net.minecraft.command.AbstractCommand;
import net.minecraft.command.Command;
import net.minecraft.command.CommandSource;
import net.minecraft.entity.player.ServerPlayerEntity;

public final class PocketHomeCommand1710LF extends AbstractCommand {
    @Override public String getCommandName() { return "pockethome"; }
    @Override public String getUsageTranslationKey(CommandSource source) { return "/pockethome"; }
    @Override public boolean isAccessible(CommandSource source) { return source instanceof ServerPlayerEntity; }

    @Override
    public void execute(CommandSource source, String[] args) {
        if (!(source instanceof ServerPlayerEntity)) return;
        PocketHomeServerManager1710LF mgr = PocketHomeServerManager1710LF.get();
        if (mgr != null) mgr.requestToggle((ServerPlayerEntity) source);
    }

    @Override
    public int compareTo(Object o) {
        return getCommandName().compareTo(((Command) o).getCommandName());
    }
}
