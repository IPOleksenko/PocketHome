package io.github.ipoleksenko.pockethome.mc1165.fabric;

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
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.CommandBlock;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.nio.file.Path;

public final class PocketHomeMod implements ModInitializer {
    public static final Logger LOGGER = LogManager.getLogger(PocketHomeConstants.MOD_NAME);
    public static final int VERSION_TOP_EXCLUSIVE_Y = 256;
    public static final ResourceLocation TOGGLE_REQUEST_ID = new ResourceLocation(PocketHomeConstants.MOD_ID, "toggle_request");
    public static final ResourceLocation REGISTER_DIM_ID = new ResourceLocation(PocketHomeConstants.MOD_ID, "register_dim");

    public static PocketHomeConfigStore CONFIG_STORE;
    private static volatile PocketHomeLevelManager activeLevelManager;

    public static PocketHomeLevelManager getActiveLevelManager() {
        return activeLevelManager;
    }

    @Override
    public void onInitialize() {
        Path configDir = FabricLoader.getInstance().getConfigDir();
        PocketHomeLocalization.loadOverrides(configDir.resolve(PocketHomeConstants.MOD_ID).resolve("lang"), "en_us");
        CONFIG_STORE = new PocketHomeConfigStore(configDir.resolve(PocketHomeConstants.CONFIG_FILE_NAME), VERSION_TOP_EXCLUSIVE_Y);
        try {
            CONFIG_STORE.loadFromDisk();
        } catch (Exception e) {
            LOGGER.error("[PocketHome] Failed loading config; using defaults.", e);
        }

                Registry.register(Registry.BIOME, new ResourceLocation(PocketHomeConstants.MOD_ID, "pockethome"),
            new net.minecraft.world.level.biome.Biome(new net.minecraft.world.level.biome.Biome.BiomeBuilder()
                .surfaceBuilder(net.minecraft.world.level.levelgen.surfacebuilders.SurfaceBuilder.NOPE, net.minecraft.world.level.levelgen.surfacebuilders.SurfaceBuilder.CONFIG_EMPTY)
                .precipitation(net.minecraft.world.level.biome.Biome.Precipitation.NONE)
                .biomeCategory(net.minecraft.world.level.biome.Biome.BiomeCategory.NONE)
                .depth(0.0F).scale(0.0F).temperature(0.5F).downfall(0.0F)
                .specialEffects(new net.minecraft.world.level.biome.BiomeSpecialEffects.Builder().waterColor(4159204).waterFogColor(329011).fogColor(12638463).build())
            ) {});
        Registry.register(Registry.CHUNK_GENERATOR, new ResourceLocation(PocketHomeConstants.MOD_ID, "void"), PocketHomeChunkGenerator.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(TOGGLE_REQUEST_ID, (server, player, handler, buf, responseSender) ->
            server.execute(() -> {
                PocketHomeLevelManager mgr = activeLevelManager;
                if (mgr != null) mgr.requestToggle(player);
            })
        );

        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            try { CONFIG_STORE.loadFromDisk(); } catch (Exception ignored) {}
            CONFIG_STORE.lockForActiveWorld();
            activeLevelManager = new PocketHomeLevelManager(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            PocketHomeLevelManager mgr = activeLevelManager;
            if (mgr != null) { mgr.shutdown(); activeLevelManager = null; }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> CONFIG_STORE.unlockAfterWorldStopped());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            PocketHomeLevelManager mgr = activeLevelManager;
            if (mgr != null) mgr.onServerTick();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            PocketHomeLevelManager mgr = activeLevelManager;
            if (mgr != null) mgr.getPendingTeleports().remove(handler.player.getUUID());
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, dedicated) ->
            dispatcher.register(Commands.literal("pockethome")
                .executes(ctx -> {
                    if (ctx.getSource().getEntity() instanceof ServerPlayer && activeLevelManager != null) {
                        activeLevelManager.requestToggle((ServerPlayer) ctx.getSource().getEntity());
                        return 1;
                    }
                    return 0;
                })
                .then(Commands.literal("status").executes(ctx -> {
                    PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
                    ctx.getSource().sendSuccess(new TextComponent(String.format(
                        "[PocketHome 1.16.5] Locked=%s | MaxBuild=%d (SpawnY=%d) | Platform=%d | BorderR=%d ch | Delay=%ds | Worlds=%d",
                        CONFIG_STORE.isLocked(), cfg.getMaxBuildHeight(), cfg.getSpawnY(),
                        cfg.getPlatformSize(), cfg.getBorderRadiusChunks(), cfg.getTeleportDelaySeconds(),
                        activeLevelManager == null ? 0 : activeLevelManager.getLoadedWorlds().size()
                    )), false);
                    return 1;
                }))
                .then(Commands.literal("config")
                    .then(Commands.literal("set").executes(ctx -> {
                        ctx.getSource().sendFailure(new TextComponent("[PocketHome] " + PocketHomeMessages.CONFIG_LOCKED_EN));
                        return 0;
                    })))
            )
        );

        AttackBlockCallback.EVENT.register((player, world, hand, pos, dir) -> {
            if (player instanceof ServerPlayer && activeLevelManager != null) activeLevelManager.cancelPending((ServerPlayer) player, CancelReason.ATTACKED);
            if (PocketHomeLevelManager.isPocketHomeLevel(world) && PocketHomeProtectionPolicy.shouldProtectBedrockBlock(pos.getX(), pos.getY(), pos.getZ(), CONFIG_STORE.getActiveConfig())) {
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayer && activeLevelManager != null) activeLevelManager.cancelPending((ServerPlayer) player, CancelReason.ATTACKED);
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (player instanceof ServerPlayer && activeLevelManager != null) {
                ServerPlayer sp = (ServerPlayer) player;
                activeLevelManager.cancelPending(sp, CancelReason.BLOCK_INTERACTION);
                if (PocketHomeLevelManager.isPocketHomeLevel(world)) {
                    boolean owner = PocketHomeAccessControl.isStrictOwnerOfDimension(sp.getUUID(), world.dimension().location().toString());
                    boolean isCmd = world.getBlockState(hit.getBlockPos()).getBlock() instanceof CommandBlock
                        || (player.getItemInHand(hand).getItem() instanceof BlockItem && ((BlockItem) player.getItemInHand(hand).getItem()).getBlock() instanceof CommandBlock);
                    if (isCmd && !owner) {
                        sp.sendMessage(new TextComponent("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN), sp.getUUID());
                        return InteractionResult.FAIL;
                    }
                    PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
                    int placeY = hit.getBlockPos().relative(hit.getDirection()).getY();
                    if (player.getItemInHand(hand).getItem() instanceof BlockItem && PocketHomeProtectionPolicy.isAboveMaxBuildHeight(placeY, cfg)) {
                        sp.sendMessage(new TextComponent("[PocketHome] " + String.format(PocketHomeMessages.BUILD_HEIGHT_LIMIT_EN, cfg.getMaxBuildHeight())), sp.getUUID());
                        return InteractionResult.FAIL;
                    }
                }
            }
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayer && activeLevelManager != null) activeLevelManager.cancelPending((ServerPlayer) player, CancelReason.ENTITY_INTERACTION);
            return InteractionResult.PASS;
        });
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (player instanceof ServerPlayer && activeLevelManager != null) activeLevelManager.cancelPending((ServerPlayer) player, CancelReason.ITEM_USED);
            return InteractionResultHolder.pass(player.getItemInHand(hand));
        });
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, be) -> {
            if (!PocketHomeLevelManager.isPocketHomeLevel(world)) return true;
            if (PocketHomeProtectionPolicy.shouldProtectBedrockBlock(pos.getX(), pos.getY(), pos.getZ(), CONFIG_STORE.getActiveConfig())) return false;
            if (state.getBlock() instanceof CommandBlock && !PocketHomeAccessControl.isStrictOwnerOfDimension(player.getUUID(), world.dimension().location().toString())) {
                return false;
            }
            return true;
        });

        LOGGER.info("[PocketHome] Initialized by {} (MC 1.16.5 Fabric, Java 8, maxBuildCap=249)", PocketHomeConstants.AUTHOR);
    }
}
