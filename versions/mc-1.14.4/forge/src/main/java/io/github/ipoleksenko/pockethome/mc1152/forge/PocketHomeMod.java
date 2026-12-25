package io.github.ipoleksenko.pockethome.mc1152.forge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeLocalization;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import net.minecraft.block.CommandBlockBlock;
import net.minecraft.command.Commands;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.util.Direction;
import net.minecraft.util.FoodStats;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.surfacebuilders.SurfaceBuilder;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerSetSpawnEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.event.world.ExplosionEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.DeferredWorkQueue;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.event.server.FMLServerStartingEvent;
import net.minecraftforge.fml.event.server.FMLServerStoppedEvent;
import net.minecraftforge.fml.event.server.FMLServerStoppingEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod(PocketHomeConstants.MOD_ID)
public final class PocketHomeMod {
    public static final Logger LOGGER = LogManager.getLogger(PocketHomeConstants.MOD_NAME);
    public static final int VERSION_TOP_EXCLUSIVE_Y = 256;
    public static Biome POCKET_BIOME;
    public static PocketHomeConfigStore CONFIG_STORE;
    private static volatile PocketHomeLevelManager activeLevelManager;
    private static final Map<UUID, Integer> LAST_FOOD = new ConcurrentHashMap<>();
    private static Field EXHAUSTION_FIELD;
    private static Field FOOD_TIMER_FIELD;

    static {
        try { EXHAUSTION_FIELD = ObfuscationReflectionHelper.findField(FoodStats.class, "field_75126_c"); } catch (Throwable ignored) {}
        try { FOOD_TIMER_FIELD = ObfuscationReflectionHelper.findField(FoodStats.class, "field_75123_d"); } catch (Throwable ignored) {}
    }

    public static PocketHomeLevelManager getActiveLevelManager() { return activeLevelManager; }

    public PocketHomeMod() {
        Path configDir = FMLPaths.CONFIGDIR.get();
        PocketHomeLocalization.loadOverrides(configDir.resolve(PocketHomeConstants.MOD_ID).resolve("lang"), "en_us");
        CONFIG_STORE = new PocketHomeConfigStore(configDir.resolve(PocketHomeConstants.CONFIG_FILE_NAME), VERSION_TOP_EXCLUSIVE_Y);
        try { CONFIG_STORE.loadFromDisk(); } catch (Exception e) { LOGGER.error("[PocketHome] Config load failed", e); }

        FMLJavaModLoadingContext.get().getModEventBus().addListener((FMLCommonSetupEvent e) -> {
            DeferredWorkQueue.runLater(() -> {
                POCKET_BIOME = Registry.register(Registry.BIOME, new ResourceLocation(PocketHomeConstants.MOD_ID, "pockethome"),
                    new Biome(new Biome.Builder()
                        .surfaceBuilder(SurfaceBuilder.NOPE, SurfaceBuilder.GRASS_DIRT_GRAVEL_CONFIG)
                        .precipitation(Biome.RainType.NONE)
                        .category(Biome.Category.NONE)
                        .depth(0.0F).scale(0.0F).temperature(0.5F).downfall(0.0F)
                        .waterColor(4159204).waterFogColor(329011)
                    ) {});
            });
            PocketHomeNetworking.register();
        });
        DistExecutor.runWhenOn(Dist.CLIENT, () -> () ->
            FMLJavaModLoadingContext.get().getModEventBus().addListener((FMLClientSetupEvent e) ->
                DeferredWorkQueue.runLater(io.github.ipoleksenko.pockethome.mc1152.forge.client.PocketHomeClient::register))
        );

        MinecraftForge.EVENT_BUS.addListener((FMLServerStartingEvent e) -> {
            try { CONFIG_STORE.loadFromDisk(); } catch (Exception ignored) {}
            CONFIG_STORE.lockForActiveWorld();
            activeLevelManager = new PocketHomeLevelManager(e.getServer());
            e.getCommandDispatcher().register(Commands.literal("pockethome")
                .executes(ctx -> {
                    if (ctx.getSource().getEntity() instanceof ServerPlayerEntity && activeLevelManager != null) {
                        activeLevelManager.requestToggle((ServerPlayerEntity) ctx.getSource().getEntity());
                        return 1;
                    }
                    return 0;
                })
                .then(Commands.literal("status").executes(ctx -> {
                    PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
                    ctx.getSource().sendFeedback(new StringTextComponent(String.format(
                        "[PocketHome] Locked=%s | MaxBuild=%d (SpawnY=%d) | Platform=%d | BorderR=%d ch | Delay=%ds | Worlds=%d",
                        CONFIG_STORE.isLocked(), cfg.getMaxBuildHeight(), cfg.getSpawnY(),
                        cfg.getPlatformSize(), cfg.getBorderRadiusChunks(), cfg.getTeleportDelaySeconds(),
                        activeLevelManager == null ? 0 : activeLevelManager.getLoadedWorlds().size()
                    )), false);
                    return 1;
                }))
                .then(Commands.literal("config").then(Commands.literal("set").executes(ctx -> {
                    ctx.getSource().sendErrorMessage(new StringTextComponent("[PocketHome] " + PocketHomeMessages.CONFIG_LOCKED_EN));
                    return 0;
                })))
            );
        });
        MinecraftForge.EVENT_BUS.addListener((FMLServerStoppingEvent e) -> {
            if (activeLevelManager != null) { activeLevelManager.shutdown(); activeLevelManager = null; }
            LAST_FOOD.clear();
        });
        MinecraftForge.EVENT_BUS.addListener((FMLServerStoppedEvent e) -> CONFIG_STORE.unlockAfterWorldStopped());
        MinecraftForge.EVENT_BUS.addListener((WorldEvent.Save e) -> {
            if (activeLevelManager != null && !e.getWorld().isRemote()) activeLevelManager.saveAll();
        });
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END && activeLevelManager != null) activeLevelManager.onServerTick();
        });
        MinecraftForge.EVENT_BUS.addListener((TickEvent.PlayerTickEvent e) -> {
            if (e.phase != TickEvent.Phase.START || e.player.world.isRemote) return;
            if (!PocketHomeLevelManager.isPocketHomeLevel(e.player.world)) {
                LAST_FOOD.remove(e.player.getUniqueID());
                return;
            }
            FoodStats fs = e.player.getFoodStats();
            int prev = LAST_FOOD.getOrDefault(e.player.getUniqueID(), fs.getFoodLevel());
            if (fs.getFoodLevel() < prev) fs.setFoodLevel(prev);
            LAST_FOOD.put(e.player.getUniqueID(), fs.getFoodLevel());
            try { if (EXHAUSTION_FIELD != null) EXHAUSTION_FIELD.setFloat(fs, 0.0F); } catch (Throwable ignored) {}
            try { if (FOOD_TIMER_FIELD != null && !PocketHomeProtectionPolicy.canNaturallyRegenerateHealth(true, fs.getFoodLevel())) FOOD_TIMER_FIELD.setInt(fs, 0); } catch (Throwable ignored) {}
        });
        MinecraftForge.EVENT_BUS.addListener((LivingAttackEvent e) -> {
            if (!(e.getEntityLiving() instanceof ServerPlayerEntity)) return;
            ServerPlayerEntity sp = (ServerPlayerEntity) e.getEntityLiving();
            if (activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.DAMAGED);
            if (PocketHomeProtectionPolicy.shouldCancelPlayerDamage(PocketHomeLevelManager.isPocketHomeLevel(sp.world))) {
                e.setCanceled(true);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerSetSpawnEvent e) -> {
            if (PocketHomeProtectionPolicy.shouldBlockRespawnPointUpdate(PocketHomeLevelManager.isPocketHomeLevel(e.getPlayer().world))) {
                e.setCanceled(true);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ExplosionEvent.Detonate e) -> {
            if (PocketHomeLevelManager.isPocketHomeLevel(e.getWorld())) e.getAffectedBlocks().clear();
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (activeLevelManager != null) activeLevelManager.getPendingTeleports().remove(e.getPlayer().getUniqueID());
            LAST_FOOD.remove(e.getPlayer().getUniqueID());
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.LeftClickBlock e) -> {
            if (e.getPlayer() instanceof ServerPlayerEntity && activeLevelManager != null) activeLevelManager.cancelPending((ServerPlayerEntity) e.getPlayer(), CancelReason.ATTACKED);
            if (PocketHomeLevelManager.isPocketHomeLevel(e.getWorld()) && PocketHomeProtectionPolicy.shouldProtectBedrockBlock(e.getPos().getX(), e.getPos().getY(), e.getPos().getZ(), CONFIG_STORE.getActiveConfig())) {
                e.setCanceled(true);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((AttackEntityEvent e) -> {
            if (e.getPlayer() instanceof ServerPlayerEntity && activeLevelManager != null) activeLevelManager.cancelPending((ServerPlayerEntity) e.getPlayer(), CancelReason.ATTACKED);
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract e) -> {
            if (e.getPlayer() instanceof ServerPlayerEntity && activeLevelManager != null) activeLevelManager.cancelPending((ServerPlayerEntity) e.getPlayer(), CancelReason.ENTITY_INTERACTION);
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem e) -> {
            if (e.getPlayer() instanceof ServerPlayerEntity && activeLevelManager != null) activeLevelManager.cancelPending((ServerPlayerEntity) e.getPlayer(), CancelReason.ITEM_USED);
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock e) -> {
            PlayerEntity p = e.getPlayer();
            if (p instanceof ServerPlayerEntity && activeLevelManager != null) {
                ServerPlayerEntity sp = (ServerPlayerEntity) p;
                activeLevelManager.cancelPending(sp, CancelReason.BLOCK_INTERACTION);
                if (PocketHomeLevelManager.isPocketHomeLevel(e.getWorld())) {
                    boolean isOwner = PocketHomeAccessControl.isStrictOwnerOfDimension(sp.getUniqueID(), PocketHomeLevelManager.dimIdOf(e.getWorld()));
                    boolean isCmd = e.getWorld().getBlockState(e.getPos()).getBlock() instanceof CommandBlockBlock
                        || (e.getItemStack().getItem() instanceof BlockItem && ((BlockItem) e.getItemStack().getItem()).getBlock() instanceof CommandBlockBlock);
                    if (isCmd && PocketHomeProtectionPolicy.shouldBlockCommandBlockInteraction(true, isOwner)) {
                        sp.sendMessage(new StringTextComponent("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN));
                        e.setCanceled(true);
                        return;
                    }
                    PocketHomeConfig cfg = CONFIG_STORE.getActiveConfig();
                    int placeY = e.getPos().offset(e.getFace() == null ? Direction.UP : e.getFace()).getY();
                    if (e.getItemStack().getItem() instanceof BlockItem && PocketHomeProtectionPolicy.isAboveMaxBuildHeight(placeY, cfg)) {
                        sp.sendMessage(new StringTextComponent("[PocketHome] " + String.format(PocketHomeMessages.BUILD_HEIGHT_LIMIT_EN, cfg.getMaxBuildHeight())));
                        e.setCanceled(true);
                    }
                }
            }
        });
        MinecraftForge.EVENT_BUS.addListener((BlockEvent.BreakEvent e) -> {
            if (e.getWorld() instanceof World && PocketHomeLevelManager.isPocketHomeLevel((World) e.getWorld())) {
                World lvl = (World) e.getWorld();
                if (PocketHomeProtectionPolicy.shouldProtectBedrockBlock(e.getPos().getX(), e.getPos().getY(), e.getPos().getZ(), CONFIG_STORE.getActiveConfig())) {
                    e.setCanceled(true);
                } else if (e.getState().getBlock() instanceof CommandBlockBlock
                    && !PocketHomeAccessControl.isStrictOwnerOfDimension(e.getPlayer().getUniqueID(), PocketHomeLevelManager.dimIdOf(lvl))) {
                    if (e.getPlayer() instanceof ServerPlayerEntity) {
                        ((ServerPlayerEntity) e.getPlayer()).sendMessage(new StringTextComponent("[PocketHome] " + PocketHomeMessages.COMMAND_BLOCK_OWNER_ONLY_EN));
                    }
                    e.setCanceled(true);
                }
            }
        });
        LOGGER.info("[PocketHome] Initialized PocketHome by {} (Forge pure-event)", PocketHomeConstants.AUTHOR);
    }
}
