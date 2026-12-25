package io.github.ipoleksenko.pockethome.shared.unobf;

import com.mojang.brigadier.CommandDispatcher;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CommandBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntSupplier;

/**
 * Shared command, protection, and hook-bridge logic for ALL unobfuscated 26.x releases
 * and ALL loaders (Fabric, Quilt, Forge, NeoForge).
 * Thin loader entrypoints only wire event buses, networking, and native config screens.
 */
public final class PocketHomeUnobfShared {
    private PocketHomeUnobfShared() {
    }

    public static boolean isPocketHomeLevel(Level level) {
        return level != null && PocketHomeConstants.isPocketHomeDimensionId(level.dimension().identifier().toString());
    }

    public static void installHooks(
        PocketHomeConfigStore configStore,
        Function<String, Object> dynamicWorldResolver,
        Runnable saveAllAction,
        CancelWarmupFn cancelWarmupFn
    ) {
        PocketHomeHooks.install(new PocketHomeHooks.Delegate() {
            @Override
            public boolean isPocketHomeWorld(Object world) {
                return world instanceof Level lvl && PocketHomeUnobfShared.isPocketHomeLevel(lvl);
            }

            @Override
            public boolean shouldProtectBlockWrite(Object world, int x, int y, int z) {
                return world instanceof Level lvl
                    && PocketHomeUnobfShared.isPocketHomeLevel(lvl)
                    && PocketHomeProtectionPolicy.shouldProtectBedrockBlock(x, y, z, configStore.getActiveConfig());
            }

            @Override
            public boolean isAboveMaxBuild(Object world, int y) {
                return world instanceof Level lvl
                    && PocketHomeUnobfShared.isPocketHomeLevel(lvl)
                    && PocketHomeProtectionPolicy.isAboveMaxBuildHeight(y, configStore.getActiveConfig());
            }

            @Override public boolean isRestoringPlatform() { return PocketHomeGenerationGuard.isAuthorizedWrite(); }
            @Override public boolean isIntentionalSpawnAllowed() { return PocketHomeGenerationGuard.isIntentionalSpawnAllowed(); }

            @Override
            public boolean isOwnerOfWorld(Object world, UUID actorUuid) {
                return !(world instanceof Level lvl)
                    || PocketHomeAccessControl.isStrictOwnerOfDimension(actorUuid, lvl.dimension().identifier().toString());
            }

            @Override
            public boolean cancelWarmup(Object player, String reasonName) {
                if (player instanceof ServerPlayer sp) {
                    return cancelWarmupFn.cancel(sp, CancelReason.valueOf(reasonName));
                }
                return false;
            }

            @Override
            public Object resolveDynamicWorld(String dimensionId) {
                return dynamicWorldResolver.apply(dimensionId);
            }

            @Override
            public void saveAll() {
                saveAllAction.run();
            }

            @Override
            public PocketHomeConfig getActiveConfig() {
                return configStore.getActiveConfig();
            }
        });
    }

    @FunctionalInterface
    public interface CancelWarmupFn {
        boolean cancel(ServerPlayer player, CancelReason reason);
    }

    public static void registerCommands(
        CommandDispatcher<CommandSourceStack> dispatcher,
        PocketHomeConfigStore configStore,
        Consumer<ServerPlayer> toggleAction,
        IntSupplier loadedWorldCount,
        String label
    ) {
        dispatcher.register(Commands.literal("pockethome")
            .executes(ctx -> {
                if (ctx.getSource().getEntity() instanceof ServerPlayer sp) {
                    toggleAction.accept(sp);
                    return 1;
                }
                return 0;
            })
            .then(Commands.literal("status").executes(ctx -> {
                PocketHomeConfig cfg = configStore.getActiveConfig();
                String info = String.format(
                    "[PocketHome %s] Locked=%s | MaxBuild=%d (SpawnY=%d) | Platform=%d | BorderR=%d ch | Delay=%ds | Worlds=%d",
                    label, configStore.isLocked(), cfg.getMaxBuildHeight(), cfg.getSpawnY(),
                    cfg.getPlatformSize(), cfg.getBorderRadiusChunks(), cfg.getTeleportDelaySeconds(),
                    loadedWorldCount.getAsInt()
                );
                ctx.getSource().sendSuccess(() -> Component.literal(info), false);
                return 1;
            }))
            .then(Commands.literal("config")
                .then(Commands.literal("set").executes(ctx -> {
                    ctx.getSource().sendFailure(Component.literal("[PocketHome] " + PocketHomeMessages.CONFIG_LOCKED_EN));
                    return 0;
                })))
        );
    }

    /** Returns true if the block break must be cancelled. */
    public static boolean shouldCancelBreak(Level level, Player player, BlockPos pos, BlockState state, PocketHomeConfigStore configStore) {
        if (!isPocketHomeLevel(level)) return false;
        if (PocketHomeProtectionPolicy.shouldProtectBedrockBlock(pos.getX(), pos.getY(), pos.getZ(), configStore.getActiveConfig())) {
            return true;
        }
        if (state.getBlock() instanceof CommandBlock
            && !PocketHomeAccessControl.isStrictOwnerOfDimension(player.getUUID(), level.dimension().identifier().toString())) {
            if (player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.literal("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN));
            }
            return true;
        }
        return false;
    }

    /** Returns true if the right-click block action must be cancelled. */
    public static boolean shouldCancelRightClickBlock(
        Level level, Player player, BlockPos pos, Direction face, ItemStack stack,
        PocketHomeConfigStore configStore, CancelWarmupFn cancelWarmup
    ) {
        if (player instanceof ServerPlayer sp) {
            cancelWarmup.cancel(sp, CancelReason.BLOCK_INTERACTION);
            if (!isPocketHomeLevel(level)) return false;
            String dimId = level.dimension().identifier().toString();
            boolean isOwner = PocketHomeAccessControl.isStrictOwnerOfDimension(sp.getUUID(), dimId);
            boolean isCmd = level.getBlockState(pos).getBlock() instanceof CommandBlock
                || (stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof CommandBlock);
            if (isCmd && PocketHomeProtectionPolicy.shouldBlockCommandBlockInteraction(true, isOwner)) {
                sp.sendSystemMessage(Component.literal("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN));
                return true;
            }
            PocketHomeConfig cfg = configStore.getActiveConfig();
            int placeY = pos.relative(face == null ? Direction.UP : face).getY();
            if (stack.getItem() instanceof BlockItem && PocketHomeProtectionPolicy.isAboveMaxBuildHeight(placeY, cfg)) {
                sp.sendSystemMessage(Component.literal("[PocketHome] " + String.format(PocketHomeMessages.BUILD_HEIGHT_LIMIT_EN, cfg.getMaxBuildHeight())));
                return true;
            }
        }
        return false;
    }

    /** Returns true if left-click block must be cancelled. */
    public static boolean shouldCancelLeftClickBlock(
        Level level, Player player, BlockPos pos, PocketHomeConfigStore configStore, CancelWarmupFn cancelWarmup
    ) {
        if (player instanceof ServerPlayer sp) {
            cancelWarmup.cancel(sp, CancelReason.ATTACKED);
        }
        return isPocketHomeLevel(level)
            && PocketHomeProtectionPolicy.shouldProtectBedrockBlock(pos.getX(), pos.getY(), pos.getZ(), configStore.getActiveConfig());
    }
}
