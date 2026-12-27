package io.github.ipoleksenko.pockethome.mc2641.fabric;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigValidator;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeLocalization;
import io.github.ipoleksenko.pockethome.shared.unobf.PocketHomeUnobfLevelManager;
import io.github.ipoleksenko.pockethome.shared.unobf.PocketHomeUnobfShared;
import io.github.ipoleksenko.pockethome.shared.unobf.UnobfCompat;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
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
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executor;

public final class PocketHomeMod implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger(PocketHomeConstants.MOD_NAME);
    public static final int VERSION_TOP_EXCLUSIVE_Y = 320;
    public static PocketHomeConfigStore CONFIG_STORE;
    private static volatile PocketHomeUnobfLevelManager activeLevelManager;

    private static final UnobfCompat COMPAT = new UnobfCompat() {
        @Override
        public ServerLevel createServerLevel(MinecraftServer server, Executor executor,
                                             LevelStorageSource.LevelStorageAccess access,
                                             PrimaryLevelData levelData, ResourceKey<Level> levelKey, LevelStem stem) {
            return new ServerLevel(server, executor, access, levelData, levelKey, stem, false, 0L, List.of(), false);
        }

        @Override
        public LevelStem createPocketStem(Holder<DimensionType> dimType, Holder<Biome> biome) {
            return new LevelStem(dimType, new PocketHomeChunkGenerator(biome));
        }

        @Override
        public void clearInvulnerableTime(ServerPlayer player) { player.setInvulnerableTime(0); }

        @Override
        public void sendRegisterDimension(ServerPlayer player, Identifier dimId) { PocketHomeNetworking.sendRegisterDimension(player, dimId); }
    };

    public static PocketHomeUnobfLevelManager getActiveLevelManager() { return activeLevelManager; }
    public static boolean isPocketHomeLevel(Level level) { return PocketHomeUnobfShared.isPocketHomeLevel(level); }

    @Override
    public void onInitialize() {
        Path configDir = FabricLoader.getInstance().getConfigDir();
        PocketHomeLocalization.loadOverrides(configDir.resolve(PocketHomeConstants.MOD_ID).resolve("lang"), "en_us");
        CONFIG_STORE = new PocketHomeConfigStore(configDir.resolve(PocketHomeConstants.CONFIG_FILE_NAME), VERSION_TOP_EXCLUSIVE_Y);
        try {
            PocketHomeConfigValidator.ValidationResult res = CONFIG_STORE.loadFromDisk();
            for (String w : res.getWarnings()) LOGGER.warn("[PocketHome] Config warning: {}", w);
        } catch (Exception e) {
            LOGGER.error("[PocketHome] Failed loading config; using defaults.", e);
        }

        PocketHomeUnobfShared.installHooks(
            CONFIG_STORE,
            dimId -> activeLevelManager == null ? null : activeLevelManager.resolveDynamicWorld(dimId),
            () -> { if (activeLevelManager != null) activeLevelManager.saveAll(); },
            (sp, reason) -> activeLevelManager != null && activeLevelManager.cancelPending(sp, reason)
        );

        Registry.register(BuiltInRegistries.CHUNK_GENERATOR, Identifier.fromNamespaceAndPath(PocketHomeConstants.MOD_ID, "void"), PocketHomeChunkGenerator.CODEC);
        PocketHomeNetworking.registerPayloads();
        ServerPlayNetworking.registerGlobalReceiver(PocketHomeNetworking.ToggleRequestPayload.TYPE, (payload, ctx) -> {
            ServerPlayer sp = ctx.player();
            ctx.server().execute(() -> { if (activeLevelManager != null) activeLevelManager.requestToggle(sp); });
        });

        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            try { CONFIG_STORE.loadFromDisk(); } catch (Exception ignored) {}
            activeLevelManager = new PocketHomeUnobfLevelManager(server, CONFIG_STORE, COMPAT, LOGGER, "PocketHome 26.4.1 Fabric");
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            if (activeLevelManager != null) { activeLevelManager.shutdown(); activeLevelManager = null; }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> CONFIG_STORE.unlockAfterWorldStopped());
        ServerTickEvents.END_SERVER_TICK.register(server -> { if (activeLevelManager != null) activeLevelManager.onServerTick(); });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (activeLevelManager != null) activeLevelManager.removePending(handler.getPlayer().getUUID());
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registries, env) ->
            PocketHomeUnobfShared.registerCommands(dispatcher, CONFIG_STORE,
                sp -> { if (activeLevelManager != null) activeLevelManager.requestToggle(sp); },
                () -> activeLevelManager == null ? 0 : activeLevelManager.getLoadedWorldCount(),
                "26.4.1 Fabric")
        );

        AttackBlockCallback.EVENT.register((player, world, hand, pos, dir) ->
            PocketHomeUnobfShared.shouldCancelLeftClickBlock(world, player, pos, CONFIG_STORE,
                (sp, r) -> activeLevelManager != null && activeLevelManager.cancelPending(sp, r)) ? InteractionResult.FAIL : InteractionResult.PASS);
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ATTACKED);
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ENTITY_INTERACTION);
            return InteractionResult.PASS;
        });
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (player instanceof ServerPlayer sp && activeLevelManager != null) activeLevelManager.cancelPending(sp, CancelReason.ITEM_USED);
            return InteractionResult.PASS;
        });
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, be) ->
            !PocketHomeUnobfShared.shouldCancelBreak(world, player, pos, state, CONFIG_STORE));
        UseBlockCallback.EVENT.register((player, world, hand, hit) ->
            PocketHomeUnobfShared.shouldCancelRightClickBlock(world, player, hit.getBlockPos(), hit.getDirection(), player.getItemInHand(hand), CONFIG_STORE,
                (sp, r) -> activeLevelManager != null && activeLevelManager.cancelPending(sp, r)) ? InteractionResult.FAIL : InteractionResult.PASS);

        LOGGER.info("[PocketHome] Initialized PocketHome by {} (MC 26.4.1 Fabric, shared unobf)", PocketHomeConstants.AUTHOR);
    }
}
