package io.github.ipoleksenko.pockethome.mc1122.forge;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;

public final class PocketHomeCommand extends CommandBase {
    @Override
    public String getName() {
        return "pockethome";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/pockethome [enter|return|status|config set <key> <value>]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
        // Vanilla MC 1.12.2 EntityPlayerMP.canUseCommand(0, name) returns FALSE in Survival without cheats
        // for any command not in {tell, help, me, trigger}. Override explicitly so all players can use /pockethome.
        return true;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) {
        if (args.length > 0 && "config".equalsIgnoreCase(args[0])) {
            sender.sendMessage(new TextComponentString("[PocketHome] " + PocketHomeMessages.CONFIG_LOCKED_EN));
            return;
        }
        if (args.length > 0 && "status".equalsIgnoreCase(args[0])) {
            PocketHomeConfig cfg = PocketHomeMod.CONFIG_STORE.getActiveConfig();
            sender.sendMessage(new TextComponentString(String.format(
                "[PocketHome] Locked=%s | MaxBuild=%d (SpawnY=%d) | Platform=%d | BorderR=%d ch | Delay=%ds | Worlds=%d",
                PocketHomeMod.CONFIG_STORE.isLocked(), cfg.getMaxBuildHeight(), cfg.getSpawnY(),
                cfg.getPlatformSize(), cfg.getBorderRadiusChunks(), cfg.getTeleportDelaySeconds(),
                PocketHomeMod.getLoadedCount()
            )));
            return;
        }
        if (!(sender instanceof EntityPlayerMP)) {
            sender.sendMessage(new TextComponentString("[PocketHome] Player only."));
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        if (args.length > 0 && "return".equalsIgnoreCase(args[0])) {
            PocketHomeMod.executeReturn(server, player, "command_return");
        } else {
            PocketHomeMod.requestToggle(server, player);
        }
    }
}
