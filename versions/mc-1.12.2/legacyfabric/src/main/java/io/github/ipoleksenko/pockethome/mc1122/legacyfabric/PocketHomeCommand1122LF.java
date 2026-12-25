package io.github.ipoleksenko.pockethome.mc1122.legacyfabric;

import net.minecraft.command.AbstractCommand;
import net.minecraft.command.CommandSource;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.server.MinecraftServer;

public final class PocketHomeCommand1122LF extends AbstractCommand {
    @Override public String getCommandName() { return "pockethome"; }
    @Override public String getUsageTranslationKey(CommandSource source) { return "/pockethome"; }
    @Override public boolean method_3278(MinecraftServer server, CommandSource source) { return source instanceof ServerPlayerEntity; }
    @Override public void method_3279(MinecraftServer server, CommandSource source, String[] args) {
        if (source instanceof ServerPlayerEntity && PocketHomeServerManager1122LF.get() != null) {
            PocketHomeServerManager1122LF.get().requestToggle((ServerPlayerEntity) source);
        }
    }
}
