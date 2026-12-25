package io.github.ipoleksenko.pockethome.mc1132.legacyfabric.mixin;

import com.mojang.brigadier.CommandDispatcher;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import io.github.ipoleksenko.pockethome.mc1132.legacyfabric.PocketHomeLevelManager;
import io.github.ipoleksenko.pockethome.mc1132.legacyfabric.PocketHomeMod;
import net.minecraft.class_3915;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.server.command.CommandManager;
import net.minecraft.text.LiteralText;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CommandManager.class)
public abstract class CommandManagerMixin {
    @Shadow @Final private CommandDispatcher<class_3915> field_19323;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void pockethome$registerCommand(boolean dedicated, CallbackInfo ci) {
        this.field_19323.register(CommandManager.method_17529("pockethome")
            .executes(ctx -> {
                PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
                if (ctx.getSource().method_17469() instanceof ServerPlayerEntity && mgr != null) {
                    mgr.requestToggle((ServerPlayerEntity) ctx.getSource().method_17469());
                    return 1;
                }
                return 0;
            })
            .then(CommandManager.method_17529("status").executes(ctx -> {
                PocketHomeConfig cfg = PocketHomeMod.CONFIG_STORE.getActiveConfig();
                PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
                ctx.getSource().method_17459(new LiteralText(String.format(
                    "[PocketHome] Locked=%s | MaxBuild=%d (SpawnY=%d) | Platform=%d | BorderR=%d ch | Delay=%ds | Worlds=%d",
                    PocketHomeMod.CONFIG_STORE.isLocked(), cfg.getMaxBuildHeight(), cfg.getSpawnY(),
                    cfg.getPlatformSize(), cfg.getBorderRadiusChunks(), cfg.getTeleportDelaySeconds(),
                    mgr == null ? 0 : mgr.getLoadedWorlds().size()
                )), false);
                return 1;
            }))
            .then(CommandManager.method_17529("config").then(CommandManager.method_17529("set").executes(ctx -> {
                ctx.getSource().method_17458(new LiteralText("[PocketHome] " + PocketHomeMessages.CONFIG_LOCKED_EN));
                return 0;
            })))
        );
    }
}
