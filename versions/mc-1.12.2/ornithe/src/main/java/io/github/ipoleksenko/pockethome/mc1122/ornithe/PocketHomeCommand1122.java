package io.github.ipoleksenko.pockethome.mc1122.ornithe;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.AbstractCommand;
import net.minecraft.server.command.source.CommandSource;
import net.minecraft.server.entity.living.player.ServerPlayerEntity;

public final class PocketHomeCommand1122 extends AbstractCommand {
    @Override public String getName() { return "pockethome"; }
    @Override public String getUsage(CommandSource source) { return "/pockethome"; }
    @Override public boolean canUse(MinecraftServer server, CommandSource source) { return source instanceof ServerPlayerEntity; }
    @Override public void run(MinecraftServer server, CommandSource source, String[] args) {
        if (source instanceof ServerPlayerEntity && PocketHomeServerManager1122.get() != null) {
            PocketHomeServerManager1122.get().requestToggle((ServerPlayerEntity) source);
        }
    }
}
