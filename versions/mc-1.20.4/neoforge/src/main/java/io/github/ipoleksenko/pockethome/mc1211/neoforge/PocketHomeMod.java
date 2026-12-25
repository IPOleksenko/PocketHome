package io.github.ipoleksenko.pockethome.mc1211.neoforge;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigValidator;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeLocalization;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.TickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

@Mod(PocketHomeConstants.MOD_ID)
public final class PocketHomeMod {
    public static final Logger LOGGER = LoggerFactory.getLogger(PocketHomeConstants.MOD_NAME);
    public static final int VERSION_TOP_EXCLUSIVE_Y = 320;

    public static PocketHomeConfigStore CONFIG_STORE;
    private static volatile PocketHomeLevelManager activeLevelManager;

    private static final DeferredRegister<com.mojang.serialization.Codec<? extends net.minecraft.world.level.chunk.ChunkGenerator>> CHUNK_GENS =
        DeferredRegister.create(Registries.CHUNK_GENERATOR, PocketHomeConstants.MOD_ID);

    static {
        CHUNK_GENS.register("void", () -> PocketHomeChunkGenerator.CODEC);
    }

    public static PocketHomeLevelManager getActiveLevelManager() {
        return activeLevelManager;
    }

    public PocketHomeMod(IEventBus modBus, ModContainer container) {
        Path configDir = FMLPaths.CONFIGDIR.get();
        PocketHomeLocalization.loadOverrides(configDir.resolve(PocketHomeConstants.MOD_ID).resolve("lang"), "en_us");
        CONFIG_STORE = new PocketHomeConfigStore(configDir.resolve(PocketHomeConstants.CONFIG_FILE_NAME), VERSION_TOP_EXCLUSIVE_Y);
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
        net.neoforged.fml.ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, PocketHomeNeoForgeConfig.SPEC, "pockethome-common.toml");
        modBus.addListener((ModConfigEvent.Loading e) -> {
            if (e.getConfig().getSpec() == PocketHomeNeoForgeConfig.SPEC && !CONFIG_STORE.isLocked()) {
                try {
                    CONFIG_STORE.saveCandidate(PocketHomeNeoForgeConfig.toValidatedPocketHomeConfig(VERSION_TOP_EXCLUSIVE_Y));
                } catch (Exception ex) {
                    LOGGER.warn("[PocketHome] Could not sync NeoForge ModConfigSpec on load: {}", ex.getMessage());
                }
            }
        });
        modBus.addListener((ModConfigEvent.Reloading e) -> {
            if (e.getConfig().getSpec() == PocketHomeNeoForgeConfig.SPEC && CONFIG_STORE.isLocked()) {
                LOGGER.warn("[PocketHome] {}", PocketHomeMessages.CONFIG_LOCKED_EN);
            }
        });

        CHUNK_GENS.register(modBus);
        modBus.addListener(PocketHomeNetworking::registerPayloads);

        if (FMLEnvironment.dist == Dist.CLIENT) {
            io.github.ipoleksenko.pockethome.mc1211.neoforge.client.PocketHomeClient.register(modBus, container);
        }

        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> PocketHomeCommands.register(e.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((ServerStartingEvent e) -> {
            try {
                if (PocketHomeNeoForgeConfig.SPEC.isLoaded()) {
                    CONFIG_STORE.saveCandidate(PocketHomeNeoForgeConfig.toValidatedPocketHomeConfig(VERSION_TOP_EXCLUSIVE_Y));
                }
            } catch (Exception ex) {
                LOGGER.warn("[PocketHome] Reload warn: {}", ex.getMessage());
            }
            CONFIG_STORE.lockForActiveWorld();
            activeLevelManager = new PocketHomeLevelManager(e.getServer());
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> {
            PocketHomeLevelManager mgr = activeLevelManager;
            if (mgr != null) { mgr.shutdown(); activeLevelManager = null; }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> CONFIG_STORE.unlockAfterWorldStopped());
        NeoForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent e) -> { if (e.phase != TickEvent.Phase.END) return;
            PocketHomeLevelManager mgr = activeLevelManager;
            if (mgr != null) mgr.onServerTick();
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) {
                activeLevelManager.onPlayerJoin(sp);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (activeLevelManager != null) activeLevelManager.getPendingTeleports().remove(e.getEntity().getUUID());
        });

        // Wrap third-party ChunkEvent.Load handlers inside PocketHome generation guard!
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof Level lvl && PocketHomeLevelManager.isPocketHomeLevel(lvl)) {
                PocketHomeGenerationGuard.enterChunkLoadEventDispatch();
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof Level lvl && PocketHomeLevelManager.isPocketHomeLevel(lvl)) {
                PocketHomeGenerationGuard.exitChunkLoadEventDispatch();
            }
        });

        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.LeftClickBlock e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) {
                activeLevelManager.cancelPending(sp, CancelReason.ATTACKED);
            }
            if (PocketHomeLevelManager.isPocketHomeLevel(e.getLevel())
                && PocketHomeProtectionPolicy.shouldProtectBedrockBlock(e.getPos().getX(), e.getPos().getY(), e.getPos().getZ(), CONFIG_STORE.getActiveConfig())) {
                PocketHomeGenerationGuard.recordBlockedPlatformWrite();
                e.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((AttackEntityEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) {
                activeLevelManager.cancelPending(sp, CancelReason.ATTACKED);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) {
                activeLevelManager.cancelPending(sp, CancelReason.BLOCK_INTERACTION);
                if (PocketHomeLevelManager.isPocketHomeLevel(e.getLevel())) {
                    String dimId = e.getLevel().dimension().location().toString();
                    boolean isStrictOwner = io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl
                        .isStrictOwnerOfDimension(sp.getUUID(), dimId);
                    var targetBlock = e.getLevel().getBlockState(e.getPos()).getBlock();
                    boolean isCmdTarget = targetBlock instanceof net.minecraft.world.level.block.CommandBlock;
                    boolean holdingCmd = e.getItemStack().getItem() instanceof net.minecraft.world.item.BlockItem bi
                        && bi.getBlock() instanceof net.minecraft.world.level.block.CommandBlock;
                    if ((isCmdTarget || holdingCmd)
                        && PocketHomeProtectionPolicy.shouldBlockCommandBlockInteraction(true, isStrictOwner)) {
                        sp.sendSystemMessage(Component.literal("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN));
                        e.setCanceled(true);
                        return;
                    }
                    PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
                    int placeY = e.getPos().relative(e.getFace() == null ? net.minecraft.core.Direction.UP : e.getFace()).getY();
                    if (e.getItemStack().getItem() instanceof net.minecraft.world.item.BlockItem
                        && PocketHomeProtectionPolicy.isAboveMaxBuildHeight(placeY, cfg)) {
                        sp.sendSystemMessage(Component.literal("[PocketHome] " + String.format(PocketHomeMessages.BUILD_HEIGHT_LIMIT_EN, cfg.getMaxBuildHeight())));
                        e.setCanceled(true);
                    }
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) {
                activeLevelManager.cancelPending(sp, CancelReason.ENTITY_INTERACTION);
                if (PocketHomeLevelManager.isPocketHomeLevel(e.getLevel())
                    && e.getTarget() instanceof net.minecraft.world.entity.vehicle.MinecartCommandBlock) {
                    String dimId = e.getLevel().dimension().location().toString();
                    boolean isStrictOwner = io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl
                        .isStrictOwnerOfDimension(sp.getUUID(), dimId);
                    if (PocketHomeProtectionPolicy.shouldBlockCommandBlockInteraction(true, isStrictOwner)) {
                        sp.sendSystemMessage(Component.literal("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN));
                        e.setCanceled(true);
                    }
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) {
                activeLevelManager.cancelPending(sp, CancelReason.ITEM_USED);
            }
        });
        NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent e) -> {
            if (e.getLevel() instanceof Level lvl && PocketHomeLevelManager.isPocketHomeLevel(lvl)) {
                if (PocketHomeProtectionPolicy.shouldProtectBedrockBlock(e.getPos().getX(), e.getPos().getY(), e.getPos().getZ(), CONFIG_STORE.getActiveConfig())) {
                    PocketHomeGenerationGuard.recordBlockedPlatformWrite();
                    e.setCanceled(true);
                    return;
                }
                if (e.getState().getBlock() instanceof net.minecraft.world.level.block.CommandBlock) {
                    String dimId = lvl.dimension().location().toString();
                    boolean isStrictOwner = io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl
                        .isStrictOwnerOfDimension(e.getPlayer().getUUID(), dimId);
                    if (PocketHomeProtectionPolicy.shouldBlockCommandBlockInteraction(true, isStrictOwner)) {
                        if (e.getPlayer() instanceof ServerPlayer sp) {
                            sp.sendSystemMessage(Component.literal("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN));
                        }
                        e.setCanceled(true);
                    }
                }
            }
        });
        // Sleeping in PocketHome must not interact with, update, or reset the player's respawn point.
        NeoForge.EVENT_BUS.addListener((PlayerSetSpawnEvent e) -> {
            if (PocketHomeLevelManager.isPocketHomeLevel(e.getEntity().level())) {
                e.setCanceled(true);
            }
        });

        LOGGER.info("[PocketHome] Initialized PocketHome by {} (MC 1.21.1 NeoForge)",
            PocketHomeConstants.AUTHOR);
    }
}
