package io.github.ipoleksenko.pockethome.mc1144.ornithe;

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
import io.github.ipoleksenko.pockethome.mc1144.ornithe.mixin.MinecraftServerAccessor;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.state.BlockState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.packet.s2c.play.EntityVelocityS2CPacket;
import net.minecraft.network.packet.s2c.play.WorldTimeS2CPacket;
import net.minecraft.resource.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.living.player.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.world.chunk.ChunkProgressListener;
import net.minecraft.text.LiteralText;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.WorldData;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.dimension.DimensionType;
import net.minecraft.world.gen.WorldGeneratorType;
import net.minecraft.world.storage.AnvilWorldStorage;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PocketHomeLevelManager {
    private static final ChunkProgressListener NOOP_PROGRESS = new ChunkProgressListener() {
        @Override public void m_14812484(ChunkPos pos) {}
        @Override public void m_26959197(ChunkPos pos, ChunkStatus status) {}
        @Override public void m_23012151() {}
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
        public final PocketHomeDimensionType dimType;
        public final AnvilWorldStorage storage;
        public final WorldData levelData;
        public final ServerWorld serverLevel;
        public final Path worldDir;
        public final Path worldStateFile;
        public PocketHomeWorldState worldState;
        LoadedPocketWorld(UUID ownerUuid, PocketHomeDimensionType dimType, AnvilWorldStorage storage, WorldData levelData,
                          ServerWorld serverLevel, Path worldDir, Path worldStateFile, PocketHomeWorldState worldState) {
            this.ownerUuid = ownerUuid; this.dimType = dimType; this.storage = storage; this.levelData = levelData;
            this.serverLevel = serverLevel; this.worldDir = worldDir; this.worldStateFile = worldStateFile; this.worldState = worldState;
        }
    }

    public PocketHomeLevelManager(MinecraftServer server) {
        this.server = server;
        Path worldDir = server.getWorldStorageSource().getFile(server.getWorldName(), "").toPath().toAbsolutePath().normalize();
                this.savesRoot = worldDir;
        this.pocketHomeRoot = PocketHomePaths.pocketHomeRoot(this.savesRoot);
        try { Files.createDirectories(this.pocketHomeRoot); } catch (IOException ignored) {}
    }

    public Path getPocketHomeRoot() { return pocketHomeRoot; }
    public PendingTeleportManager getPendingTeleports() { return pendingTeleports; }
    public Map<UUID, LoadedPocketWorld> getLoadedWorlds() { return loadedWorlds; }

    public static boolean isPocketHomeLevel(World level) {
        return level != null && level.dimension.getType() instanceof PocketHomeDimensionType;
    }

    public static String dimIdOf(World level) {
        DimensionType dt = level.dimension.getType();
        if (dt instanceof PocketHomeDimensionType) {
            return PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor(((PocketHomeDimensionType) dt).ownerUuid.toString());
        }
        Identifier rl = DimensionType.getKey(dt);
        return rl == null ? "minecraft:overworld" : rl.toString();
    }

    public ServerWorld resolveByDimensionType(DimensionType dt) {
        if (dt instanceof PocketHomeDimensionType) {
            LoadedPocketWorld w = getOrCreateWorld(((PocketHomeDimensionType) dt).ownerUuid);
            return w == null ? null : w.serverLevel;
        }
        return null;
    }

    public String getCurrentWorldId() { return server.getWorldName(); }

    public PlayerTeleportRecord getOrLoadRecord(UUID playerUuid, String currentDimId) {
        PlayerTeleportRecord cached = teleportRecords.get(playerUuid);
        if (cached != null) return cached;
        Path file = PocketHomePaths.returnStateFile(savesRoot, playerUuid);
        PlayerTeleportRecord loaded = null;
        if (Files.exists(file)) {
            try { loaded = PlayerTeleportRecord.fromMap(MiniJson.parseObject(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)), playerUuid, System.currentTimeMillis()); } catch (Exception ignored) {}
        }
        PlayerTeleportRecord rec = TeleportStateMachine.recoverAfterJoinOrCrash(loaded, playerUuid, currentDimId, System.currentTimeMillis());
        teleportRecords.put(playerUuid, rec);
        saveRecord(rec);
        return rec;
    }

    private void saveRecord(PlayerTeleportRecord record) {
        try {
            Path file = PocketHomePaths.returnStateFile(savesRoot, record.getPlayerUuid());
            Files.createDirectories(file.getParent());
            Files.write(file, (MiniJson.stringify(record.toMap()) + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {}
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

            AnvilWorldStorage storage = new AnvilWorldStorage(pocketHomeRoot.toFile(), ownerUuid.toString(), server, server.getDataFixerUpper());
            WorldSettings settings = new WorldSettings(0L, GameMode.SURVIVAL, false, false, WorldGeneratorType.FLAT);
            WorldData levelData = new WorldData(settings, ownerUuid.toString());
            levelData.setTimeOfDay(worldState.getSavedDayTime());
            levelData.setTime(0L);
            levelData.setInitialized(true);
            levelData.setDifficulty(Difficulty.NORMAL);

            GameRules rules = levelData.getGameRules();
            rules.get(GameRules.DO_MOB_SPAWNING).set(false, null);
            rules.get(GameRules.MOB_GRIEFING).set(false, null);
            rules.get(GameRules.DO_FIRE_TICK).set(false, null);
            rules.get(GameRules.DO_DAYLIGHT_CYCLE).set(true, null);
            rules.get(GameRules.DO_WEATHER_CYCLE).set(false, null);
            rules.get(GameRules.KEEP_INVENTORY).set(true, null);

            Path levelDat = worldDir.resolve("level.dat");
            if (Files.exists(levelDat)) {
                try (FileInputStream fis = new FileInputStream(levelDat.toFile())) {
                    NbtCompound root = NbtIo.readCompressed(fis);
                    if (root.contains("Data")) {
                        NbtCompound data = root.getCompound("Data");
                        if (data.contains("DayTime")) levelData.setTimeOfDay(data.getLong("DayTime"));
                        if (data.contains("Time")) levelData.setTime(data.getLong("Time"));
                    }
                } catch (Exception ignored) {}
            }

            PocketHomeDimensionType dt = PocketHomeDimensionType.getOrRegister(ownerUuid, PocketHomeDimensionType.computeDimensionId(ownerUuid));
            MinecraftServerAccessor acc = (MinecraftServerAccessor) server;
            ServerWorld serverLevel = new ServerWorld(server, server.getBackgroundExecutor(), storage, levelData, dt, server.getWorld(DimensionType.OVERWORLD).getProfiler(), NOOP_PROGRESS);
            WorldBorder border = serverLevel.getWorldBorder();
            border.setCenter(0.0, 0.0);
            border.setSize(PlatformGeometry.borderDiameterBlocks(cfg.getBorderRadiusChunks()));
            border.setDamagePerBlock(0.0);
            border.setSafeZone(4);
            levelData.setSpawnPoint(new BlockPos(0, cfg.getSpawnY(), 0));
            acc.pockethome$getWorlds().put(dt, serverLevel);

            LoadedPocketWorld loaded = new LoadedPocketWorld(ownerUuid, dt, storage, levelData, serverLevel, worldDir, worldStateFile, worldState);
            loadedWorlds.put(ownerUuid, loaded);
            return loaded;
        } catch (Exception e) {
            throw new RuntimeException("Failed creating PocketHome world for " + ownerUuid, e);
        }
    }

    public void ensurePlatformAndOneTimeExtras(LoadedPocketWorld world) {
        PocketHomeConfig cfg = PocketHomeMod.CONFIG_STORE.getActiveConfig();
        PlatformGeometry geom = cfg.getPlatformGeometry();
        ServerWorld level = world.serverLevel;
        BlockState bedrock = Blocks.BEDROCK.defaultState();
        for (BlockCoordinate c : geom.allPlatformBlocks()) {
            BlockPos pos = new BlockPos(c.getX(), c.getY(), c.getZ());
            if (level.getBlockState(pos).getBlock() != Blocks.BEDROCK) level.setBlockState(pos, bedrock, 3);
        }
        if (!world.worldState.isInitialExtrasGenerated()) {
            for (ExtraBlockEntry entry : cfg.getExtraBlocks()) {
                Optional<Block> opt = Registry.BLOCK.getOrEmpty(new Identifier(entry.getBlockId()));
                if (!opt.isPresent() || (opt.get() == Blocks.AIR && !"minecraft:air".equals(entry.getBlockId()))) continue;
                int wy = PocketHomeConstants.PLATFORM_Y + entry.getHeightAboveBedrock();
                if (wy <= cfg.getMaxBuildHeight()) level.setBlockState(new BlockPos(entry.getRelativeX(), wy, entry.getRelativeZ()), opt.get().defaultState(), 3);
            }
            world.worldState = world.worldState.markExtrasGenerated().withSavedDayTime(world.levelData.getTimeOfDay());
            try { world.worldState.save(world.worldStateFile); } catch (IOException ignored) {}
        }
    }

    public void requestToggle(ServerPlayerEntity player) {
        String currentDim = dimIdOf(player.getServerWorld());
        PlayerTeleportRecord rec = getOrLoadRecord(player.getUuid(), currentDim);
        TeleportRequestHandler.Action act = TeleportRequestHandler.resolveToggleAction(rec, currentDim);
        if (act == TeleportRequestHandler.Action.IGNORE_IN_PROGRESS) {
            player.sendMessage(new LiteralText("[PocketHome] " + PocketHomeMessages.TELEPORT_ALREADY_PENDING_EN));
        } else if (act == TeleportRequestHandler.Action.RETURN_TO_SOURCE) {
            executeReturn(player, "hotkey");
        } else if (act == TeleportRequestHandler.Action.ENTER_OWN) {
            scheduleOrExecute(player, PendingTeleport.Direction.ENTER);
        } else {
            player.sendMessage(new LiteralText("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN));
        }
    }

    private void scheduleOrExecute(ServerPlayerEntity player, PendingTeleport.Direction dir) {
        if (dir == PendingTeleport.Direction.RETURN) { executeReturn(player, "hotkey"); return; }
        int delay = PocketHomeMod.CONFIG_STORE.getActiveConfig().getTeleportDelaySeconds();
        PendingTeleportManager.ScheduleResult res = pendingTeleports.scheduleOrCheck(
            player.getUuid(), dir, player.x, player.y, player.z, delay, serverTickCounter
        );
        if (res.getStatus() == PendingTeleportManager.ScheduleStatus.ALREADY_PENDING) {
            player.sendMessage(new LiteralText("[PocketHome] " + PocketHomeMessages.TELEPORT_ALREADY_PENDING_EN));
        } else if (res.getStatus() == PendingTeleportManager.ScheduleStatus.SCHEDULED) {
            player.sendMessage(new LiteralText("[PocketHome] " + String.format(PocketHomeMessages.TELEPORT_WARMUP_ENTER_EN, delay)));
        } else {
            executeEnterImmediate(player, player.getUuid());
        }
    }

    public void cancelPending(ServerPlayerEntity player, CancelReason reason) {
        CancelReason cancelled = pendingTeleports.cancel(player.getUuid(), reason);
        if (cancelled != null) player.sendMessage(new LiteralText("[PocketHome] " + cancelled.getDefaultEnglishMessage()));
    }

    public void executeEnterImmediate(ServerPlayerEntity player, UUID targetOwnerUuid) {
        if (!PocketHomeAccessControl.canAccessWorld(player.getUuid(), targetOwnerUuid, player.hasPermissions(2))) {
            player.sendMessage(new LiteralText("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN));
            return;
        }
        String currentDim = dimIdOf(player.getServerWorld());
        if (PocketHomeConstants.isPocketHomeDimensionId(currentDim)) { executeReturn(player, "reenter_guard"); return; }
        PlayerTeleportRecord current = getOrLoadRecord(player.getUuid(), currentDim);
        ReturnPoint rp = new ReturnPoint(getCurrentWorldId(), currentDim, player.x, player.y, player.z, player.yaw, player.pitch, System.currentTimeMillis());
        String targetDim = PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor(targetOwnerUuid.toString());
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginEnter(current, currentDim, targetDim, rp, System.currentTimeMillis());
        if (!begin.isAccepted()) return;
        teleportRecords.put(player.getUuid(), begin.getRecord()); saveRecord(begin.getRecord());
        try {
            LoadedPocketWorld world = getOrCreateWorld(targetOwnerUuid);
            ensurePlatformAndOneTimeExtras(world);
            PocketHomeConfig cfg = PocketHomeMod.CONFIG_STORE.getActiveConfig();
            PlatformGeometry geom = cfg.getPlatformGeometry();
            player.teleport(world.serverLevel, geom.getCenterEntityX(), cfg.getSpawnY(), geom.getCenterEntityZ(), 0.0F, 0.0F);
            player.fallDistance = 0.0F;
            player.m_28162558(Vec3d.ZERO);
            player.damaged = true;
            player.networkHandler.sendPacket(new EntityVelocityS2CPacket(player));
            player.networkHandler.sendPacket(new WorldTimeS2CPacket(world.serverLevel.getTime(), world.serverLevel.getTimeOfDay(), world.serverLevel.getGameRules().getBoolean(GameRules.DO_DAYLIGHT_CYCLE)));
            TeleportStateMachine.TransitionResult done = TeleportStateMachine.completeEnter(begin.getRecord(), System.currentTimeMillis());
            teleportRecords.put(player.getUuid(), done.getRecord()); saveRecord(done.getRecord());
        } catch (Exception e) {
            teleportRecords.put(player.getUuid(), TeleportStateMachine.abortEnter(begin.getRecord(), e.getMessage(), System.currentTimeMillis()).getRecord());
        }
    }

    public void executeReturn(ServerPlayerEntity player, String reason) {
        String currentDim = dimIdOf(player.getServerWorld());
        PlayerTeleportRecord current = getOrLoadRecord(player.getUuid(), currentDim);
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginReturn(current, currentDim, System.currentTimeMillis());
        if (!begin.isAccepted()) return;
        teleportRecords.put(player.getUuid(), begin.getRecord()); saveRecord(begin.getRecord());
        try {
            ReturnPoint rp = begin.getRecord().getReturnPoint();
            ServerWorld target = null;
            boolean usedFallback = false;
            String missingDim = null;
            if (rp != null && !PocketHomeConstants.isPocketHomeDimensionId(rp.getSourceDimensionId())) {
                Identifier rl = Identifier.parse(rp.getSourceDimensionId());
                if (rl != null) {
                    DimensionType dt = DimensionType.byKey(rl);
                    if (dt != null) target = server.getWorld(dt);
                }
                if (target == null) { usedFallback = true; missingDim = rp.getSourceDimensionId(); }
            } else { usedFallback = true; missingDim = rp == null ? "<missing>" : rp.getSourceDimensionId(); }
            double dx, dy, dz; float yaw, pitch;
            if (usedFallback || target == null) {
                target = server.getWorld(DimensionType.OVERWORLD);
                BlockPos sp = target.getSpawnPoint();
                dx = sp.getX() + 0.5; dy = sp.getY() + 1.0; dz = sp.getZ() + 0.5; yaw = 0.0F; pitch = 0.0F;
            } else {
                dx = rp.getX(); dy = rp.getY(); dz = rp.getZ(); yaw = rp.getYaw(); pitch = rp.getPitch();
            }
            player.fallDistance = 0.0F;
            double vx = player.m_94091929().x, vz = player.m_94091929().z;
            player.teleport(target, dx, dy, dz, yaw, pitch);
            player.fallDistance = 0.0F;
            player.m_28162558(new Vec3d(vx, 0.0, vz));
            player.damaged = true;
            player.networkHandler.sendPacket(new EntityVelocityS2CPacket(player));
            player.networkHandler.sendPacket(new WorldTimeS2CPacket(target.getTime(), target.getTimeOfDay(), target.getGameRules().getBoolean(GameRules.DO_DAYLIGHT_CYCLE)));
            player.invulnerableTimer = 0;

            TeleportStateMachine.TransitionResult done = TeleportStateMachine.completeReturn(begin.getRecord(), System.currentTimeMillis());
            teleportRecords.put(player.getUuid(), done.getRecord()); saveRecord(done.getRecord());
            if (usedFallback) player.sendMessage(new LiteralText("[PocketHome] " + String.format(PocketHomeMessages.FALLBACK_DIMENSION_MISSING_EN, missingDim)));
        } catch (Exception e) {
            teleportRecords.put(player.getUuid(), TeleportStateMachine.abortReturn(begin.getRecord(), e.getMessage(), System.currentTimeMillis()).getRecord());
        }
    }

    public void onServerTick() {
        serverTickCounter++;
        for (ServerPlayerEntity player : server.getPlayerManager().getAll()) {
            CancelReason moved = pendingTeleports.checkMovement(player.getUuid(), player.x, player.y, player.z);
            if (moved != null) player.sendMessage(new LiteralText("[PocketHome] " + moved.getDefaultEnglishMessage()));
            if (isPocketHomeLevel(player.getServerWorld()) && player.y <= PocketHomeConstants.VOID_FALL_RETURN_Y) {
                executeReturn(player, "void_fall");
            }
        }
        for (PendingTeleport ready : pendingTeleports.drainReady(serverTickCounter)) {
            ServerPlayerEntity player = server.getPlayerManager().get(ready.getPlayerUuid());
            if (player != null) executeEnterImmediate(player, player.getUuid());
        }
    }

    public void saveAll() {
        for (LoadedPocketWorld w : loadedWorlds.values()) {
            try {
                w.serverLevel.save(null, true, false);
                w.storage.saveData(w.levelData);
                w.worldState = w.worldState.withSavedDayTime(w.levelData.getTimeOfDay());
                w.worldState.save(w.worldStateFile);
            } catch (Exception ignored) {}
        }
    }

    public void shutdown() {
        saveAll();
        MinecraftServerAccessor acc = (MinecraftServerAccessor) server;
        for (LoadedPocketWorld w : loadedWorlds.values()) {
            acc.pockethome$getWorlds().remove(w.dimType);
            try { w.serverLevel.close(); } catch (Exception ignored) {}
        }
        loadedWorlds.clear();
        teleportRecords.clear();
        pendingTeleports.clear();
    }
}
