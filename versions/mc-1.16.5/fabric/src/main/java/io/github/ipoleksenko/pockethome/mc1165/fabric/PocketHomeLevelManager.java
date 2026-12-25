package io.github.ipoleksenko.pockethome.mc1165.fabric;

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
import io.github.ipoleksenko.pockethome.core.state.TeleportStateMachine;
import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.core.teleport.PendingTeleport;
import io.github.ipoleksenko.pockethome.core.teleport.PendingTeleportManager;
import io.github.ipoleksenko.pockethome.core.teleport.TeleportRequestHandler;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import io.github.ipoleksenko.pockethome.core.util.MiniJson;
import io.github.ipoleksenko.pockethome.mc1165.fabric.mixin.MinecraftServerAccessor;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.protocol.game.ClientboundSetBorderPacket;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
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
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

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
        @Override public void onStatusChange(ChunkPos pos, ChunkStatus status) {}
        @Override public void stop() {}
    };

    private final MinecraftServer server;
    private final Path savesRoot;
    private final Path pocketHomeRoot;
    private final Map<UUID, LoadedPocketWorld> loadedWorlds = new ConcurrentHashMap<UUID, LoadedPocketWorld>();
    private final Map<UUID, PlayerTeleportRecord> teleportRecords = new ConcurrentHashMap<UUID, PlayerTeleportRecord>();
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

        LoadedPocketWorld(UUID ownerUuid, ResourceKey<Level> levelKey, LevelStorageSource.LevelStorageAccess storageAccess,
                          PrimaryLevelData levelData, ServerLevel serverLevel, Path worldDir, Path worldStateFile,
                          PocketHomeWorldState worldState) {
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
            PocketHomeMod.LOGGER.error("[PocketHome] Failed creating root directory {}", this.pocketHomeRoot, e);
        }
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
            new ResourceLocation(PocketHomeConstants.MOD_ID, PocketHomeConstants.dimensionPathFor(ownerUuid.toString()))
        );
    }

    public static boolean isPocketHomeLevel(Level level) {
        return level != null && PocketHomeConstants.isPocketHomeDimensionId(level.dimension().location().toString());
    }

    public String getCurrentWorldId() {
        return server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();
    }

    public PlayerTeleportRecord getOrLoadRecord(UUID playerUuid, String currentDimId) {
        PlayerTeleportRecord cached = teleportRecords.get(playerUuid);
        if (cached != null) return cached;
        Path file = PocketHomePaths.returnStateFile(savesRoot, playerUuid);
        PlayerTeleportRecord loaded = null;
        if (Files.exists(file)) {
            try {
                Map<String, Object> map = MiniJson.parseObject(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
                loaded = PlayerTeleportRecord.fromMap(map, playerUuid, System.currentTimeMillis());
            } catch (Exception e) {
                PocketHomeMod.LOGGER.warn("[PocketHome] Failed reading return state for {}: {}", playerUuid, e.getMessage());
            }
        }
        PlayerTeleportRecord recovered = TeleportStateMachine.recoverAfterJoinOrCrash(loaded, playerUuid, currentDimId, System.currentTimeMillis());
        teleportRecords.put(playerUuid, recovered);
        saveRecord(recovered);
        return recovered;
    }

    private void saveRecord(PlayerTeleportRecord record) {
        try {
            Path file = PocketHomePaths.returnStateFile(savesRoot, record.getPlayerUuid());
            Files.createDirectories(file.getParent());
            Files.write(file, (MiniJson.stringify(record.toMap()) + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            PocketHomeMod.LOGGER.error("[PocketHome] Failed persisting teleport record for {}", record.getPlayerUuid(), e);
        }
    }

    public synchronized LoadedPocketWorld getOrCreateWorld(UUID ownerUuid) {
        LoadedPocketWorld existing = loadedWorlds.get(ownerUuid);
        if (existing != null) return existing;
        try {
            PocketHomeConfig cfg = PocketHomeMod.CONFIG_STORE.getActiveConfig();
            Path worldDir = PocketHomePaths.playerWorldDir(savesRoot, ownerUuid);
            Files.createDirectories(worldDir.resolve("data"));
            Path worldStateFile = PocketHomePaths.worldStateFile(savesRoot, ownerUuid);
            PocketHomeWorldState worldState = PocketHomeWorldState.loadOrCreate(
                worldStateFile, ownerUuid, cfg.getPlatformSize(), cfg.getMaxBuildHeight(), cfg.getBorderRadiusChunks(), System.currentTimeMillis()
            );

            LevelStorageSource storageSource = new LevelStorageSource(pocketHomeRoot, pocketHomeRoot, server.getFixerUpper());
            LevelStorageSource.LevelStorageAccess access = storageSource.createAccess(ownerUuid.toString());
            ((PocketHomeStorageMarker) access).pockethome$markAsPocketHomeRoot();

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

            LevelSettings settings = new LevelSettings(ownerUuid.toString(), GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, DataPackConfig.DEFAULT);
            Registry<DimensionType> dimTypes = server.registryAccess().registryOrThrow(Registry.DIMENSION_TYPE_REGISTRY);
            Registry<Biome> biomes = server.registryAccess().registryOrThrow(Registry.BIOME_REGISTRY);
            Registry<NoiseGeneratorSettings> noiseSettings = server.registryAccess().registryOrThrow(Registry.NOISE_GENERATOR_SETTINGS_REGISTRY);
            WorldGenSettings wgs = WorldGenSettings.makeDefault(dimTypes, biomes, noiseSettings);
            PrimaryLevelData levelData = new PrimaryLevelData(settings, wgs, Lifecycle.stable());
            levelData.setDayTime(worldState.getSavedDayTime());
            levelData.setGameTime(0L);
            levelData.setInitialized(true);

            Path levelDat = worldDir.resolve("level.dat");
            if (Files.exists(levelDat)) {
                try {
                    CompoundTag root = NbtIo.readCompressed(levelDat.toFile());
                    if (root.contains("Data")) {
                        CompoundTag data = root.getCompound("Data");
                        if (data.contains("DayTime")) levelData.setDayTime(data.getLong("DayTime"));
                        if (data.contains("Time")) levelData.setGameTime(data.getLong("Time"));
                    }
                } catch (Exception ignored) {}
            }

            DimensionType dimType = dimTypes.getOrThrow(POCKET_DIM_TYPE_KEY);
            Biome pocketBiome = biomes.getOrThrow(POCKET_BIOME_KEY);
            PocketHomeChunkGenerator generator = new PocketHomeChunkGenerator(() -> pocketBiome);
            ResourceKey<Level> levelKey = levelKeyFor(ownerUuid);

            MinecraftServerAccessor accessor = (MinecraftServerAccessor) server;
            ServerLevel serverLevel = new ServerLevel(
                server,
                accessor.pockethome$getExecutor(),
                access,
                levelData,
                levelKey,
                dimType,
                NOOP_PROGRESS,
                generator,
                false,
                0L,
                ImmutableList.of(),
                true
            );

            WorldBorder border = serverLevel.getWorldBorder();
            border.setCenter(0.0, 0.0);
            border.setSize(PlatformGeometry.borderDiameterBlocks(cfg.getBorderRadiusChunks()));
            border.setDamagePerBlock(0.0);
            border.setWarningBlocks(4);
            serverLevel.setDefaultSpawnPos(new BlockPos(0, cfg.getSpawnY(), 0), 0.0F);
            accessor.pockethome$getLevels().put(levelKey, serverLevel);

            LoadedPocketWorld loaded = new LoadedPocketWorld(ownerUuid, levelKey, access, levelData, serverLevel, worldDir, worldStateFile, worldState);
            loadedWorlds.put(ownerUuid, loaded);
            PocketHomeMod.LOGGER.info("[PocketHome] Loaded isolated personal world {} at {} (dayTime={})", levelKey.location(), worldDir, levelData.getDayTime());
            return loaded;
        } catch (Exception e) {
            PocketHomeMod.LOGGER.error("[PocketHome] Failed creating/loading PocketHome for {}", ownerUuid, e);
            throw new RuntimeException("Failed creating PocketHome world for " + ownerUuid, e);
        }
    }

    public void ensurePlatformAndOneTimeExtras(LoadedPocketWorld world) {
        PocketHomeConfig cfg = PocketHomeMod.CONFIG_STORE.getActiveConfig();
        PlatformGeometry geom = cfg.getPlatformGeometry();
        ServerLevel level = world.serverLevel;
        BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
        for (BlockCoordinate c : geom.allPlatformBlocks()) {
            BlockPos pos = new BlockPos(c.getX(), c.getY(), c.getZ());
            if (!level.getBlockState(pos).is(Blocks.BEDROCK)) {
                level.setBlock(pos, bedrock, 3);
            }
        }
        if (!world.worldState.isInitialExtrasGenerated()) {
            for (ExtraBlockEntry entry : cfg.getExtraBlocks()) {
                Optional<Block> opt = Registry.BLOCK.getOptional(new ResourceLocation(entry.getBlockId()));
                if (!opt.isPresent() || (opt.get() == Blocks.AIR && !"minecraft:air".equals(entry.getBlockId()))) {
                    PocketHomeMod.LOGGER.warn("[PocketHome] Extra block '{}' missing; skipping safely.", entry.getBlockId());
                    continue;
                }
                int wy = PocketHomeConstants.PLATFORM_Y + entry.getHeightAboveBedrock();
                if (wy <= cfg.getMaxBuildHeight()) {
                    level.setBlock(new BlockPos(entry.getRelativeX(), wy, entry.getRelativeZ()), opt.get().defaultBlockState(), 3);
                }
            }
            world.worldState = world.worldState.markExtrasGenerated().withSavedDayTime(world.levelData.getDayTime());
            try { world.worldState.save(world.worldStateFile); } catch (IOException ignored) {}
        }
    }

    public void requestToggle(ServerPlayer player) {
        String currentDim = player.getLevel().dimension().location().toString();
        PlayerTeleportRecord rec = getOrLoadRecord(player.getUUID(), currentDim);
        TeleportRequestHandler.Action act = TeleportRequestHandler.resolveToggleAction(rec, currentDim);
        if (act == TeleportRequestHandler.Action.IGNORE_IN_PROGRESS) {
            player.sendMessage(new TextComponent("[PocketHome] " + PocketHomeMessages.TELEPORT_ALREADY_PENDING_EN), player.getUUID());
        } else if (act == TeleportRequestHandler.Action.RETURN_TO_SOURCE) {
            scheduleOrExecute(player, PendingTeleport.Direction.RETURN);
        } else if (act == TeleportRequestHandler.Action.ENTER_OWN) {
            scheduleOrExecute(player, PendingTeleport.Direction.ENTER);
        }
    }

    private void scheduleOrExecute(ServerPlayer player, PendingTeleport.Direction dir) {
        if (dir == PendingTeleport.Direction.RETURN) {
            executeReturn(player, "hotkey");
            return;
        }
        int delay = PocketHomeMod.CONFIG_STORE.getActiveConfig().getTeleportDelaySeconds();
        PendingTeleportManager.ScheduleResult res = pendingTeleports.scheduleOrCheck(
            player.getUUID(), dir, player.getX(), player.getY(), player.getZ(), delay, serverTickCounter
        );
        if (res.getStatus() == PendingTeleportManager.ScheduleStatus.EXECUTE_NOW) {
            executeEnterImmediate(player, player.getUUID());
        } else if (res.getStatus() == PendingTeleportManager.ScheduleStatus.SCHEDULED) {
            player.sendMessage(new TextComponent("[PocketHome] " + String.format(PocketHomeMessages.TELEPORT_WARMUP_ENTER_EN, delay)), player.getUUID());
        }
    }

    public void cancelPending(ServerPlayer player, CancelReason reason) {
        CancelReason c = pendingTeleports.cancel(player.getUUID(), reason);
        if (c != null) player.sendMessage(new TextComponent("[PocketHome] " + c.getDefaultEnglishMessage()), player.getUUID());
    }

    public void executeEnterImmediate(ServerPlayer player, UUID targetOwnerUuid) {
        UUID actor = player.getUUID();
        if (!PocketHomeAccessControl.canAccessWorld(actor, targetOwnerUuid, player.hasPermissions(2))) {
            player.sendMessage(new TextComponent("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN), actor);
            return;
        }
        String currentDim = player.getLevel().dimension().location().toString();
        if (PocketHomeConstants.isPocketHomeDimensionId(currentDim)) {
            executeReturn(player, "reenter_guard");
            return;
        }
        ReturnPoint rp = new ReturnPoint(getCurrentWorldId(), currentDim, player.getX(), player.getY(), player.getZ(), player.yRot, player.xRot, System.currentTimeMillis());
        String targetDim = PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor(targetOwnerUuid.toString());
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginEnter(getOrLoadRecord(actor, currentDim), currentDim, targetDim, rp, System.currentTimeMillis());
        if (!begin.isAccepted()) return;
        teleportRecords.put(actor, begin.getRecord());
        saveRecord(begin.getRecord());

        try {
            LoadedPocketWorld world = getOrCreateWorld(targetOwnerUuid);
            ensurePlatformAndOneTimeExtras(world);
            sendRegisterDimension(player, world.levelKey.location());
            PocketHomeConfig cfg = PocketHomeMod.CONFIG_STORE.getActiveConfig();
            PlatformGeometry geom = cfg.getPlatformGeometry();
            player.teleportTo(world.serverLevel, geom.getCenterEntityX(), cfg.getSpawnY(), geom.getCenterEntityZ(), 0.0F, 0.0F);
            player.fallDistance = 0.0F;
            player.setDeltaMovement(Vec3.ZERO);
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
            player.connection.send(new ClientboundSetBorderPacket(world.serverLevel.getWorldBorder(), ClientboundSetBorderPacket.Type.INITIALIZE));
            player.connection.send(new ClientboundSetTimePacket(world.serverLevel.getGameTime(), world.serverLevel.getDayTime(), world.serverLevel.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)));
            TeleportStateMachine.TransitionResult done = TeleportStateMachine.completeEnter(begin.getRecord(), System.currentTimeMillis());
            teleportRecords.put(actor, done.getRecord());
            saveRecord(done.getRecord());
        } catch (Exception e) {
            teleportRecords.put(actor, TeleportStateMachine.abortEnter(begin.getRecord(), e.getMessage(), System.currentTimeMillis()).getRecord());
            PocketHomeMod.LOGGER.error("[PocketHome] Enter failed for {}", actor, e);
        }
    }

    public void executeReturn(ServerPlayer player, String reason) {
        UUID uuid = player.getUUID();
        String currentDim = player.getLevel().dimension().location().toString();
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginReturn(getOrLoadRecord(uuid, currentDim), currentDim, System.currentTimeMillis());
        if (!begin.isAccepted()) return;
        ReturnPoint rp = begin.getRecord().getReturnPoint();
        ServerLevel target = null;
        boolean fallback = true;
        if (rp != null && !PocketHomeConstants.isPocketHomeDimensionId(rp.getSourceDimensionId())) {
            ResourceLocation src = ResourceLocation.tryParse(rp.getSourceDimensionId());
            if (src != null) {
                target = server.getLevel(ResourceKey.create(Registry.DIMENSION_REGISTRY, src));
                if (target != null) fallback = false;
            }
        }
        if (fallback || target == null) target = server.overworld();
        BlockPos sp = target.getSharedSpawnPos();
        double dx = fallback ? sp.getX() + 0.5 : rp.getX();
        double dy = fallback ? sp.getY() + 1.0 : rp.getY();
        double dz = fallback ? sp.getZ() + 0.5 : rp.getZ();
        float yaw = fallback ? 0.0F : rp.getYaw();
        float pitch = fallback ? 0.0F : rp.getPitch();

        player.fallDistance = 0.0F;
        player.teleportTo(target, dx, dy, dz, yaw, pitch);
        player.fallDistance = 0.0F;
        player.setDeltaMovement(player.getDeltaMovement().x, 0.0, player.getDeltaMovement().z);
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
        player.connection.send(new ClientboundSetBorderPacket(target.getWorldBorder(), ClientboundSetBorderPacket.Type.INITIALIZE));
        player.connection.send(new ClientboundSetTimePacket(target.getGameTime(), target.getDayTime(), target.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)));
        player.invulnerableTime = 0;

        TeleportStateMachine.TransitionResult done = TeleportStateMachine.completeReturn(begin.getRecord(), System.currentTimeMillis());
        teleportRecords.put(uuid, done.getRecord());
        saveRecord(done.getRecord());
        if (fallback) {
            player.sendMessage(new TextComponent("[PocketHome] " + String.format(PocketHomeMessages.FALLBACK_DIMENSION_MISSING_EN, rp == null ? "<missing>" : rp.getSourceDimensionId())), uuid);
        }
    }

    private void sendRegisterDimension(ServerPlayer player, ResourceLocation dimId) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeResourceLocation(dimId);
        ServerPlayNetworking.send(player, PocketHomeMod.REGISTER_DIM_ID, buf);
    }

    public void onServerTick() {
        serverTickCounter++;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            CancelReason moved = pendingTeleports.checkMovement(p.getUUID(), p.getX(), p.getY(), p.getZ());
            if (moved != null) p.sendMessage(new TextComponent("[PocketHome] " + moved.getDefaultEnglishMessage()), p.getUUID());
            if (isPocketHomeLevel(p.getLevel()) && p.getY() <= PocketHomeConstants.VOID_FALL_RETURN_Y) {
                executeReturn(p, "void_fall");
            }
        }
        for (PendingTeleport ready : pendingTeleports.drainReady(serverTickCounter)) {
            ServerPlayer p = server.getPlayerList().getPlayer(ready.getPlayerUuid());
            if (p != null) {
                if (ready.getDirection() == PendingTeleport.Direction.ENTER) executeEnterImmediate(p, p.getUUID());
                else executeReturn(p, "warmup_complete");
            }
        }
        if (serverTickCounter % 20L == 0L) {
            for (LoadedPocketWorld w : loadedWorlds.values()) {
                ClientboundSetTimePacket pkt = new ClientboundSetTimePacket(w.serverLevel.getGameTime(), w.serverLevel.getDayTime(), w.serverLevel.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT));
                for (ServerPlayer p : w.serverLevel.players()) p.connection.send(pkt);
            }
        }
    }

    public static UUID parseCompactUuid(String compact) {
        return UUID.fromString(compact.substring(0, 8) + "-" + compact.substring(8, 12) + "-"
            + compact.substring(12, 16) + "-" + compact.substring(16, 20) + "-" + compact.substring(20, 32));
    }

    public void saveAll() {
        for (LoadedPocketWorld w : loadedWorlds.values()) {
            try {
                w.serverLevel.save(null, true, false);
                w.storageAccess.saveDataTag(server.registryAccess(), w.levelData);
                w.worldState = w.worldState.withSavedDayTime(w.levelData.getDayTime());
                w.worldState.save(w.worldStateFile);
            } catch (Exception e) {
                PocketHomeMod.LOGGER.error("[PocketHome] Failed saving {}", w.ownerUuid, e);
            }
        }
    }

    public void shutdown() {
        saveAll();
        MinecraftServerAccessor accessor = (MinecraftServerAccessor) server;
        for (LoadedPocketWorld w : loadedWorlds.values()) {
            accessor.pockethome$getLevels().remove(w.levelKey);
            try { w.serverLevel.close(); } catch (Exception ignored) {}
            try { w.storageAccess.close(); } catch (Exception ignored) {}
        }
        loadedWorlds.clear();
        teleportRecords.clear();
        pendingTeleports.clear();
    }
}
