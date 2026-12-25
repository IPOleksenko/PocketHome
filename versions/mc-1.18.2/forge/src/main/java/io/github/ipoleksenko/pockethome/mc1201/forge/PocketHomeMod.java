package io.github.ipoleksenko.pockethome.mc1201.forge;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;

import com.mojang.serialization.Codec;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeLocalization;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CommandBlock;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

@Mod(PocketHomeConstants.MOD_ID)
public final class PocketHomeMod {
    public static final Logger LOGGER = LoggerFactory.getLogger(PocketHomeConstants.MOD_NAME);
    public static final int VERSION_TOP_EXCLUSIVE_Y = 320;
    public static PocketHomeConfigStore CONFIG_STORE;
    private static volatile PocketHomeLevelManager activeLevelManager;

    private static final DeferredRegister<Codec<? extends ChunkGenerator>> CHUNK_GENS =
        DeferredRegister.create(Registry.CHUNK_GENERATOR_REGISTRY, PocketHomeConstants.MOD_ID);

    static {
        CHUNK_GENS.register("void", () -> PocketHomeChunkGenerator.CODEC);
    }

    public static PocketHomeLevelManager getActiveLevelManager() { return activeLevelManager; }

    public PocketHomeMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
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
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, PocketHomeForgeConfig.SPEC, "pockethome-common.toml");
        modBus.addListener((ModConfigEvent.Loading e) -> {
            if (e.getConfig().getSpec() == PocketHomeForgeConfig.SPEC && !CONFIG_STORE.isLocked()) {
                try { CONFIG_STORE.saveCandidate(PocketHomeForgeConfig.toValidatedPocketHomeConfig(VERSION_TOP_EXCLUSIVE_Y)); } catch (Exception ignored) {}
            }
        });
        modBus.addListener((ModConfigEvent.Reloading e) -> {
            if (e.getConfig().getSpec() == PocketHomeForgeConfig.SPEC && CONFIG_STORE.isLocked()) {
                LOGGER.warn("[PocketHome] {}", PocketHomeMessages.CONFIG_LOCKED_EN);
            }
        });
        CHUNK_GENS.register(modBus);
        PocketHomeNetworking.register();
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> io.github.ipoleksenko.pockethome.mc1201.forge.client.PocketHomeClient.register(modBus));

        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> PocketHomeCommands.register(e.getDispatcher()));
        MinecraftForge.EVENT_BUS.addListener((ServerStartingEvent e) -> {
            try {
                if (PocketHomeForgeConfig.SPEC.isLoaded()) {
                    CONFIG_STORE.saveCandidate(PocketHomeForgeConfig.toValidatedPocketHomeConfig(VERSION_TOP_EXCLUSIVE_Y));
                }
            } catch (Exception ignored) {}
            CONFIG_STORE.lockForActiveWorld();
            activeLevelManager = new PocketHomeLevelManager(e.getServer());
        });
        MinecraftForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> {
            if (activeLevelManager != null) { activeLevelManager.shutdown(); activeLevelManager = null; }
        });
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> CONFIG_STORE.unlockAfterWorldStopped());
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END && activeLevelManager != null) activeLevelManager.onServerTick();
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.onPlayerJoin(sp);
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (activeLevelManager != null) activeLevelManager.getPendingTeleports().remove(e.getEntity().getUUID());
        });
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ChunkEvent.Load e) -> {
            if (e.getWorld() instanceof Level lvl && PocketHomeLevelManager.isPocketHomeLevel(lvl)) PocketHomeGenerationGuard.enterChunkLoadEventDispatch();
        });
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ChunkEvent.Load e) -> {
            if (e.getWorld() instanceof Level lvl && PocketHomeLevelManager.isPocketHomeLevel(lvl)) PocketHomeGenerationGuard.exitChunkLoadEventDispatch();
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.LeftClickBlock e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ATTACKED);
            if (PocketHomeLevelManager.isPocketHomeLevel(e.getWorld()) && PocketHomeProtectionPolicy.shouldProtectBedrockBlock(e.getPos().getX(), e.getPos().getY(), e.getPos().getZ(), CONFIG_STORE.getActiveConfig())) {
                e.setCanceled(true);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((AttackEntityEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ATTACKED);
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ENTITY_INTERACTION);
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ITEM_USED);
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) {
                activeLevelManager.cancelPending(sp, CancelReason.BLOCK_INTERACTION);
                if (PocketHomeLevelManager.isPocketHomeLevel(e.getWorld())) {
                    String dimId = e.getWorld().dimension().location().toString();
                    boolean isOwner = PocketHomeAccessControl.isStrictOwnerOfDimension(sp.getUUID(), dimId);
                    boolean isCmd = e.getWorld().getBlockState(e.getPos()).getBlock() instanceof CommandBlock
                        || (e.getItemStack().getItem() instanceof BlockItem bi && bi.getBlock() instanceof CommandBlock);
                    if (isCmd && PocketHomeProtectionPolicy.shouldBlockCommandBlockInteraction(true, isOwner)) {
                        sp.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN), net.minecraft.Util.NIL_UUID);
                        e.setCanceled(true);
                        return;
                    }
                    PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
                    int placeY = e.getPos().relative(e.getFace() == null ? Direction.UP : e.getFace()).getY();
                    if (e.getItemStack().getItem() instanceof BlockItem && PocketHomeProtectionPolicy.isAboveMaxBuildHeight(placeY, cfg)) {
                        sp.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + String.format(PocketHomeMessages.BUILD_HEIGHT_LIMIT_EN, cfg.getMaxBuildHeight())), net.minecraft.Util.NIL_UUID);
                        e.setCanceled(true);
                    }
                }
            }
        });
        MinecraftForge.EVENT_BUS.addListener((BlockEvent.BreakEvent e) -> {
            if (e.getWorld() instanceof Level lvl && PocketHomeLevelManager.isPocketHomeLevel(lvl)) {
                if (PocketHomeProtectionPolicy.shouldProtectBedrockBlock(e.getPos().getX(), e.getPos().getY(), e.getPos().getZ(), CONFIG_STORE.getActiveConfig())) {
                    e.setCanceled(true);
                } else if (e.getState().getBlock() instanceof CommandBlock
                    && !PocketHomeAccessControl.isStrictOwnerOfDimension(e.getPlayer().getUUID(), lvl.dimension().location().toString())) {
                    if (e.getPlayer() instanceof ServerPlayer sp) sp.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN), net.minecraft.Util.NIL_UUID);
                    e.setCanceled(true);
                }
            }
        });
        LOGGER.info("[PocketHome] Initialized PocketHome by {} (MC 1.18.2 Forge)", PocketHomeConstants.AUTHOR);
    }
}