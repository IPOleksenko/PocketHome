package io.github.ipoleksenko.pockethome.mc1122.legacyfabric;

import net.minecraft.command.AbstractCommand;
import net.minecraft.command.CommandSource;
import net.minecraft.entity.player.ServerPlayerEntity;

public final class PocketHomeCommand1122LF extends AbstractCommand {
    @Override public String getCommandName() { return "pockethome"; }
    @Override public String getUsageTranslationKey(CommandSource source) { return "/pockethome"; }
    @Override public boolean isAccessible(CommandSource source) { return source instanceof ServerPlayerEntity; }
    @Override public void execute(CommandSource source, String[] args) {
        if (source instanceof ServerPlayerEntity && PocketHomeServerManager1122LF.get() != null) {
            PocketHomeServerManager1122LF.get().requestToggle((ServerPlayerEntity) source);
        }
    }
    @Override public int compareTo(Object o) {
        return getCommandName().compareTo(((net.minecraft.command.Command) o).getCommandName());
    }
}