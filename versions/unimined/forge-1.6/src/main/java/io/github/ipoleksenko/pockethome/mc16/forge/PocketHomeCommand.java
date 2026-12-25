package io.github.ipoleksenko.pockethome.mc16.forge;

import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatMessageComponent;

public final class PocketHomeCommand extends CommandBase {
    @Override public String getCommandName() { return "pockethome"; }
    @Override public String getCommandUsage(ICommandSender sender) { return "/pockethome [enter|return|status|config]"; }
    @Override public int getRequiredPermissionLevel() { return 0; }
    @Override public boolean canCommandSenderUseCommand(ICommandSender sender) { return true; }
    @Override public int compareTo(Object o) { return 0; }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length > 0 && "config".equalsIgnoreCase(args[0])) {
            sender.sendChatToPlayer(ChatMessageComponent.createFromText("[PocketHome] " + PocketHomeMessages.CONFIG_LOCKED_EN));
            return;
        }
        if (args.length > 0 && "status".equalsIgnoreCase(args[0])) {
            PocketHomeConfig cfg = PocketHomeMod.CONFIG_STORE.getActiveConfig();
            sender.sendChatToPlayer(ChatMessageComponent.createFromText(String.format(
                "[PocketHome] Locked=%s | MaxBuild=%d (SpawnY=%d) | Platform=%d | BorderR=%d ch | Delay=%ds | Worlds=%d",
                PocketHomeMod.CONFIG_STORE.isLocked(), cfg.getMaxBuildHeight(), cfg.getSpawnY(),
                cfg.getPlatformSize(), cfg.getBorderRadiusChunks(), cfg.getTeleportDelaySeconds(),
                PocketHomeMod.getLoadedCount()
            )));
            return;
        }
        if (!(sender instanceof EntityPlayerMP)) {
            sender.sendChatToPlayer(ChatMessageComponent.createFromText("[PocketHome] Player only."));
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        MinecraftServer server = MinecraftServer.getServer();
        if (args.length > 0 && "return".equalsIgnoreCase(args[0])) {
            PocketHomeMod.executeReturn(server, player, "command_return");
        } else {
            PocketHomeMod.requestToggle(server, player);
        }
    }
}
