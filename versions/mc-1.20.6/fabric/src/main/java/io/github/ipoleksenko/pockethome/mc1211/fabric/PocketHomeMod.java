package io.github.ipoleksenko.pockethome.mc1211.fabric;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigValidator;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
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
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/**
 * Main entrypoint for PocketHome (Minecraft 1.21.1, Fabric Loader).
 */
public final class PocketHomeMod implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger(PocketHomeConstants.MOD_NAME);
    public static final int VERSION_TOP_EXCLUSIVE_Y = 320;

    public static PocketHomeConfigStore CONFIG_STORE;
    private static volatile PocketHomeLevelManager activeLevelManager;

    public static PocketHomeLevelManager getActiveLevelManager() {
        return activeLevelManager;
    }

    @Override
    public void onInitialize() {
        Path configDir = FabricLoader.getInstance().getConfigDir();
        Path configPath = configDir.resolve(PocketHomeConstants.CONFIG_FILE_NAME);
        io.github.ipoleksenko.pockethome.core.text.PocketHomeLocalization.loadOverrides(
            configDir.resolve(PocketHomeConstants.MOD_ID).resolve("lang"),
            "en_us"
        );
        CONFIG_STORE = new PocketHomeConfigStore(configPath, VERSION_TOP_EXCLUSIVE_Y);
        io.github.ipoleksenko.pockethome.shared.modern.ModernMojangShared.installHooks(
            CONFIG_STORE,
            dimId -> {
                if (activeLevelManager == null) return null;
                String compact = PocketHomeConstants.extractCompactUuidFromDimensionId(dimId);
                if (compact == null) return null;
                PocketHomeLevelManager.LoadedPocketWorld lw = activeLevelManager.getOrCreateWorld(PocketHomeLevelManager.parseCompactUuid(compact));
                return lw == null ? null : lw.serverLevel;
            },
            () -> { if (activeLevelManager != null) activeLevelManager.saveAll(); },
            (sp, r) -> {
                if (activeLevelManager == null) return false;
                activeLevelManager.cancelPending(sp, r);
                return true;
            }
        );
        try {
            PocketHomeConfigValidator.ValidationResult res = CONFIG_STORE.loadFromDisk();
            for (String w : res.getWarnings()) {
                LOGGER.warn("[PocketHome] Config warning: {}", w);
            }
        } catch (Exception e) {
            LOGGER.error("[PocketHome] Failed loading config at {}; using safe defaults.", configPath, e);
        }

        // Register custom empty void ChunkGenerator codec.
        Registry.register(
            BuiltInRegistries.CHUNK_GENERATOR,
            new ResourceLocation(PocketHomeConstants.MOD_ID, "void"),
            PocketHomeChunkGenerator.CODEC
        );

        PocketHomeNetworking.registerPayloads();

        ServerPlayNetworking.registerGlobalReceiver(PocketHomeNetworking.ToggleRequestPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            if (player.getServer() == null) return;
            player.getServer().execute(() -> {
                PocketHomeLevelManager mgr = activeLevelManager;
                if (mgr != null) {
                    mgr.requestToggle(player);
                }
            });
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            PocketHomeCommands.register(dispatcher)
        );

        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            try {
                CONFIG_STORE.loadFromDisk();
            } catch (Exception e) {
                LOGGER.warn("[PocketHome] Could not reload config before start: {}", e.getMessage());
            }
            CONFIG_STORE.lockForActiveWorld();
            activeLevelManager = new PocketHomeLevelManager(server);
            LOGGER.info("[PocketHome] Config LOCKED for running world/server. Root={}", activeLevelManager.getPocketHomeRoot());
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            PocketHomeLevelManager mgr = activeLevelManager;
            if (mgr != null) {
                mgr.shutdown();
                activeLevelManager = null;
            }
        });

        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            CONFIG_STORE.unlockAfterWorldStopped();
            LOGGER.info("[PocketHome] Server/world fully stopped. Config unlocked for next session.");
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            PocketHomeLevelManager mgr = activeLevelManager;
            if (mgr != null) {
                mgr.onServerTick();
            }
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            PocketHomeLevelManager mgr = activeLevelManager;
            if (mgr != null) {
                mgr.onPlayerJoin(handler.getPlayer());
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            PocketHomeLevelManager mgr = activeLevelManager;
            if (mgr != null) {
                mgr.getPendingTeleports().remove(handler.getPlayer().getUUID());
            }
        });

        // Wrap ALL default-phase ServerChunkEvents.CHUNK_LOAD listeners (including uncooperative third-party mods)
        // in the generation guard so chunk-load block injection is blocked inside PocketHome without touching player builds.
        ResourceLocation guardStart = new ResourceLocation(PocketHomeConstants.MOD_ID, "chunk_guard_start");
        ResourceLocation guardEnd = new ResourceLocation(PocketHomeConstants.MOD_ID, "chunk_guard_end");
        ServerChunkEvents.CHUNK_LOAD.addPhaseOrdering(guardStart, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        ServerChunkEvents.CHUNK_LOAD.addPhaseOrdering(net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE, guardEnd);
        ServerChunkEvents.CHUNK_LOAD.register(guardStart, (world, chunk) -> {
            if (PocketHomeLevelManager.isPocketHomeLevel(world)) {
                PocketHomeGenerationGuard.enterChunkLoadEventDispatch();
            }
        });
        ServerChunkEvents.CHUNK_LOAD.register(guardEnd, (world, chunk) -> {
            if (PocketHomeLevelManager.isPocketHomeLevel(world)) {
                PocketHomeGenerationGuard.exitChunkLoadEventDispatch();
            }
        });

        // Warmup cancellation triggers (server-side).
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if (player instanceof ServerPlayer sp) {
                PocketHomeLevelManager mgr = activeLevelManager;
                if (mgr != null) {
                    mgr.cancelPending(sp, CancelReason.ATTACKED);
                }
            }
            if (PocketHomeLevelManager.isPocketHomeLevel(world)
                && PocketHomeProtectionPolicy.shouldProtectBedrockBlock(pos.getX(), pos.getY(), pos.getZ(), CONFIG_STORE.getActiveConfig())) {
                PocketHomeGenerationGuard.recordBlockedPlatformWrite();
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (player instanceof ServerPlayer sp) {
                PocketHomeLevelManager mgr = activeLevelManager;
                if (mgr != null) {
                    mgr.cancelPending(sp, CancelReason.ATTACKED);
                }
            }
            return InteractionResult.PASS;
        });

        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (player instanceof ServerPlayer sp) {
                PocketHomeLevelManager mgr = activeLevelManager;
                if (mgr != null) {
                    mgr.cancelPending(sp, CancelReason.BLOCK_INTERACTION);
                }
                if (PocketHomeLevelManager.isPocketHomeLevel(world)) {
                    String dimId = world.dimension().location().toString();
                    boolean isStrictOwner = io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl
                        .isStrictOwnerOfDimension(sp.getUUID(), dimId);
                    var targetBlock = world.getBlockState(hitResult.getBlockPos()).getBlock();
                    boolean isCommandBlockTarget = targetBlock instanceof net.minecraft.world.level.block.CommandBlock;
                    boolean holdingCommandBlock = player.getItemInHand(hand).getItem() instanceof net.minecraft.world.item.BlockItem bi
                        && bi.getBlock() instanceof net.minecraft.world.level.block.CommandBlock;
                    if ((isCommandBlockTarget || holdingCommandBlock)
                        && PocketHomeProtectionPolicy.shouldBlockCommandBlockInteraction(true, isStrictOwner)) {
                        sp.sendSystemMessage(Component.literal("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN));
                        return InteractionResult.FAIL;
                    }
                    PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
                    int placeY = hitResult.getBlockPos().relative(hitResult.getDirection()).getY();
                    if (player.getItemInHand(hand).getItem() instanceof net.minecraft.world.item.BlockItem
                        && PocketHomeProtectionPolicy.isAboveMaxBuildHeight(placeY, cfg)) {
                        sp.sendSystemMessage(Component.literal(
                            "[PocketHome] " + String.format(PocketHomeMessages.BUILD_HEIGHT_LIMIT_EN, cfg.getMaxBuildHeight())
                        ));
                        return InteractionResult.FAIL;
                    }
                }
            }
            return InteractionResult.PASS;
        });

        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (player instanceof ServerPlayer sp) {
                PocketHomeLevelManager mgr = activeLevelManager;
                if (mgr != null) {
                    mgr.cancelPending(sp, CancelReason.ENTITY_INTERACTION);
                }
                if (PocketHomeLevelManager.isPocketHomeLevel(world)
                    && entity instanceof net.minecraft.world.entity.vehicle.MinecartCommandBlock) {
                    String dimId = world.dimension().location().toString();
                    boolean isStrictOwner = io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl
                        .isStrictOwnerOfDimension(sp.getUUID(), dimId);
                    if (PocketHomeProtectionPolicy.shouldBlockCommandBlockInteraction(true, isStrictOwner)) {
                        sp.sendSystemMessage(Component.literal("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN));
                        return InteractionResult.FAIL;
                    }
                }
            }
            return InteractionResult.PASS;
        });

        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (player instanceof ServerPlayer sp) {
                PocketHomeLevelManager mgr = activeLevelManager;
                if (mgr != null) {
                    mgr.cancelPending(sp, CancelReason.ITEM_USED);
                }
            }
            return InteractionResultHolder.pass(player.getItemInHand(hand));
        });

        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (PocketHomeLevelManager.isPocketHomeLevel(world)) {
                if (PocketHomeProtectionPolicy.shouldProtectBedrockBlock(pos.getX(), pos.getY(), pos.getZ(), CONFIG_STORE.getActiveConfig())) {
                    PocketHomeGenerationGuard.recordBlockedPlatformWrite();
                    return false;
                }
                if (state.getBlock() instanceof net.minecraft.world.level.block.CommandBlock) {
                    String dimId = world.dimension().location().toString();
                    boolean isStrictOwner = io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl
                        .isStrictOwnerOfDimension(player.getUUID(), dimId);
                    if (PocketHomeProtectionPolicy.shouldBlockCommandBlockInteraction(true, isStrictOwner)) {
                        if (player instanceof ServerPlayer sp) {
                            sp.sendSystemMessage(Component.literal("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN));
                        }
                        return false;
                    }
                }
            }
            return true;
        });

        // Sleeping in PocketHome must not interact with, update, or reset the player's respawn point.
        EntitySleepEvents.ALLOW_SETTING_SPAWN.register((player, sleepingPos) ->
            !PocketHomeLevelManager.isPocketHomeLevel(player.level())
        );

        LOGGER.info("[PocketHome] Initialized PocketHome by {} (MC 1.21.1 Fabric)",
            PocketHomeConstants.AUTHOR);
    }
}
