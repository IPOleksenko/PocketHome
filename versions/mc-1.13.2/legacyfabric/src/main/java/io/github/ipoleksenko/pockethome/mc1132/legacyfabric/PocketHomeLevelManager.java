package io.github.ipoleksenko.pockethome.mc1132.legacyfabric;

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
import io.github.ipoleksenko.pockethome.mc1132.legacyfabric.mixin.MinecraftServerAccessor;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.class_4070;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.WorldTimeUpdateS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.LiteralText;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.AnvilWorldSaveHandler;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRuleManager;
import net.minecraft.world.World;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.dimension.DimensionType;
import net.minecraft.world.level.LevelGeneratorType;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.level.LevelProperties;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PocketHomeLevelManager {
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
        public final AnvilWorldSaveHandler storage;
        public final LevelProperties levelData;
        public final ServerWorld serverLevel;
        public final Path worldDir;
        public final Path worldStateFile;
        public PocketHomeWorldState worldState;
        LoadedPocketWorld(UUID ownerUuid, PocketHomeDimensionType dimType, AnvilWorldSaveHandler storage, LevelProperties levelData,
                          ServerWorld serverLevel, Path worldDir, Path worldStateFile, PocketHomeWorldState worldState) {
            this.ownerUuid = ownerUuid; this.dimType = dimType; this.storage = storage; this.levelData = levelData;
            this.serverLevel = serverLevel; this.worldDir = worldDir; this.worldStateFile = worldStateFile; this.worldState = worldState;
        }
    }

    public PocketHomeLevelManager(MinecraftServer server) {
        this.server = server;
        Path worldDir = server.getSaveStorage().method_11957(server.getLevelName(), "").toPath().toAbsolutePath().normalize();
                this.savesRoot = worldDir;
        this.pocketHomeRoot = PocketHomePaths.pocketHomeRoot(this.savesRoot);
        try { Files.createDirectories(this.pocketHomeRoot); } catch (IOException ignored) {}
    }

    public Path getPocketHomeRoot() { return pocketHomeRoot; }
    public PendingTeleportManager getPendingTeleports() { return pendingTeleports; }
    public Map<UUID, LoadedPocketWorld> getLoadedWorlds() { return loadedWorlds; }

    public static boolean isPocketHomeLevel(World level) {
        return level != null && level.dimension.method_11789() instanceof PocketHomeDimensionType;
    }

    public static String dimIdOf(World level) {
        DimensionType dt = level.dimension.method_11789();
        if (dt instanceof PocketHomeDimensionType) {
            return PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor(((PocketHomeDimensionType) dt).ownerUuid.toString());
        }
        Identifier rl = DimensionType.method_17196(dt);
        return rl == null ? "minecraft:overworld" : rl.toString();
    }

    public ServerWorld resolveByDimensionType(DimensionType dt) {
        if (dt instanceof PocketHomeDimensionType) {
            LoadedPocketWorld w = getOrCreateWorld(((PocketHomeDimensionType) dt).ownerUuid);
            return w == null ? null : w.serverLevel;
        }
        return null;
    }

    public String getCurrentWorldId() { return server.getLevelName(); }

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

            AnvilWorldSaveHandler storage = new AnvilWorldSaveHandler(pocketHomeRoot.toFile(), ownerUuid.toString(), server, server.method_20343());
            LevelInfo info = new LevelInfo(0L, GameMode.SURVIVAL, false, false, LevelGeneratorType.FLAT);
            LevelProperties levelData = new LevelProperties(info, ownerUuid.toString());
            levelData.setDayTime(worldState.getSavedDayTime());
            levelData.setTime(0L);
            levelData.setInitialized(true);
            levelData.setDifficulty(Difficulty.NORMAL);

            GameRuleManager rules = levelData.getGamerules();
            rules.method_16297("doMobSpawning", "false", server);
            rules.method_16297("mobGriefing", "false", server);
            rules.method_16297("doFireTick", "false", server);
            rules.method_16297("doDaylightCycle", "true", server);
            rules.method_16297("doWeatherCycle", "false", server);
            rules.method_16297("keepInventory", "true", server);

            Path levelDat = worldDir.resolve("level.dat");
            if (Files.exists(levelDat)) {
                try (FileInputStream fis = new FileInputStream(levelDat.toFile())) {
                    NbtCompound root = NbtIo.readCompressed(fis);
                    if (root.contains("Data")) {
                        NbtCompound data = root.getCompound("Data");
                        if (data.contains("DayTime")) levelData.setDayTime(data.getLong("DayTime"));
                        if (data.contains("Time")) levelData.setTime(data.getLong("Time"));
                    }
                } catch (Exception ignored) {}
            }

            PocketHomeDimensionType dt = PocketHomeDimensionType.getOrRegister(ownerUuid, PocketHomeDimensionType.computeDimensionId(ownerUuid));
            MinecraftServerAccessor acc = (MinecraftServerAccessor) server;
            class_4070 savedData = new class_4070(storage);
            ServerWorld serverLevel = new ServerWorld(server, storage, savedData, levelData, dt, server.profiler);
            serverLevel.method_21265();
            WorldBorder border = serverLevel.method_8524();
            border.setCenter(0.0, 0.0);
            border.setSize(PlatformGeometry.borderDiameterBlocks(cfg.getBorderRadiusChunks()));
            border.setDamagePerBlock(0.0);
            border.setSafeZone(4);
            levelData.setSpawnPos(new BlockPos(0, cfg.getSpawnY(), 0));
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
        BlockState bedrock = Blocks.BEDROCK.getDefaultState();
        for (BlockCoordinate c : geom.allPlatformBlocks()) {
            BlockPos pos = new BlockPos(c.getX(), c.getY(), c.getZ());
            if (level.getBlockState(pos).getBlock() != Blocks.BEDROCK) level.setBlockState(pos, bedrock, 3);
        }
        if (!world.worldState.isInitialExtrasGenerated()) {
            for (ExtraBlockEntry entry : cfg.getExtraBlocks()) {
                Identifier id = Identifier.fromString(entry.getBlockId());
                if (id == null || !Registry.BLOCK.containsId(id)) continue;
                Block b = Registry.BLOCK.getByIdentifier(id);
                if (b == null || (b == Blocks.AIR && !"minecraft:air".equals(entry.getBlockId()))) continue;
                int wy = PocketHomeConstants.PLATFORM_Y + entry.getHeightAboveBedrock();
                if (wy <= cfg.getMaxBuildHeight()) level.setBlockState(new BlockPos(entry.getRelativeX(), wy, entry.getRelativeZ()), b.getDefaultState(), 3);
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
            player.method_5505(new LiteralText("[PocketHome] " + PocketHomeMessages.TELEPORT_ALREADY_PENDING_EN));
        } else if (act == TeleportRequestHandler.Action.RETURN_TO_SOURCE) {
            executeReturn(player, "hotkey");
        } else if (act == TeleportRequestHandler.Action.ENTER_OWN) {
            scheduleOrExecute(player, PendingTeleport.Direction.ENTER);
        } else {
            player.method_5505(new LiteralText("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN));
        }
    }

    private void scheduleOrExecute(ServerPlayerEntity player, PendingTeleport.Direction dir) {
        if (dir == PendingTeleport.Direction.RETURN) { executeReturn(player, "hotkey"); return; }
        int delay = PocketHomeMod.CONFIG_STORE.getActiveConfig().getTeleportDelaySeconds();
        PendingTeleportManager.ScheduleResult res = pendingTeleports.scheduleOrCheck(
            player.getUuid(), dir, player.x, player.y, player.z, delay, serverTickCounter
        );
        if (res.getStatus() == PendingTeleportManager.ScheduleStatus.ALREADY_PENDING) {
            player.method_5505(new LiteralText("[PocketHome] " + PocketHomeMessages.TELEPORT_ALREADY_PENDING_EN));
        } else if (res.getStatus() == PendingTeleportManager.ScheduleStatus.SCHEDULED) {
            player.method_5505(new LiteralText("[PocketHome] " + String.format(PocketHomeMessages.TELEPORT_WARMUP_ENTER_EN, delay)));
        } else {
            executeEnterImmediate(player, player.getUuid());
        }
    }

    public void cancelPending(ServerPlayerEntity player, CancelReason reason) {
        CancelReason cancelled = pendingTeleports.cancel(player.getUuid(), reason);
        if (cancelled != null) player.method_5505(new LiteralText("[PocketHome] " + cancelled.getDefaultEnglishMessage()));
    }

    public void executeEnterImmediate(ServerPlayerEntity player, UUID targetOwnerUuid) {
        if (!PocketHomeAccessControl.canAccessWorld(player.getUuid(), targetOwnerUuid, player.method_15592(2))) {
            player.method_5505(new LiteralText("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN));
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
            player.method_21282(world.serverLevel, geom.getCenterEntityX(), cfg.getSpawnY(), geom.getCenterEntityZ(), 0.0F, 0.0F);
            player.fallDistance = 0.0F;
            player.velocityX = 0.0;
            player.velocityY = 0.0;
            player.velocityZ = 0.0;
            player.velocityModified = true;
            player.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(player));
            player.networkHandler.sendPacket(new WorldTimeUpdateS2CPacket(world.serverLevel.method_3581(), world.serverLevel.getTimeOfDay(), world.serverLevel.getGameRules().getBoolean("doDaylightCycle")));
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
                Identifier rl = Identifier.fromString(rp.getSourceDimensionId());
                if (rl != null) {
                    DimensionType dt = DimensionType.method_17199(rl);
                    if (dt != null) target = server.method_20312(dt);
                }
                if (target == null) { usedFallback = true; missingDim = rp.getSourceDimensionId(); }
            } else { usedFallback = true; missingDim = rp == null ? "<missing>" : rp.getSourceDimensionId(); }
            double dx, dy, dz; float yaw, pitch;
            if (usedFallback || target == null) {
                target = server.method_20312(DimensionType.OVERWORLD);
                BlockPos sp = target.method_3585();
                dx = sp.getX() + 0.5; dy = sp.getY() + 1.0; dz = sp.getZ() + 0.5; yaw = 0.0F; pitch = 0.0F;
            } else {
                dx = rp.getX(); dy = rp.getY(); dz = rp.getZ(); yaw = rp.getYaw(); pitch = rp.getPitch();
            }
            player.fallDistance = 0.0F;
            double vx = player.velocityX, vz = player.velocityZ;
            player.method_21282(target, dx, dy, dz, yaw, pitch);
            player.fallDistance = 0.0F;
            player.velocityX = vx;
            player.velocityY = 0.0;
            player.velocityZ = vz;
            player.velocityModified = true;
            player.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(player));
            player.networkHandler.sendPacket(new WorldTimeUpdateS2CPacket(target.method_3581(), target.getTimeOfDay(), target.getGameRules().getBoolean("doDaylightCycle")));
            player.timeUntilRegen = 0;

            TeleportStateMachine.TransitionResult done = TeleportStateMachine.completeReturn(begin.getRecord(), System.currentTimeMillis());
            teleportRecords.put(player.getUuid(), done.getRecord()); saveRecord(done.getRecord());
            if (usedFallback) player.method_5505(new LiteralText("[PocketHome] " + String.format(PocketHomeMessages.FALLBACK_DIMENSION_MISSING_EN, missingDim)));
        } catch (Exception e) {
            teleportRecords.put(player.getUuid(), TeleportStateMachine.abortReturn(begin.getRecord(), e.getMessage(), System.currentTimeMillis()).getRecord());
        }
    }

    public void onServerTick() {
        serverTickCounter++;
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayers()) {
            CancelReason moved = pendingTeleports.checkMovement(player.getUuid(), player.x, player.y, player.z);
            if (moved != null) player.method_5505(new LiteralText("[PocketHome] " + moved.getDefaultEnglishMessage()));
            if (isPocketHomeLevel(player.getServerWorld()) && player.y <= PocketHomeConstants.VOID_FALL_RETURN_Y) {
                executeReturn(player, "void_fall");
            }
        }
        for (PendingTeleport ready : pendingTeleports.drainReady(serverTickCounter)) {
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(ready.getPlayerUuid());
            if (player != null) executeEnterImmediate(player, player.getUuid());
        }
    }

    public void saveAll() {
        for (LoadedPocketWorld w : loadedWorlds.values()) {
            try {
                w.serverLevel.save(true, null);
                w.storage.saveWorld(w.levelData);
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
