package io.github.ipoleksenko.pockethome.mc1144.ornithe.mixin;

import com.mojang.brigadier.CommandDispatcher;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import io.github.ipoleksenko.pockethome.mc1144.ornithe.PocketHomeLevelManager;
import io.github.ipoleksenko.pockethome.mc1144.ornithe.PocketHomeMod;
import net.minecraft.server.command.handler.CommandManager;
import net.minecraft.server.command.source.CommandSourceStack;
import net.minecraft.server.entity.living.player.ServerPlayerEntity;
import net.minecraft.text.LiteralText;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CommandManager.class)
public abstract class CommandManagerMixin {
    @Shadow @Final private CommandDispatcher<CommandSourceStack> dispatcher;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void pockethome$registerCommand(boolean dedicated, CallbackInfo ci) {
        this.dispatcher.register(CommandManager.literal("pockethome")
            .executes(ctx -> {
                PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
                if (ctx.getSource().getEntity() instanceof ServerPlayerEntity && mgr != null) {
                    mgr.requestToggle((ServerPlayerEntity) ctx.getSource().getEntity());
                    return 1;
                }
                return 0;
            })
            .then(CommandManager.literal("status").executes(ctx -> {
                PocketHomeConfig cfg = PocketHomeMod.CONFIG_STORE.getActiveConfig();
                PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
                ctx.getSource().sendSuccess(new LiteralText(String.format(
                    "[PocketHome] Locked=%s | MaxBuild=%d (SpawnY=%d) | Platform=%d | BorderR=%d ch | Delay=%ds | Worlds=%d",
                    PocketHomeMod.CONFIG_STORE.isLocked(), cfg.getMaxBuildHeight(), cfg.getSpawnY(),
                    cfg.getPlatformSize(), cfg.getBorderRadiusChunks(), cfg.getTeleportDelaySeconds(),
                    mgr == null ? 0 : mgr.getLoadedWorlds().size()
                )), false);
                return 1;
            }))
            .then(CommandManager.literal("config").then(CommandManager.literal("set").executes(ctx -> {
                ctx.getSource().sendFailure(new LiteralText("[PocketHome] " + PocketHomeMessages.CONFIG_LOCKED_EN));
                return 0;
            })))
        );
    }
}
