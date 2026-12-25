package io.github.ipoleksenko.pockethome.mc1122.ornithe;

import net.minecraft.server.command.AbstractCommand;
import net.minecraft.server.command.source.CommandSource;
import net.minecraft.server.entity.living.player.ServerPlayerEntity;

public final class PocketHomeCommand1122 extends AbstractCommand {
    @Override public String getName() { return "pockethome"; }
    @Override public String getUsage(CommandSource source) { return "/pockethome"; }
    @Override public boolean canUse(CommandSource source) { return source instanceof ServerPlayerEntity; }
    @Override public void run(CommandSource source, String[] args) {
        if (source instanceof ServerPlayerEntity && PocketHomeServerManager1122.get() != null) {
            PocketHomeServerManager1122.get().requestToggle((ServerPlayerEntity) source);
        }
    }
    @Override public int compareTo(Object o) {
        return getName().compareTo(((net.minecraft.server.command.Command) o).getName());
    }
}