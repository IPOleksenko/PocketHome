package io.github.ipoleksenko.pockethome.mc2641.forge;

import com.mojang.serialization.MapCodec;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeLocalization;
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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.bus.BusGroup;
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

    public PocketHomeMod(FMLJavaModLoadingContext context) {
        BusGroup modBusGroup = context.getModBusGroup();
        Path configDir = FMLPaths.CONFIGDIR.get();
        PocketHomeLocalization.loadOverrides(configDir.resolve(PocketHomeConstants.MOD_ID).resolve("lang"), "en_us");
        CONFIG_STORE = new PocketHomeConfigStore(configDir.resolve(PocketHomeConstants.CONFIG_FILE_NAME), VERSION_TOP_EXCLUSIVE_Y);
        PocketHomeUnobfShared.installHooks(
            CONFIG_STORE,
            dimId -> activeLevelManager == null ? null : activeLevelManager.resolveDynamicWorld(dimId),
            () -> { if (activeLevelManager != null) activeLevelManager.saveAll(); },
            (sp, r) -> activeLevelManager != null && activeLevelManager.cancelPending(sp, r)
        );
        context.registerConfig(ModConfig.Type.COMMON, PocketHomeForgeConfig.SPEC, "pockethome-common.toml");
        ModConfigEvent.Loading.getBus(modBusGroup).addListener(e -> {
            if (e.getConfig().getSpec() == PocketHomeForgeConfig.SPEC && !CONFIG_STORE.isLocked()) {
                try { CONFIG_STORE.saveCandidate(PocketHomeForgeConfig.toValidatedPocketHomeConfig(VERSION_TOP_EXCLUSIVE_Y)); } catch (Exception ignored) {}
            }
        });
        CHUNK_GENS.register(modBusGroup);
        PocketHomeNetworking.register();
        if (FMLEnvironment.dist == Dist.CLIENT) {
            io.github.ipoleksenko.pockethome.mc2641.forge.client.PocketHomeClient.register();
        }
        RegisterCommandsEvent.BUS.addListener(e -> PocketHomeUnobfShared.registerCommands(
            e.getDispatcher(), CONFIG_STORE,
            sp -> { if (activeLevelManager != null) activeLevelManager.requestToggle(sp); },
            () -> activeLevelManager == null ? 0 : activeLevelManager.getLoadedWorldCount(),
            "26.4.1 Forge"));
        ServerStartingEvent.BUS.addListener(e -> {
            try { if (PocketHomeForgeConfig.SPEC.isLoaded()) CONFIG_STORE.saveCandidate(PocketHomeForgeConfig.toValidatedPocketHomeConfig(VERSION_TOP_EXCLUSIVE_Y)); } catch (Exception ignored) {}
            activeLevelManager = new PocketHomeUnobfLevelManager(e.getServer(), CONFIG_STORE, COMPAT, LOGGER, "PocketHome 26.4.1 Forge");
        });
        ServerStoppingEvent.BUS.addListener(e -> { if (activeLevelManager != null) { activeLevelManager.shutdown(); activeLevelManager = null; } });
        ServerStoppedEvent.BUS.addListener(e -> CONFIG_STORE.unlockAfterWorldStopped());
        TickEvent.ServerTickEvent.Post.BUS.addListener(e -> { if (activeLevelManager != null) activeLevelManager.onServerTick(); });
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(e -> { if (activeLevelManager != null) activeLevelManager.removePending(e.getEntity().getUUID()); });
        PlayerInteractEvent.LeftClickBlock.BUS.addListener((java.util.function.Predicate<PlayerInteractEvent.LeftClickBlock>) e ->
            PocketHomeUnobfShared.shouldCancelLeftClickBlock(
                e.getLevel(), e.getEntity(), e.getPos(), CONFIG_STORE, (sp, r) -> activeLevelManager != null && activeLevelManager.cancelPending(sp, r)));
        AttackEntityEvent.BUS.addListener((java.util.function.Predicate<AttackEntityEvent>) e -> { if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ATTACKED); return false; });
        PlayerInteractEvent.EntityInteractSpecific.BUS.addListener((java.util.function.Predicate<PlayerInteractEvent.EntityInteractSpecific>) e -> { if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ENTITY_INTERACTION); return false; });
        PlayerInteractEvent.RightClickItem.BUS.addListener((java.util.function.Predicate<PlayerInteractEvent.RightClickItem>) e -> { if (e.getEntity() instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ITEM_USED); return false; });
        PlayerInteractEvent.RightClickBlock.BUS.addListener((java.util.function.Predicate<PlayerInteractEvent.RightClickBlock>) e ->
            PocketHomeUnobfShared.shouldCancelRightClickBlock(
                e.getLevel(), e.getEntity(), e.getPos(), e.getFace(), e.getItemStack(), CONFIG_STORE,
                (sp, r) -> activeLevelManager != null && activeLevelManager.cancelPending(sp, r)));
        BlockEvent.BreakEvent.BUS.addListener((java.util.function.Predicate<BlockEvent.BreakEvent>) e -> e.getLevel() instanceof Level lvl && PocketHomeUnobfShared.shouldCancelBreak(lvl, e.getPlayer(), e.getPos(), e.getState(), CONFIG_STORE));
        LOGGER.info("[PocketHome] Initialized PocketHome by {} (MC 26.4.1 Forge, shared unobf)", PocketHomeConstants.AUTHOR);
    }
}
