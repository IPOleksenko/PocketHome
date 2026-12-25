package io.github.ipoleksenko.pockethome.shared.modern;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntSupplier;

/**
 * Shared hook installation and command registration for ALL modern obfuscated targets
 * (1.20.1 and 1.21.1 across Fabric, Quilt, Forge, and NeoForge).
 */
public final class ModernMojangShared {
    private ModernMojangShared() {
    }

    @FunctionalInterface
    public interface CancelWarmupFn {
        boolean cancel(ServerPlayer player, CancelReason reason);
    }

    @FunctionalInterface
    public interface VisitFn {
        void visit(ServerPlayer player, UUID targetOwnerUuid);
    }

    public static boolean isPocketHomeLevel(Level level) {
        return level != null && PocketHomeConstants.isPocketHomeDimensionId(level.dimension().location().toString());
    }

    public static void installHooks(
        PocketHomeConfigStore configStore,
        Function<String, Object> dynamicWorldResolver,
        Runnable saveAllAction,
        CancelWarmupFn cancelWarmupFn
    ) {
        PocketHomeHooks.install(new PocketHomeHooks.Delegate() {
            @Override public boolean isPocketHomeWorld(Object world) { return world instanceof Level && isPocketHomeLevel((Level) world); }
            @Override public boolean shouldProtectBlockWrite(Object world, int x, int y, int z) {
                return world instanceof Level && isPocketHomeLevel((Level) world)
                    && io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy.shouldProtectBedrockBlock(x, y, z, configStore.getActiveConfig());
            }
            @Override public boolean isAboveMaxBuild(Object world, int y) {
                return world instanceof Level && isPocketHomeLevel((Level) world)
                    && io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy.isAboveMaxBuildHeight(y, configStore.getActiveConfig());
            }
            @Override public boolean isRestoringPlatform() { return PocketHomeGenerationGuard.isAuthorizedWrite(); }
            @Override public boolean isIntentionalSpawnAllowed() { return PocketHomeGenerationGuard.isIntentionalSpawnAllowed(); }
            @Override public boolean isOwnerOfWorld(Object world, UUID actorUuid) {
                return !(world instanceof Level)
                    || PocketHomeAccessControl.isStrictOwnerOfDimension(actorUuid, ((Level) world).dimension().location().toString());
            }
            @Override public boolean cancelWarmup(Object player, String reasonName) {
                return player instanceof ServerPlayer && cancelWarmupFn.cancel((ServerPlayer) player, CancelReason.valueOf(reasonName));
            }
            @Override public Object resolveDynamicWorld(String dimensionId) { return dynamicWorldResolver.apply(dimensionId); }
            @Override public void saveAll() { saveAllAction.run(); }
            @Override public PocketHomeConfig getActiveConfig() { return configStore.getActiveConfig(); }
        });
    }

    public static void registerCommands(
        CommandDispatcher<CommandSourceStack> dispatcher,
        PocketHomeConfigStore configStore,
        Consumer<ServerPlayer> toggleAction,
        Consumer<ServerPlayer> returnAction,
        VisitFn visitAction,
        IntSupplier loadedWorldCount
    ) {
        dispatcher.register(Commands.literal("pockethome")
            .executes(ctx -> {
                toggleAction.accept(ctx.getSource().getPlayerOrException());
                return 1;
            })
            .then(Commands.literal("enter").executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException();
                if (isPocketHomeLevel(p.level)) returnAction.accept(p);
                else toggleAction.accept(p);
                return 1;
            }))
            .then(Commands.literal("return").executes(ctx -> {
                returnAction.accept(ctx.getSource().getPlayerOrException());
                return 1;
            }))
            .then(Commands.literal("visit")
                .then(Commands.argument("ownerUuid", StringArgumentType.string())
                    .executes(ctx -> {
                        try {
                            UUID target = UUID.fromString(StringArgumentType.getString(ctx, "ownerUuid"));
                            visitAction.visit(ctx.getSource().getPlayerOrException(), target);
                            return 1;
                        } catch (IllegalArgumentException e) {
                            ctx.getSource().sendFailure(new net.minecraft.network.chat.TextComponent("[PocketHome] Invalid UUID format."));
                            return 0;
                        }
                    })))
            .then(Commands.literal("status").executes(ctx -> {
                PocketHomeConfig cfg = configStore.getActiveConfig();
                String info = String.format(
                    "[PocketHome] Locked=%s | MaxBuild=%d (SpawnY=%d) | Platform=%d | BorderR=%d ch | Delay=%ds | Worlds=%d"
                        + " | Blocked[feat=%d, chunkLoad=%d, plat=%d, mob=%d, exp=%d, fire=%d, dmg=%d]",
                    configStore.isLocked(), cfg.getMaxBuildHeight(), cfg.getSpawnY(), cfg.getPlatformSize(),
                    cfg.getBorderRadiusChunks(), cfg.getTeleportDelaySeconds(), loadedWorldCount.getAsInt(),
                    PocketHomeGenerationGuard.getBlockedFeatureAttempts(),
                    PocketHomeGenerationGuard.getBlockedChunkLoadWrites(),
                    PocketHomeGenerationGuard.getBlockedPlatformWrites(),
                    PocketHomeGenerationGuard.getBlockedMobSpawns(),
                    PocketHomeGenerationGuard.getBlockedExplosionBlocks(),
                    PocketHomeGenerationGuard.getBlockedFireSpreads(),
                    PocketHomeGenerationGuard.getBlockedDamageEvents()
                );
                ctx.getSource().sendSuccess(new net.minecraft.network.chat.TextComponent(info), false);
                return 1;
            }))
            .then(Commands.literal("config")
                .then(Commands.literal("set")
                    .then(Commands.argument("key", StringArgumentType.word())
                        .then(Commands.argument("value", IntegerArgumentType.integer())
                            .executes(ctx -> {
                                ctx.getSource().sendFailure(new net.minecraft.network.chat.TextComponent("[PocketHome] " + PocketHomeMessages.CONFIG_LOCKED_EN));
                                return 0;
                            })))))
        );
    }
}
