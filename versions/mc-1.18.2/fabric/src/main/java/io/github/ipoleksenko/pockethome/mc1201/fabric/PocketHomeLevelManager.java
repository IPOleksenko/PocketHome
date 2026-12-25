package io.github.ipoleksenko.pockethome.mc1201.fabric;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import io.github.ipoleksenko.pockethome.shared.modern.PocketHomeStorageMarker;

import com.google.common.collect.ImmutableList;
import com.mojang.serialization.Lifecycle;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.ExtraBlockEntry;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.geometry.BlockCoordinate;
import io.github.ipoleksenko.pockethome.core.geometry.PlatformGeometry;
import io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl;
import io.github.ipoleksenko.pockethome.core.security.PocketHomePaths;
import io.github.ipoleksenko.pockethome.core.state.PlayerTeleportRecord;
import io.github.ipoleksenko.pockethome.core.state.PocketHomeWorldState;
import io.github.ipoleksenko.pockethome.core.state.ReturnPoint;
import io.github.ipoleksenko.pockethome.core.state.TeleportState;
import io.github.ipoleksenko.pockethome.core.state.TeleportStateMachine;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.teleport.PendingTeleport;
import io.github.ipoleksenko.pockethome.core.teleport.PendingTeleportManager;
import io.github.ipoleksenko.pockethome.core.teleport.TeleportRequestHandler;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import io.github.ipoleksenko.pockethome.core.util.MiniJson;
import io.github.ipoleksenko.pockethome.shared.modern.mixin.MinecraftServerAccessor;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.progress.ChunkProgressListener;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;

import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages truly independent, UUID-isolated {@link ServerLevel} instances stored at
 * {@code saves/PocketHome/<UUID>/} (singleplayer) or {@code <serverWorldsParent>/PocketHome/<UUID>/}
 * (dedicated server), plus teleport state machine, platform restoration, and time/border isolation.
 */
public final class PocketHomeLevelManager {
    private static final ResourceKey<DimensionType> POCKET_DIM_TYPE_KEY = ResourceKey.create(
        Registry.DIMENSION_TYPE_REGISTRY,
        new ResourceLocation(PocketHomeConstants.MOD_ID, "pockethome")
    );
    private static final ResourceKey<Biome> POCKET_BIOME_KEY = ResourceKey.create(
        Registry.BIOME_REGISTRY,
        new ResourceLocation(PocketHomeConstants.MOD_ID, "pockethome")
    );

    private static final ChunkProgressListener NOOP_PROGRESS = new ChunkProgressListener() {
        @Override public void updateSpawnPos(ChunkPos pos) {}
        @Override public void onStatusChange(ChunkPos pos, net.minecraft.world.level.chunk.ChunkStatus status) {}
        @Override public void start() {}
        @Override public void stop() {}
    };

    private final MinecraftServer server;
    private final Path savesRoot;
    private final Path pocketHomeRoot;
    private final Map<UUID, LoadedPocketWorld> loadedWorlds = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerTeleportRecord> teleportRecords = new ConcurrentHashMap<>();
    private final PendingTeleportManager pendingTeleports = new PendingTeleportManager();
    private long serverTickCounter = 0L;

    public static final class LoadedPocketWorld {
        public final UUID ownerUuid;
        public final ResourceKey<Level> levelKey;
        public final LevelStorageSource.LevelStorageAccess storageAccess;
        public final PrimaryLevelData levelData;
        public final ServerLevel serverLevel;
        public final Path worldDir;
        public final Path worldStateFile;
        public PocketHomeWorldState worldState;

        LoadedPocketWorld(
            UUID ownerUuid,
            ResourceKey<Level> levelKey,
            LevelStorageSource.LevelStorageAccess storageAccess,
            PrimaryLevelData levelData,
            ServerLevel serverLevel,
            Path worldDir,
            Path worldStateFile,
            PocketHomeWorldState worldState
        ) {
            this.ownerUuid = ownerUuid;
            this.levelKey = levelKey;
            this.storageAccess = storageAccess;
            this.levelData = levelData;
            this.serverLevel = serverLevel;
            this.worldDir = worldDir;
            this.worldStateFile = worldStateFile;
            this.worldState = worldState;
        }
    }

    public PocketHomeLevelManager(MinecraftServer server) {
        this.server = server;
        Path worldRoot = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
                this.savesRoot = worldRoot;
        this.pocketHomeRoot = PocketHomePaths.pocketHomeRoot(this.savesRoot);
        try {
            Files.createDirectories(this.pocketHomeRoot);
        } catch (IOException e) {
            PocketHomeMod.LOGGER.error("[PocketHome] Failed to create PocketHome root directory: {}", this.pocketHomeRoot, e);
        }
    }

    public Path getSavesRoot() {
        return savesRoot;
    }

    public Path getPocketHomeRoot() {
        return pocketHomeRoot;
    }

    public PendingTeleportManager getPendingTeleports() {
        return pendingTeleports;
    }

    public Map<UUID, LoadedPocketWorld> getLoadedWorlds() {
        return loadedWorlds;
    }

    public static ResourceKey<Level> levelKeyFor(UUID ownerUuid) {
        return ResourceKey.create(
            Registry.DIMENSION_REGISTRY,
            new ResourceLocation(
                PocketHomeConstants.MOD_ID,
                PocketHomeConstants.dimensionPathFor(ownerUuid.toString())
            )
        );
    }

    public static boolean isPocketHomeLevel(Level level) {
        return level != null && PocketHomeConstants.isPocketHomeDimensionId(level.dimension().location().toString());
    }

    public String getCurrentWorldId() {
        return server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();
    }

    public PlayerTeleportRecord getOrLoadRecord(UUID playerUuid, String currentDimensionId) {
        PlayerTeleportRecord cached = teleportRecords.get(playerUuid);
        if (cached != null) {
            return cached;
        }
        Path file = PocketHomePaths.returnStateFile(savesRoot, playerUuid);
        PlayerTeleportRecord loaded = null;
        if (Files.exists(file)) {
            try {
                String json = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                Map<String, Object> map = MiniJson.parseObject(json);
                loaded = PlayerTeleportRecord.fromMap(map, playerUuid, System.currentTimeMillis());
            } catch (Exception e) {
                PocketHomeMod.LOGGER.warn("[PocketHome] Failed to parse return state for {}; recovering safely.", playerUuid, e);
            }
        }
        PlayerTeleportRecord recovered = TeleportStateMachine.recoverAfterJoinOrCrash(
            loaded, playerUuid, currentDimensionId, System.currentTimeMillis()
        );
        teleportRecords.put(playerUuid, recovered);
        saveRecord(recovered);
        return recovered;
    }

    private void saveRecord(PlayerTeleportRecord record) {
        try {
            Path file = PocketHomePaths.returnStateFile(savesRoot, record.getPlayerUuid());
            Files.createDirectories(file.getParent());
            String json = MiniJson.stringify(record.toMap()) + "\n";
            Files.write(file, json.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            PocketHomeMod.LOGGER.error("[PocketHome] Failed to persist teleport record for {}", record.getPlayerUuid(), e);
        }
    }

    /**
     * Gets or dynamically creates/loads the isolated ServerLevel for the given owner UUID.
     */
    public synchronized LoadedPocketWorld getOrCreateWorld(UUID ownerUuid) {
        LoadedPocketWorld existing = loadedWorlds.get(ownerUuid);
        if (existing != null) {
            return existing;
        }
        try {
            PocketHomeConfig cfg = PocketHomeMod.CONFIG_STORE.getActiveConfig();
            Path worldDir = PocketHomePaths.playerWorldDir(savesRoot, ownerUuid);
            Files.createDirectories(worldDir.resolve("data"));
            Path worldStateFile = PocketHomePaths.worldStateFile(savesRoot, ownerUuid);

            PocketHomeWorldState worldState = PocketHomeWorldState.loadOrCreate(
                worldStateFile,
                ownerUuid,
                cfg.getPlatformSize(),
                cfg.getMaxBuildHeight(),
                cfg.getBorderRadiusChunks(),
                System.currentTimeMillis()
            );

            LevelStorageSource storageSource = LevelStorageSource.createDefault(pocketHomeRoot);
            LevelStorageSource.LevelStorageAccess access = storageSource.createAccess(ownerUuid.toString());
            ((PocketHomeStorageMarker) access).pockethome$markAsPocketHomeRoot();

            GameRules rules = createIsolatedGameRules();
            LevelSettings settings = new LevelSettings(
                ownerUuid.toString(),
                GameType.SURVIVAL,
                false,
                Difficulty.NORMAL,
                true,
                rules,
                DataPackConfig.DEFAULT
            );
            WorldGenSettings options = new WorldGenSettings(0L, false, false, new net.minecraft.core.MappedRegistry<>(Registry.LEVEL_STEM_REGISTRY, Lifecycle.stable(), null)); PrimaryLevelData levelData = new PrimaryLevelData(settings, options, Lifecycle.stable());
            levelData.setDayTime(worldState.getSavedDayTime());
            levelData.setGameTime(0L);
            levelData.setInitialized(true);

            // Try to restore saved dayTime/gameTime from existing level.dat if present.
            try {
                Path levelDat = worldDir.resolve("level.dat");
                if (Files.exists(levelDat)) {
                    net.minecraft.nbt.CompoundTag root = readLevelDatCompat(levelDat);
                    if (root.contains("Data")) {
                        net.minecraft.nbt.CompoundTag data = root.getCompound("Data");
                        if (data.contains("DayTime")) {
                            levelData.setDayTime(data.getLong("DayTime"));
                        }
                        if (data.contains("Time")) {
                            levelData.setGameTime(data.getLong("Time"));
                        }
                    }
                }
            } catch (Exception e) {
                PocketHomeMod.LOGGER.warn("[PocketHome] Could not read existing level.dat time for {}; using savedDayTime={}",
                    ownerUuid, worldState.getSavedDayTime(), e);
            }

            Registry<DimensionType> dimTypes = server.registryAccess().registryOrThrow(Registry.DIMENSION_TYPE_REGISTRY);
            Holder<DimensionType> dimTypeHolder = dimTypes.getHolderOrThrow(POCKET_DIM_TYPE_KEY);

            Registry<Biome> biomes = server.registryAccess().registryOrThrow(Registry.BIOME_REGISTRY);
            Holder<Biome> biomeHolder = biomes.getHolderOrThrow(POCKET_BIOME_KEY);

            PocketHomeChunkGenerator generator = new PocketHomeChunkGenerator(biomeHolder);
            ResourceKey<Level> levelKey = levelKeyFor(ownerUuid); MinecraftServerAccessor accessor = (MinecraftServerAccessor) server; ServerLevel serverLevel = new ServerLevel(server, accessor.pockethome$getExecutor(), access, levelData, levelKey, dimTypeHolder, NOOP_PROGRESS, generator, false, 0L, ImmutableList.of(), true);

            // Configure real WorldBorder enclosing the entire platform.
            WorldBorder border = serverLevel.getWorldBorder();
            border.setCenter(0.0, 0.0);
            border.setSize(PlatformGeometry.borderDiameterBlocks(cfg.getBorderRadiusChunks()));
            border.setDamagePerBlock(0.0);
            border.setDamageSafeZone(0.0);
            border.setWarningBlocks(4);
            serverLevel.setDefaultSpawnPos(new BlockPos(0, cfg.getSpawnY(), 0), 0.0F);

            accessor.pockethome$getLevels().put(levelKey, serverLevel);

            LoadedPocketWorld loaded = new LoadedPocketWorld(
                ownerUuid, levelKey, access, levelData, serverLevel, worldDir, worldStateFile, worldState
            );
            loadedWorlds.put(ownerUuid, loaded);

            PocketHomeMod.LOGGER.info(
                "[PocketHome] Loaded isolated personal world {} at {} (dayTime={}, extrasGenerated={}, borderRadius={})",
                levelKey.location(), worldDir, levelData.getDayTime(), worldState.isInitialExtrasGenerated(), cfg.getBorderRadiusChunks()
            );
            return loaded;
        } catch (Exception e) {
            PocketHomeMod.LOGGER.error("[PocketHome] Failed to create/load personal world for UUID {}", ownerUuid, e);
            throw new RuntimeException("Failed to create or load PocketHome world for " + ownerUuid, e);
        }
    }

    private GameRules createIsolatedGameRules() {
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        rules.getRule(GameRules.RULE_MOBGRIEFING).set(false, null);
        rules.getRule(GameRules.RULE_DOFIRETICK).set(false, null);
        rules.getRule(GameRules.RULE_DOINSOMNIA).set(false, null);
        rules.getRule(GameRules.RULE_DAYLIGHT).set(true, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DO_TRADER_SPAWNING).set(false, null);
        rules.getRule(GameRules.RULE_DO_PATROL_SPAWNING).set(false, null);
        rules.getRule(GameRules.RULE_KEEPINVENTORY).set(true, null);
        rules.getRule(GameRules.RULE_FALL_DAMAGE).set(false, null);
        rules.getRule(GameRules.RULE_DROWNING_DAMAGE).set(false, null);
        rules.getRule(GameRules.RULE_FIRE_DAMAGE).set(false, null);
        rules.getRule(GameRules.RULE_FREEZE_DAMAGE).set(false, null);
        return rules;
    }

    /**
     * Restores ONLY the Y=0 square bedrock platform. Never modifies blocks above or below Y=0.
     * On first creation only, places configured extra blocks and permanently marks them generated.
     */
    public void ensurePlatformAndOneTimeExtras(LoadedPocketWorld world) {
        PocketHomeConfig cfg = PocketHomeMod.CONFIG_STORE.getActiveConfig();
        PlatformGeometry geom = cfg.getPlatformGeometry();
        ServerLevel level = world.serverLevel;

        PocketHomeMod.LOGGER.info("[PocketHome] Starting ensurePlatformAndOneTimeExtras for {} (size={})", world.ownerUuid, cfg.getPlatformSize());
        PocketHomeGenerationGuard.runAuthorizedWrite(() -> {
            // 1. Always restore ONLY the bottom Y=0 bedrock platform.
            BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
            int placed = 0;
            for (BlockCoordinate coord : geom.allPlatformBlocks()) {
                BlockPos pos = new BlockPos(coord.getX(), coord.getY(), coord.getZ());
                if (!level.getBlockState(pos).is(Blocks.BEDROCK)) {
                    level.setBlock(pos, bedrock, 3);
                    placed++;
                }
            }
            PocketHomeMod.LOGGER.info("[PocketHome] Restored {} bedrock blocks on Y=0 for {}", placed, world.ownerUuid);

            // 2. Place extra blocks strictly once when creating the world for the first time.
            if (!world.worldState.isInitialExtrasGenerated()) {
                for (ExtraBlockEntry entry : cfg.getExtraBlocks()) {
                    BlockState state = PocketHomeBlockHelper.resolveExtraBlockState(entry);
                    if (state == null) {
                        continue;
                    }
                    int wx = entry.getRelativeX();
                    int wy = PocketHomeConstants.PLATFORM_Y + entry.getHeightAboveBedrock();
                    int wz = entry.getRelativeZ();
                    if (wy > cfg.getMaxBuildHeight()) {
                        PocketHomeMod.LOGGER.warn(
                            "[PocketHome] Skipping extra block '{}' at Y={} above maxBuildHeight={}",
                            entry.getBlockId(), wy, cfg.getMaxBuildHeight()
                        );
                        continue;
                    }
                    level.setBlock(new BlockPos(wx, wy, wz), state, 3);
                }
                world.worldState = world.worldState.markExtrasGenerated().withSavedDayTime(world.levelData.getDayTime());
                try {
                    world.worldState.save(world.worldStateFile);
                } catch (IOException e) {
                    PocketHomeMod.LOGGER.error("[PocketHome] Failed to persist initialExtrasGenerated for {}", world.ownerUuid, e);
                }
                PocketHomeMod.LOGGER.info("[PocketHome] Placed initial extra blocks for {} (one-time only).", world.ownerUuid);
            }
        });
    }

    /**
     * Handles the player's toggle hotkey or GUI button request (server-authoritative).
     */
    public void requestToggle(ServerPlayer player) {
        UUID uuid = player.getUUID();
        String currentDimId = player.level.dimension().location().toString();
        PlayerTeleportRecord record = getOrLoadRecord(uuid, currentDimId);
        TeleportRequestHandler.Action action = TeleportRequestHandler.resolveToggleAction(record, currentDimId);

        switch (action) {
            case IGNORE_IN_PROGRESS -> {
                player.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + PocketHomeMessages.TELEPORT_ALREADY_PENDING_EN), net.minecraft.Util.NIL_UUID);
            }
            case RETURN_TO_SOURCE -> executeReturn(player, "hotkey");
            case ENTER_OWN -> scheduleOrExecute(player, PendingTeleport.Direction.ENTER);
            case DENY_ACCESS -> player.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN), net.minecraft.Util.NIL_UUID);
        }
    }

    /**
     * Admin/test-aware explicit entry check enforcing UUID ownership access control.
     */
    public void requestExplicitEnter(ServerPlayer actor, UUID targetOwnerUuid) {
        boolean isAdmin = actor.hasPermissions(2);
        String currentDimId = actor.level.dimension().location().toString();
        PlayerTeleportRecord record = getOrLoadRecord(actor.getUUID(), currentDimId);
        TeleportRequestHandler.Action action = TeleportRequestHandler.resolveExplicitEnter(
            actor.getUUID(), targetOwnerUuid, isAdmin, record, currentDimId
        );
        if (action == TeleportRequestHandler.Action.DENY_ACCESS) {
            PocketHomeMod.LOGGER.warn("[PocketHome] Denied unauthorized attempt by {} to enter PocketHome of {}",
                actor.getUUID(), targetOwnerUuid);
            actor.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN), net.minecraft.Util.NIL_UUID);
            return;
        }
        if (action == TeleportRequestHandler.Action.RETURN_TO_SOURCE) {
            executeReturn(actor, "explicit_reenter_converted_to_return");
            return;
        }
        if (action == TeleportRequestHandler.Action.ENTER_OWN) {
            executeEnterImmediate(actor, targetOwnerUuid);
        }
    }

    private void scheduleOrExecute(ServerPlayer player, PendingTeleport.Direction direction) {
        int delay = PocketHomeMod.CONFIG_STORE.getActiveConfig().getTeleportDelaySeconds();
        PendingTeleportManager.ScheduleResult res = pendingTeleports.scheduleOrCheck(
            player.getUUID(),
            direction,
            player.getX(),
            player.getY(),
            player.getZ(),
            delay,
            serverTickCounter
        );
        switch (res.getStatus()) {
            case ALREADY_PENDING ->
                player.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + PocketHomeMessages.TELEPORT_ALREADY_PENDING_EN), net.minecraft.Util.NIL_UUID);
            case SCHEDULED -> {
                String msg = direction == PendingTeleport.Direction.ENTER
                    ? String.format(PocketHomeMessages.TELEPORT_WARMUP_ENTER_EN, delay)
                    : String.format(PocketHomeMessages.TELEPORT_WARMUP_RETURN_EN, delay);
                player.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + msg), net.minecraft.Util.NIL_UUID);
            }
            case EXECUTE_NOW -> {
                if (direction == PendingTeleport.Direction.ENTER) {
                    executeEnterImmediate(player, player.getUUID());
                } else {
                    executeReturn(player, "hotkey");
                }
            }
        }
    }

    public void cancelPending(ServerPlayer player, CancelReason reason) {
        CancelReason cancelled = pendingTeleports.cancel(player.getUUID(), reason);
        if (cancelled != null) {
            player.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + cancelled.getDefaultEnglishMessage()), net.minecraft.Util.NIL_UUID);
        }
    }

    public void executeEnterImmediate(ServerPlayer player, UUID targetOwnerUuid) {
        UUID actorUuid = player.getUUID();
        boolean isAdmin = player.hasPermissions(2);
        if (!PocketHomeAccessControl.canAccessWorld(actorUuid, targetOwnerUuid, isAdmin)) {
            player.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN), net.minecraft.Util.NIL_UUID);
            return;
        }
        String currentDimId = player.level.dimension().location().toString();
        if (PocketHomeConstants.isPocketHomeDimensionId(currentDimId)) {
            // Anti-softlock: entering while already inside PocketHome always routes to return.
            executeReturn(player, "reenter_guard");
            return;
        }

        PlayerTeleportRecord current = getOrLoadRecord(actorUuid, currentDimId);
        ReturnPoint rp = new ReturnPoint(
            getCurrentWorldId(),
            currentDimId,
            player.getX(),
            player.getY(),
            player.getZ(),
            player.getYRot(),
            player.getXRot(),
            System.currentTimeMillis()
        );
        String targetDimId = PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor(targetOwnerUuid.toString());
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginEnter(
            current, currentDimId, targetDimId, rp, System.currentTimeMillis()
        );
        if (!begin.isAccepted()) {
            player.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + begin.getMessage()), net.minecraft.Util.NIL_UUID);
            return;
        }
        teleportRecords.put(actorUuid, begin.getRecord());
        saveRecord(begin.getRecord());

        try {
            LoadedPocketWorld world = getOrCreateWorld(targetOwnerUuid);
            ensurePlatformAndOneTimeExtras(world);

            // Inform the client of the dynamic dimension key BEFORE changing dimensions.
            PocketHomeNetworking.sendRegisterDimension(player, world.levelKey.location());

            PocketHomeConfig cfg = PocketHomeMod.CONFIG_STORE.getActiveConfig();
            PlatformGeometry geom = cfg.getPlatformGeometry();
            double spawnX = geom.getCenterEntityX();
            double spawnY = cfg.getSpawnY();
            double spawnZ = geom.getCenterEntityZ();

            player.teleportTo(world.serverLevel, spawnX, spawnY, spawnZ, 0.0F, 0.0F);
            player.fallDistance = 0.0F;
            player.setDeltaMovement(Vec3.ZERO);
            player.hurtMarked = true;
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
            player.connection.send(new ClientboundInitializeBorderPacket(world.serverLevel.getWorldBorder()));
            player.connection.send(new ClientboundSetTimePacket(
                world.serverLevel.getGameTime(),
                world.serverLevel.getDayTime(),
                world.serverLevel.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)
            ));

            TeleportStateMachine.TransitionResult done = TeleportStateMachine.completeEnter(
                begin.getRecord(), System.currentTimeMillis()
            );
            teleportRecords.put(actorUuid, done.getRecord());
            saveRecord(done.getRecord());
            PocketHomeMod.LOGGER.info("[PocketHome] Player {} entered PocketHome {} at ({}, {}, {})",
                actorUuid, world.levelKey.location(), spawnX, spawnY, spawnZ);
        } catch (Exception e) {
            TeleportStateMachine.TransitionResult abort = TeleportStateMachine.abortEnter(
                begin.getRecord(), e.getMessage(), System.currentTimeMillis()
            );
            teleportRecords.put(actorUuid, abort.getRecord());
            saveRecord(abort.getRecord());
            player.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] Failed to enter PocketHome: " + e.getMessage()), net.minecraft.Util.NIL_UUID);
            PocketHomeMod.LOGGER.error("[PocketHome] Enter failed for {}", actorUuid, e);
        }
    }

    /**
     * Unified return path used identically for hotkey return, GUI return, and Y <= -5 void-fall return.
     * Resets fallDistance and vertical velocity WITHOUT granting temporary invulnerability.
     */
    public void executeReturn(ServerPlayer player, String reason) {
        UUID uuid = player.getUUID();
        String currentDimId = player.level.dimension().location().toString();
        PlayerTeleportRecord current = getOrLoadRecord(uuid, currentDimId);

        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginReturn(
            current, currentDimId, System.currentTimeMillis()
        );
        if (!begin.isAccepted()) {
            return;
        }
        teleportRecords.put(uuid, begin.getRecord());
        saveRecord(begin.getRecord());

        try {
            ReturnPoint rp = begin.getRecord().getReturnPoint();
            ServerLevel targetLevel = null;
            double destX;
            double destY;
            double destZ;
            float destYaw;
            float destPitch;
            boolean usedFallback = false;
            String missingDimId = null;

            if (rp != null && !PocketHomeConstants.isPocketHomeDimensionId(rp.getSourceDimensionId())) {
                ResourceLocation srcId = ResourceLocation.tryParse(rp.getSourceDimensionId());
                if (srcId != null) {
                    ResourceKey<Level> srcKey = ResourceKey.create(Registry.DIMENSION_REGISTRY, srcId);
                    targetLevel = server.getLevel(srcKey);
                }
                if (targetLevel == null) {
                    usedFallback = true;
                    missingDimId = rp.getSourceDimensionId();
                }
            } else {
                usedFallback = true;
                missingDimId = rp == null ? "<missing>" : rp.getSourceDimensionId();
            }

            if (usedFallback || targetLevel == null) {
                targetLevel = server.overworld();
                BlockPos spawn = targetLevel.getSharedSpawnPos();
                destX = spawn.getX() + 0.5;
                destY = spawn.getY() + 1.0;
                destZ = spawn.getZ() + 0.5;
                destYaw = 0.0F;
                destPitch = 0.0F;
            } else {
                destX = rp.getX();
                destY = rp.getY();
                destZ = rp.getZ();
                destYaw = rp.getYaw();
                destPitch = rp.getPitch();
            }

            // Reset physical fall state BEFORE and AFTER teleport, without any temporary invulnerability.
            player.fallDistance = 0.0F;
            Vec3 currentMotion = player.getDeltaMovement();
            player.teleportTo(targetLevel, destX, destY, destZ, destYaw, destPitch);
            player.fallDistance = 0.0F;
            player.setDeltaMovement(currentMotion.x, 0.0, currentMotion.z);
            player.hurtMarked = true;
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
            player.connection.send(new ClientboundInitializeBorderPacket(targetLevel.getWorldBorder()));
            player.connection.send(new ClientboundSetTimePacket(
                targetLevel.getGameTime(),
                targetLevel.getDayTime(),
                targetLevel.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)
            ));
            // Explicitly ensure zero temporary PocketHome invulnerability frames.
            player.invulnerableTime = 0;

            TeleportStateMachine.TransitionResult done = TeleportStateMachine.completeReturn(
                begin.getRecord(), System.currentTimeMillis()
            );
            teleportRecords.put(uuid, done.getRecord());
            saveRecord(done.getRecord());

            if (usedFallback) {
                String msg = String.format(PocketHomeMessages.FALLBACK_DIMENSION_MISSING_EN, missingDimId);
                player.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + msg), net.minecraft.Util.NIL_UUID);
                PocketHomeMod.LOGGER.warn("[PocketHome] {}", msg);
            } else {
                PocketHomeMod.LOGGER.info("[PocketHome] Player {} returned via '{}' to {} ({}, {}, {})",
                    uuid, reason, targetLevel.dimension().location(), destX, destY, destZ);
            }
        } catch (Exception e) {
            TeleportStateMachine.TransitionResult abort = TeleportStateMachine.abortReturn(
                begin.getRecord(), e.getMessage(), System.currentTimeMillis()
            );
            teleportRecords.put(uuid, abort.getRecord());
            saveRecord(abort.getRecord());
            PocketHomeMod.LOGGER.error("[PocketHome] Return failed for {}", uuid, e);
        }
    }

    public void onServerTick() {
        serverTickCounter++;

        // 1. Check pending warmup movement cancellation and ready teleports.
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID uuid = player.getUUID();
            CancelReason moved = pendingTeleports.checkMovement(uuid, player.getX(), player.getY(), player.getZ());
            if (moved != null) {
                player.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + moved.getDefaultEnglishMessage()), net.minecraft.Util.NIL_UUID);
            }

            // 2. Inside PocketHome: enforce void fall return at Y <= -5, hunger/sprint safety, border clamp.
            if (isPocketHomeLevel(player.level)) {
                if (player.getY() <= PocketHomeConstants.VOID_FALL_RETURN_Y) {
                    executeReturn(player, "void_fall");
                    continue;
                }
                // Keep owner check enforced continuously against unauthorized dimension moves.
                String dimId = player.level.dimension().location().toString();
                if (!PocketHomeAccessControl.canEnterDimensionId(uuid, dimId, player.hasPermissions(2))) {
                    player.sendMessage(new net.minecraft.network.chat.TextComponent("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN), net.minecraft.Util.NIL_UUID);
                    executeReturn(player, "unauthorized_access_eviction");
                }
            }
        }

        for (PendingTeleport ready : pendingTeleports.drainReady(serverTickCounter)) {
            ServerPlayer player = server.getPlayerList().getPlayer(ready.getPlayerUuid());
            if (player == null) {
                continue;
            }
            if (ready.getDirection() == PendingTeleport.Direction.ENTER) {
                executeEnterImmediate(player, player.getUUID());
            } else {
                executeReturn(player, "warmup_complete");
            }
        }

        // 3. Synchronize each PocketHome world's independent time to players inside it every 20 ticks.
        if (serverTickCounter % 20L == 0L) {
            for (LoadedPocketWorld world : loadedWorlds.values()) {
                ClientboundSetTimePacket pkt = new ClientboundSetTimePacket(
                    world.serverLevel.getGameTime(),
                    world.serverLevel.getDayTime(),
                    world.serverLevel.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)
                );
                for (ServerPlayer p : world.serverLevel.players()) {
                    p.connection.send(pkt);
                }
            }
        }
    }

    public void onPlayerJoin(ServerPlayer player) {
        PocketHomeNetworking.sendConfigSync(player, PocketHomeMod.CONFIG_STORE.getActiveConfig(), PocketHomeMod.CONFIG_STORE.isLocked());

        String dimId = player.level.dimension().location().toString();
        PlayerTeleportRecord rec = getOrLoadRecord(player.getUUID(), dimId);

        if (PocketHomeConstants.isPocketHomeDimensionId(dimId)) {
            if (!PocketHomeAccessControl.canEnterDimensionId(player.getUUID(), dimId, player.hasPermissions(2))) {
                PocketHomeMod.LOGGER.warn("[PocketHome] Evicting unauthorized player {} from {}", player.getUUID(), dimId);
                executeReturn(player, "join_owner_check_failed");
                return;
            }
            String compact = PocketHomeConstants.extractCompactUuidFromDimensionId(dimId);
            if (compact != null) {
                UUID ownerUuid = parseCompactUuid(compact);
                LoadedPocketWorld world = getOrCreateWorld(ownerUuid);
                ensurePlatformAndOneTimeExtras(world);
                PocketHomeNetworking.sendRegisterDimension(player, world.levelKey.location());
                player.connection.send(new ClientboundInitializeBorderPacket(world.serverLevel.getWorldBorder()));
                player.connection.send(new ClientboundSetTimePacket(
                    world.serverLevel.getGameTime(),
                    world.serverLevel.getDayTime(),
                    world.serverLevel.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)
                ));
            }
        } else {
            teleportRecords.put(player.getUUID(), rec);
        }
    }

    public static UUID parseCompactUuid(String compact) {
        String dashed = compact.substring(0, 8) + "-" + compact.substring(8, 12) + "-"
            + compact.substring(12, 16) + "-" + compact.substring(16, 20) + "-" + compact.substring(20, 32);
        return UUID.fromString(dashed);
    }

    public void saveAll() {
        for (LoadedPocketWorld world : loadedWorlds.values()) {
            try {
                world.serverLevel.save(null, true, false);
                world.storageAccess.saveDataTag(server.registryAccess(), world.levelData);
                world.worldState = world.worldState.withSavedDayTime(world.levelData.getDayTime());
                world.worldState.save(world.worldStateFile);
            } catch (Exception e) {
                PocketHomeMod.LOGGER.error("[PocketHome] Failed saving PocketHome world for {}", world.ownerUuid, e);
            }
        }
    }

    public void shutdown() {
        saveAll();
        MinecraftServerAccessor accessor = (MinecraftServerAccessor) server;
        for (LoadedPocketWorld world : loadedWorlds.values()) {
            accessor.pockethome$getLevels().remove(world.levelKey);
            try {
                world.serverLevel.close();
            } catch (Exception e) {
                PocketHomeMod.LOGGER.warn("[PocketHome] Error closing ServerLevel for {}", world.ownerUuid, e);
            }
            try {
                world.storageAccess.close();
            } catch (Exception e) {
                PocketHomeMod.LOGGER.warn("[PocketHome] Error closing LevelStorageAccess for {}", world.ownerUuid, e);
            }
        }
        loadedWorlds.clear();
        teleportRecords.clear();
        pendingTeleports.clear();
    }

    private static net.minecraft.nbt.CompoundTag readLevelDatCompat(Path levelDat) throws Exception {
        return net.minecraft.nbt.NbtIo.readCompressed(levelDat.toFile());
    }
}
