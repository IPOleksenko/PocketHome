package io.github.ipoleksenko.pockethome.mc2641.neoforge;

import com.mojang.serialization.MapCodec;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeLocalization;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import io.github.ipoleksenko.pockethome.shared.unobf.PocketHomeUnobfLevelManager;
import io.github.ipoleksenko.pockethome.shared.unobf.PocketHomeUnobfShared;
import io.github.ipoleksenko.pockethome.shared.unobf.UnobfCompat;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.neoforged.api.distmarker.Dist;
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
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executor;

@Mod(PocketHomeConstants.MOD_ID)
public final class PocketHomeMod {
    public static final Logger LOGGER = LoggerFactory.getLogger(PocketHomeConstants.MOD_NAME);
    public static final int VERSION_TOP_EXCLUSIVE_Y = 320;
    public static PocketHomeConfigStore CONFIG_STORE;
    private static volatile PocketHomeUnobfLevelManager activeLevelManager;

    private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> CHUNK_GENS =
        DeferredRegister.create(Registries.CHUNK_GENERATOR, PocketHomeConstants.MOD_ID);
    static { CHUNK_GENS.register("void", () -> PocketHomeChunkGenerator.CODEC); }

    private static final UnobfCompat COMPAT = new UnobfCompat() {
        @Override public ServerLevel createServerLevel(MinecraftServer server, Executor executor, LevelStorageSource.LevelStorageAccess access,
                                                       PrimaryLevelData levelData, ResourceKey<Level> levelKey, LevelStem stem) {
            return new ServerLevel(server, executor, access, levelData, levelKey, stem, false, 0L, List.of(), false);
        }
        @Override public LevelStem createPocketStem(Holder<DimensionType> dimType, Holder<Biome> biome) { return new LevelStem(dimType, new PocketHomeChunkGenerator(biome)); }
        @Override public void clearInvulnerableTime(ServerPlayer player) { player.setInvulnerableTime(0); }
        @Override public void sendRegisterDimension(ServerPlayer player, Identifier dimId) { PocketHomeNetworking.sendRegisterDimension(player, dimId); }
    };

    public static PocketHomeUnobfLevelManager getActiveLevelManager() { return activeLevelManager; }
    public static boolean isPocketHomeLevel(Level level) { return PocketHomeUnobfShared.isPocketHomeLevel(level); }

    public PocketHomeMod(IEventBus modBus, ModContainer container) {
        Path configDir = FMLPaths.CONFIGDIR.get();
        PocketHomeLocalization.loadOverrides(configDir.resolve(PocketHomeConstants.MOD_ID).resolve("lang"), "en_us");
        CONFIG_STORE = new PocketHomeConfigStore(configDir.resolve(PocketHomeConstants.CONFIG_FILE_NAME), VERSION_TOP_EXCLUSIVE_Y);
        PocketHomeUnobfShared.installHooks(
            CONFIG_STORE,
            dimId -> activeLevelManager == null ? null : activeLevelManager.resolveDynamicWorld(dimId),
            () -> { if (activeLevelManager != null) activeLevelManager.saveAll(); },
            (sp, r) -> activeLevelManager != null && activeLevelManager.cancelPending(sp, r)
        );
        container.registerConfig(ModConfig.Type.LOCAL, PocketHomeNeoForgeConfig.SPEC, "pockethome-common.toml");
        modBus.addListener((ModConfigEvent.Loading e) -> {
            if (e.getConfig().getSpec() == PocketHomeNeoForgeConfig.SPEC && !CONFIG_STORE.isLocked()) {
                try { CONFIG_STORE.saveCandidate(PocketHomeNeoForgeConfig.toValidatedPocketHomeConfig(VERSION_TOP_EXCLUSIVE_Y)); } catch (Exception ignored) {}
            }
        });
        modBus.addListener((ModConfigEvent.Reloading e) -> {
            if (e.getConfig().getSpec() == PocketHomeNeoForgeConfig.SPEC && CONFIG_STORE.isLocked()) LOGGER.warn("[PocketHome] {}", PocketHomeMessages.CONFIG_LOCKED_EN);
        });
        CHUNK_GENS.register(modBus);
        modBus.addListener(PocketHomeNetworking::registerPayloads);
        if (FMLEnvironment.getDist() == Dist.CLIENT) {
            io.github.ipoleksenko.pockethome.mc2641.neoforge.client.PocketHomeClient.register(modBus, container);
        }
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> PocketHomeUnobfShared.registerCommands(
            e.getDispatcher(), CONFIG_STORE,
            sp -> { if (activeLevelManager != null) activeLevelManager.requestToggle(sp); },
            () -> activeLevelManager == null ? 0 : activeLevelManager.getLoadedWorldCount(),
            "26.4.1 NeoForge"));
        NeoForge.EVENT_BUS.addListener((ServerStartingEvent e) -> {
            try { if (PocketHomeNeoForgeConfig.SPEC.isLoaded()) CONFIG_STORE.saveCandidate(PocketHomeNeoForgeConfig.toValidatedPocketHomeConfig(VERSION_TOP_EXCLUSIVE_Y)); } catch (Exception ignored) {}
            activeLevelManager = new PocketHomeUnobfLevelManager(e.getServer(), CONFIG_STORE, COMPAT, LOGGER, "PocketHome 26.4.1 NeoForge");
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> { if (activeLevelManager != null) { activeLevelManager.shutdown(); activeLevelManager = null; } });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> CONFIG_STORE.unlockAfterWorldStopped());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> { if (activeLevelManager != null) activeLevelManager.onServerTick(); });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { if (activeLevelManager != null) activeLevelManager.removePending(e.getEntity().getUUID()); });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.LeftClickBlock e) -> {
            if (PocketHomeUnobfShared.shouldCancelLeftClickBlock(e.getLevel(), e.getEntity(), e.getPos(), CONFIG_STORE,
                (sp, r) -> activeLevelManager != null && activeLevelManager.cancelPending(sp, r))) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((AttackEntityEvent e) -> { if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ATTACKED); });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract e) -> { if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ENTITY_INTERACTION); });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem e) -> { if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ITEM_USED); });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock e) -> {
            if (PocketHomeUnobfShared.shouldCancelRightClickBlock(e.getLevel(), e.getEntity(), e.getPos(), e.getFace(), e.getItemStack(), CONFIG_STORE,
                (sp, r) -> activeLevelManager != null && activeLevelManager.cancelPending(sp, r))) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.block.BreakBlockEvent e) -> {
            if (e.getLevel() instanceof Level lvl && PocketHomeUnobfShared.shouldCancelBreak(lvl, e.getPlayer(), e.getPos(), e.getState(), CONFIG_STORE)) e.setCanceled(true);
        });
        LOGGER.info("[PocketHome] Initialized PocketHome by {} (MC 26.4.1 NeoForge, shared unobf)", PocketHomeConstants.AUTHOR);
    }
}
