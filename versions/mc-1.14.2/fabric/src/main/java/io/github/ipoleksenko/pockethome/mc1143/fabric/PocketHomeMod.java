package io.github.ipoleksenko.pockethome.mc1143.fabric;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeLocalization;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v1.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.CommandBlock;
import net.minecraft.item.BlockItem;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.surfacebuilder.SurfaceBuilder;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.nio.file.Path;

public final class PocketHomeMod implements ModInitializer {
    public static final Logger LOGGER = LogManager.getLogger(PocketHomeConstants.MOD_NAME);
    public static final int VERSION_TOP_EXCLUSIVE_Y = 256;
    public static final Identifier TOGGLE_REQUEST_ID = new Identifier(PocketHomeConstants.MOD_ID, "toggle_request");
    public static final Identifier REGISTER_DIM_ID = new Identifier(PocketHomeConstants.MOD_ID, "register_dim");

    public static Biome POCKET_BIOME;
    public static PocketHomeConfigStore CONFIG_STORE;
    private static volatile PocketHomeLevelManager activeLevelManager;

    public static PocketHomeLevelManager getActiveLevelManager() { return activeLevelManager; }

    @Override
    public void onInitialize() {
        Path configDir = FabricLoader.getInstance().getConfigDir();
        PocketHomeLocalization.loadOverrides(configDir.resolve(PocketHomeConstants.MOD_ID).resolve("lang"), "en_us");
        CONFIG_STORE = new PocketHomeConfigStore(configDir.resolve(PocketHomeConstants.CONFIG_FILE_NAME), VERSION_TOP_EXCLUSIVE_Y);
        try { CONFIG_STORE.loadFromDisk(); } catch (Exception e) { LOGGER.error("[PocketHome] Failed loading config", e); }

        POCKET_BIOME = Registry.register(Registry.BIOME, new Identifier(PocketHomeConstants.MOD_ID, "pockethome"),
            new Biome(new Biome.Settings()
                .configureSurfaceBuilder(SurfaceBuilder.NOPE, SurfaceBuilder.GRASS_CONFIG)
                .precipitation(Biome.Precipitation.NONE)
                .category(Biome.Category.NONE)
                .depth(0.0F).scale(0.0F).temperature(0.5F).downfall(0.0F)
                .waterColor(4159204).waterFogColor(329011)
            ) {});

        ServerPlayNetworking.registerGlobalReceiver(TOGGLE_REQUEST_ID, (server, player, handler, buf, sender) ->
            server.execute(() -> { if (activeLevelManager != null) activeLevelManager.requestToggle(player); })
        );
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            try { CONFIG_STORE.loadFromDisk(); } catch (Exception ignored) {}
            CONFIG_STORE.lockForActiveWorld();
            activeLevelManager = new PocketHomeLevelManager(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            if (activeLevelManager != null) { activeLevelManager.shutdown(); activeLevelManager = null; }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> CONFIG_STORE.unlockAfterWorldStopped());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (activeLevelManager != null) activeLevelManager.onServerTick();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (activeLevelManager != null) activeLevelManager.getPendingTeleports().remove(handler.player.getUuid());
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, dedicated) ->
            dispatcher.register(CommandManager.literal("pockethome")
                .executes(ctx -> {
                    if (ctx.getSource().getEntity() instanceof ServerPlayerEntity && activeLevelManager != null) {
                        activeLevelManager.requestToggle((ServerPlayerEntity) ctx.getSource().getEntity());
                        return 1;
                    }
                    return 0;
                })
                .then(CommandManager.literal("status").executes(ctx -> {
                    PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
                    ctx.getSource().sendFeedback(new TextComponent(String.format(
                        "[PocketHome] Locked=%s | MaxBuild=%d (SpawnY=%d) | Platform=%d | BorderR=%d ch | Delay=%ds | Worlds=%d",
                        CONFIG_STORE.isLocked(), cfg.getMaxBuildHeight(), cfg.getSpawnY(),
                        cfg.getPlatformSize(), cfg.getBorderRadiusChunks(), cfg.getTeleportDelaySeconds(),
                        activeLevelManager == null ? 0 : activeLevelManager.getLoadedWorlds().size()
                    )), false);
                    return 1;
                }))
                .then(CommandManager.literal("config").then(CommandManager.literal("set").executes(ctx -> {
                    ctx.getSource().sendError(new TextComponent("[PocketHome] " + PocketHomeMessages.CONFIG_LOCKED_EN));
                    return 0;
                })))
            )
        );

        AttackBlockCallback.EVENT.register((player, world, hand, pos, dir) -> {
            if (player instanceof ServerPlayerEntity && activeLevelManager != null) activeLevelManager.cancelPending((ServerPlayerEntity) player, CancelReason.ATTACKED);
            if (PocketHomeLevelManager.isPocketHomeLevel(world) && PocketHomeProtectionPolicy.shouldProtectBedrockBlock(pos.getX(), pos.getY(), pos.getZ(), CONFIG_STORE.getActiveConfig())) {
                return ActionResult.FAIL;
            }
            return ActionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayerEntity && activeLevelManager != null) activeLevelManager.cancelPending((ServerPlayerEntity) player, CancelReason.ATTACKED);
            return ActionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (player instanceof ServerPlayerEntity && activeLevelManager != null) {
                ServerPlayerEntity sp = (ServerPlayerEntity) player;
                activeLevelManager.cancelPending(sp, CancelReason.BLOCK_INTERACTION);
                if (PocketHomeLevelManager.isPocketHomeLevel(world)) {
                    boolean owner = PocketHomeAccessControl.isStrictOwnerOfDimension(sp.getUuid(), PocketHomeLevelManager.dimIdOf(world));
                    boolean isCmd = world.getBlockState(hit.getBlockPos()).getBlock() instanceof CommandBlock
                        || (player.getStackInHand(hand).getItem() instanceof BlockItem && ((BlockItem) player.getStackInHand(hand).getItem()).getBlock() instanceof CommandBlock);
                    if (isCmd && !owner) {
                        sp.sendMessage(new TextComponent("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN));
                        return ActionResult.FAIL;
                    }
                    PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
                    int placeY = hit.getBlockPos().offset(hit.getSide()).getY();
                    if (player.getStackInHand(hand).getItem() instanceof BlockItem && PocketHomeProtectionPolicy.isAboveMaxBuildHeight(placeY, cfg)) {
                        sp.sendMessage(new TextComponent("[PocketHome] " + String.format(PocketHomeMessages.BUILD_HEIGHT_LIMIT_EN, cfg.getMaxBuildHeight())));
                        return ActionResult.FAIL;
                    }
                }
            }
            return ActionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayerEntity && activeLevelManager != null) activeLevelManager.cancelPending((ServerPlayerEntity) player, CancelReason.ENTITY_INTERACTION);
            return ActionResult.PASS;
        });
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (player instanceof ServerPlayerEntity && activeLevelManager != null) activeLevelManager.cancelPending((ServerPlayerEntity) player, CancelReason.ITEM_USED);
            return ActionResult.PASS;
        });
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, be) -> {
            if (!PocketHomeLevelManager.isPocketHomeLevel(world)) return true;
            if (PocketHomeProtectionPolicy.shouldProtectBedrockBlock(pos.getX(), pos.getY(), pos.getZ(), CONFIG_STORE.getActiveConfig())) return false;
            return !(state.getBlock() instanceof CommandBlock && !PocketHomeAccessControl.isStrictOwnerOfDimension(player.getUuid(), PocketHomeLevelManager.dimIdOf(world)));
        });
        LOGGER.info("[PocketHome] Initialized by {} (MC 1.14-1.14.3 Fabric Yarn)", PocketHomeConstants.AUTHOR);
    }
}
