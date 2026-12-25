package io.github.ipoleksenko.pockethome.mc1211.forge;

import com.mojang.serialization.MapCodec;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeLocalization;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import net.minecraft.commands.Commands;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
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
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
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

    private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> CHUNK_GENS =
        DeferredRegister.create(Registries.CHUNK_GENERATOR, PocketHomeConstants.MOD_ID);

    static {
        CHUNK_GENS.register("void", () -> PocketHomeChunkGenerator.CODEC);
    }

    public static PocketHomeLevelManager getActiveLevelManager() { return activeLevelManager; }

    public static boolean isPocketHomeLevel(Level level) {
        return level != null && PocketHomeConstants.isPocketHomeDimensionId(level.dimension().location().toString());
    }

    public PocketHomeMod(FMLJavaModLoadingContext context) {
        IEventBus modBus = context.getModEventBus();
        IEventBus forgeBus = MinecraftForge.EVENT_BUS;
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
        registerCommonConfigCompat(context);
        modBus.addListener((ModConfigEvent.Loading e) -> {
            if (e.getConfig().getSpec() == PocketHomeForgeConfig.SPEC && !CONFIG_STORE.isLocked()) {
                try { CONFIG_STORE.saveCandidate(PocketHomeForgeConfig.toValidatedPocketHomeConfig(VERSION_TOP_EXCLUSIVE_Y)); } catch (Exception ignored) {}
            }
        });
        CHUNK_GENS.register(modBus);
        PocketHomeNetworking.register();
        if (FMLEnvironment.dist == Dist.CLIENT) {
            io.github.ipoleksenko.pockethome.mc1211.forge.client.PocketHomeClient.register(modBus, forgeBus);
        }

        forgeBus.addListener((RegisterCommandsEvent e) ->
            e.getDispatcher().register(Commands.literal("pockethome")
                .executes(ctx -> {
                    if (ctx.getSource().getEntity() instanceof ServerPlayer sp && activeLevelManager != null) {
                        activeLevelManager.requestToggle(sp);
                        return 1;
                    }
                    return 0;
                })
                .then(Commands.literal("status").executes(ctx -> {
                    PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
                    String info = String.format("[PocketHome 1.21.1 Forge] Locked=%s | MaxBuild=%d | Platform=%d | BorderR=%d ch | Delay=%ds | Worlds=%d",
                        CONFIG_STORE.isLocked(), cfg.getMaxBuildHeight(), cfg.getPlatformSize(),
                        cfg.getBorderRadiusChunks(), cfg.getTeleportDelaySeconds(),
                        activeLevelManager == null ? 0 : activeLevelManager.getLoadedWorlds().size());
                    ctx.getSource().sendSuccess(() -> Component.literal(info), false);
                    return 1;
                }))
                .then(Commands.literal("config").then(Commands.literal("set").executes(ctx -> {
                    ctx.getSource().sendFailure(Component.literal("[PocketHome] " + PocketHomeMessages.CONFIG_LOCKED_EN));
                    return 0;
                })))
            )
        );
        forgeBus.addListener((ServerStartingEvent e) -> {
            try {
                if (PocketHomeForgeConfig.SPEC.isLoaded()) {
                    CONFIG_STORE.saveCandidate(PocketHomeForgeConfig.toValidatedPocketHomeConfig(VERSION_TOP_EXCLUSIVE_Y));
                }
            } catch (Exception ignored) {}
            CONFIG_STORE.lockForActiveWorld();
            activeLevelManager = new PocketHomeLevelManager(e.getServer());
        });
        forgeBus.addListener((ServerStoppingEvent e) -> {
            if (activeLevelManager != null) { activeLevelManager.shutdown(); activeLevelManager = null; }
        });
        forgeBus.addListener((ServerStoppedEvent e) -> CONFIG_STORE.unlockAfterWorldStopped());
        forgeBus.addListener((TickEvent.ServerTickEvent.Post e) -> {
            if (activeLevelManager != null) activeLevelManager.onServerTick();
        });
        forgeBus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (activeLevelManager != null) activeLevelManager.getPendingTeleports().remove(e.getEntity().getUUID());
        });
        forgeBus.addListener((PlayerInteractEvent.LeftClickBlock e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ATTACKED);
            if (isPocketHomeLevel(e.getLevel()) && PocketHomeProtectionPolicy.shouldProtectBedrockBlock(e.getPos().getX(), e.getPos().getY(), e.getPos().getZ(), CONFIG_STORE.getActiveConfig())) {
                e.setCanceled(true);
            }
        });
        forgeBus.addListener((AttackEntityEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ATTACKED);
        });
        forgeBus.addListener((PlayerInteractEvent.EntityInteract e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ENTITY_INTERACTION);
        });
        forgeBus.addListener((PlayerInteractEvent.RightClickItem e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ITEM_USED);
        });
        forgeBus.addListener((PlayerInteractEvent.RightClickBlock e) -> {
            if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) {
                activeLevelManager.cancelPending(sp, CancelReason.BLOCK_INTERACTION);
                if (isPocketHomeLevel(e.getLevel())) {
                    String dimId = e.getLevel().dimension().location().toString();
                    boolean isOwner = PocketHomeAccessControl.isStrictOwnerOfDimension(sp.getUUID(), dimId);
                    boolean isCmd = e.getLevel().getBlockState(e.getPos()).getBlock() instanceof CommandBlock
                        || (e.getItemStack().getItem() instanceof BlockItem bi && bi.getBlock() instanceof CommandBlock);
                    if (isCmd && PocketHomeProtectionPolicy.shouldBlockCommandBlockInteraction(true, isOwner)) {
                        sp.sendSystemMessage(Component.literal("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN));
                        e.setCanceled(true);
                        return;
                    }
                    PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
                    int placeY = e.getPos().relative(e.getFace() == null ? Direction.UP : e.getFace()).getY();
                    if (e.getItemStack().getItem() instanceof BlockItem && PocketHomeProtectionPolicy.isAboveMaxBuildHeight(placeY, cfg)) {
                        sp.sendSystemMessage(Component.literal("[PocketHome] " + String.format(PocketHomeMessages.BUILD_HEIGHT_LIMIT_EN, cfg.getMaxBuildHeight())));
                        e.setCanceled(true);
                    }
                }
            }
        });
        forgeBus.addListener((BlockEvent.BreakEvent e) -> {
            if (e.getLevel() instanceof Level lvl && isPocketHomeLevel(lvl)) {
                if (PocketHomeProtectionPolicy.shouldProtectBedrockBlock(e.getPos().getX(), e.getPos().getY(), e.getPos().getZ(), CONFIG_STORE.getActiveConfig())) {
                    e.setCanceled(true);
                } else if (e.getState().getBlock() instanceof CommandBlock
                    && !PocketHomeAccessControl.isStrictOwnerOfDimension(e.getPlayer().getUUID(), lvl.dimension().location().toString())) {
                    if (e.getPlayer() instanceof ServerPlayer sp) sp.sendSystemMessage(Component.literal("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN));
                    e.setCanceled(true);
                }
            }
        });
        LOGGER.info("[PocketHome] Initialized PocketHome by {} (MC 1.21.1 Forge)", PocketHomeConstants.AUTHOR);
    }

    @SuppressWarnings("removal")
    private static void registerCommonConfigCompat(FMLJavaModLoadingContext context) {
        try {
            java.lang.reflect.Method m = context.getClass().getMethod("registerConfig", ModConfig.Type.class, net.minecraftforge.common.ForgeConfigSpec.class, String.class);
            m.invoke(context, ModConfig.Type.COMMON, PocketHomeForgeConfig.SPEC, "pockethome-common.toml");
            return;
        } catch (NoSuchMethodException ignored) {
        } catch (Exception e) {
            throw new RuntimeException("Failed invoking context.registerConfig", e);
        }
        try {
            Class<?> mlc = Class.forName("net.minecraftforge.fml.ModLoadingContext");
            Object inst = mlc.getMethod("get").invoke(null);
            for (java.lang.reflect.Method m : mlc.getMethods()) {
                if (m.getName().equals("registerConfig") && m.getParameterCount() == 3) {
                    m.invoke(inst, ModConfig.Type.COMMON, PocketHomeForgeConfig.SPEC, "pockethome-common.toml");
                    return;
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed invoking ModLoadingContext.registerConfig", e);
        }
        throw new IllegalStateException("No Forge registerConfig method found");
    }
}