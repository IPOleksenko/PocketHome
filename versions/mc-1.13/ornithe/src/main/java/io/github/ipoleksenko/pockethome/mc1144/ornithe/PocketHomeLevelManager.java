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
import net.minecraft.text.LiteralText;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.WorldData;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.dimension.DimensionType;
import net.minecraft.world.gen.WorldGeneratorType;
import net.minecraft.world.storage.AnvilWorldStorage;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PocketHomeLevelManager {
    public static final int DIM_ID_BASE = 1000;
    private static final ThreadLocal<Integer> PENDING_DIM_CREATE = new ThreadLocal<>();

    private final MinecraftServer server;
    private final Path savesRoot;
    private final Path pocketHomeRoot;
    private final Map<UUID, LoadedPocketWorld> loadedWorlds = new ConcurrentHashMap<>();
    private final Map<Integer, LoadedPocketWorld> worldsByDimId = new ConcurrentHashMap<>();
    private final Map<Integer, UUID> dimToUuid = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> uuidToDim = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerTeleportRecord> teleportRecords = new ConcurrentHashMap<>();
    private final PendingTeleportManager pendingTeleports = new PendingTeleportManager();
    private int nextDimId = DIM_ID_BASE;
    private long serverTickCounter = 0L;

    public static final class LoadedPocketWorld {
        public final UUID ownerUuid;
        public final int dimId;
        public final AnvilWorldStorage storage;
        public final WorldData levelData;
        public final ServerWorld serverLevel;
        public final Path worldDir;
        public final Path worldStateFile;
        public PocketHomeWorldState worldState;
        LoadedPocketWorld(UUID ownerUuid, int dimId, AnvilWorldStorage storage, WorldData levelData,
                          ServerWorld serverLevel, Path worldDir, Path worldStateFile, PocketHomeWorldState worldState) {
            this.ownerUuid = ownerUuid; this.dimId = dimId; this.storage = storage; this.levelData = levelData;
            this.serverLevel = serverLevel; this.worldDir = worldDir; this.worldStateFile = worldStateFile; this.worldState = worldState;
        }
    }

    public static void markPendingDimCreate(int dimId) { PENDING_DIM_CREATE.set(dimId); }
    public static Integer consumePendingDimCreate() {
        Integer id = PENDING_DIM_CREATE.get();
        PENDING_DIM_CREATE.remove();
        return id;
    }

    public static boolean isPocketHomeDimId(int dimId) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        return dimId >= DIM_ID_BASE || (mgr != null && mgr.dimToUuid.containsKey(dimId));
    }

    public PocketHomeLevelManager(MinecraftServer server) {
        this.server = server;
        Path worldDir = server.getWorldStorageSource().getFile(server.getWorldSaveName(), "").toPath().toAbsolutePath().normalize();
                this.savesRoot = worldDir;
        this.pocketHomeRoot = PocketHomePaths.pocketHomeRoot(this.savesRoot);
        try { Files.createDirectories(this.pocketHomeRoot); } catch (IOException ignored) {}
    }

    public Path getPocketHomeRoot() { return pocketHomeRoot; }
    public PendingTeleportManager getPendingTeleports() { return pendingTeleports; }
    public Map<UUID, LoadedPocketWorld> getLoadedWorlds() { return loadedWorlds; }

    public static boolean isPocketHomeLevel(World level) {
        return level != null && level.dimension instanceof PocketHomeDimension;
    }

    public static String dimIdOf(World level) {
        if (level.dimension instanceof PocketHomeDimension) {
            int pid = ((PocketHomeDimension) level.dimension).getPocketDimId();
            PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
            UUID owner = mgr != null ? mgr.dimToUuid.get(pid) : null;
            String ownerKey = owner != null ? owner.toString() : String.valueOf(pid);
            return PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor(ownerKey);
        }
        DimensionType dt = level.dimension.getType();
        return dt == null ? "overworld" : dt.getKey();
    }

    public ServerWorld resolveByDimId(int dimId) {
        LoadedPocketWorld w = worldsByDimId.get(dimId);
        return w == null ? null : w.serverLevel;
    }

    public String getCurrentWorldId() { return server.getWorldSaveName(); }

    private int allocateDimId(UUID owner) {
        Integer existing = uuidToDim.get(owner);
        if (existing != null) return existing;
        int id = nextDimId++;
        while (dimToUuid.containsKey(id)) id = nextDimId++;
        uuidToDim.put(owner, id);
        dimToUuid.put(id, owner);
        return id;
    }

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
            rules.set("doMobSpawning", "false", server);
            rules.set("mobGriefing", "false", server);
            rules.set("doFireTick", "false", server);
            rules.set("doDaylightCycle", "true", server);
            rules.set("doWeatherCycle", "false", server);
            rules.set("keepInventory", "true", server);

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

            int dimId = allocateDimId(ownerUuid);
            ServerWorld serverLevel = new ServerWorld(server, storage, levelData, dimId, server.profiler);
            serverLevel.init(settings);
            WorldBorder border = serverLevel.getWorldBorder();
            border.setCenter(0.0, 0.0);
            border.setSize(PlatformGeometry.borderDiameterBlocks(cfg.getBorderRadiusChunks()));
            border.setDamagePerBlock(0.0);
            border.setSafeZone(4.0);
            levelData.setSpawnPoint(new BlockPos(0, cfg.getSpawnY(), 0));

            LoadedPocketWorld loaded = new LoadedPocketWorld(ownerUuid, dimId, storage, levelData, serverLevel, worldDir, worldStateFile, worldState);
            loadedWorlds.put(ownerUuid, loaded);
            worldsByDimId.put(dimId, loaded);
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
                Identifier id = Identifier.parse(entry.getBlockId());
                if (id == null || !Block.REGISTRY.containsKey(id)) continue;
                Block b = Block.REGISTRY.get(id);
                if (b == null || (b == Blocks.AIR && !"minecraft:air".equals(entry.getBlockId()))) continue;
                int wy = PocketHomeConstants.PLATFORM_Y + entry.getHeightAboveBedrock();
                if (wy <= cfg.getMaxBuildHeight()) level.setBlockState(new BlockPos(entry.getRelativeX(), wy, entry.getRelativeZ()), b.defaultState(), 3);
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
            player.velocityX = 0.0; player.velocityY = 0.0; player.velocityZ = 0.0;
            player.damaged = true;
            player.networkHandler.sendPacket(new EntityVelocityS2CPacket(player));
            player.networkHandler.sendPacket(new WorldTimeS2CPacket(world.serverLevel.getTime(), world.serverLevel.getTimeOfDay(), world.serverLevel.getGameRules().getBoolean("doDaylightCycle")));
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
                String src = rp.getSourceDimensionId();
                if (src.startsWith("minecraft:")) src = src.substring("minecraft:".length());
                DimensionType dt = DimensionType.byKey(src);
                if (dt != null) target = server.getWorld(dt);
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
            double vx = player.velocityX, vz = player.velocityZ;
            player.teleport(target, dx, dy, dz, yaw, pitch);
            player.fallDistance = 0.0F;
            player.velocityX = vx; player.velocityY = 0.0; player.velocityZ = vz;
            player.damaged = true;
            player.networkHandler.sendPacket(new EntityVelocityS2CPacket(player));
            player.networkHandler.sendPacket(new WorldTimeS2CPacket(target.getTime(), target.getTimeOfDay(), target.getGameRules().getBoolean("doDaylightCycle")));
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
        for (LoadedPocketWorld w : loadedWorlds.values()) {
            try { w.serverLevel.tick(); w.serverLevel.tickEntities(); } catch (Throwable ignored) {}
        }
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
                w.serverLevel.save(true, null);
                w.storage.saveData(w.levelData);
                w.worldState = w.worldState.withSavedDayTime(w.levelData.getTimeOfDay());
                w.worldState.save(w.worldStateFile);
            } catch (Exception ignored) {}
        }
    }

    public void shutdown() {
        saveAll();
        for (LoadedPocketWorld w : loadedWorlds.values()) {
            try { w.serverLevel.close(); } catch (Exception ignored) {}
        }
        loadedWorlds.clear();
        worldsByDimId.clear();
        dimToUuid.clear();
        uuidToDim.clear();
        teleportRecords.clear();
        pendingTeleports.clear();
    }
}
