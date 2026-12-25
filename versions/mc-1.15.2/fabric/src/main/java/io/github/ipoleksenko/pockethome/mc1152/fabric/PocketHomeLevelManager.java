package io.github.ipoleksenko.pockethome.mc1152.fabric;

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
import io.github.ipoleksenko.pockethome.mc1152.fabric.mixin.MinecraftServerAccessor;
import io.netty.buffer.Unpooled;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.progress.ChunkProgressListener;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.LevelType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.LevelStorage;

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
        @Override public void updateSpawnPos(ChunkPos pos) {}
        @Override public void onStatusChange(ChunkPos pos, ChunkStatus status) {}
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
        public final PocketHomeDimensionType dimType;
        public final LevelStorage storage;
        public final LevelData levelData;
        public final ServerLevel serverLevel;
        public final Path worldDir;
        public final Path worldStateFile;
        public PocketHomeWorldState worldState;
        LoadedPocketWorld(UUID ownerUuid, PocketHomeDimensionType dimType, LevelStorage storage, LevelData levelData,
                          ServerLevel serverLevel, Path worldDir, Path worldStateFile, PocketHomeWorldState worldState) {
            this.ownerUuid = ownerUuid; this.dimType = dimType; this.storage = storage; this.levelData = levelData;
            this.serverLevel = serverLevel; this.worldDir = worldDir; this.worldStateFile = worldStateFile; this.worldState = worldState;
        }
    }

    public PocketHomeLevelManager(MinecraftServer server) {
        this.server = server;
        Path worldDir = server.getStorageSource().getFile(server.getLevelIdName(), "").toPath().toAbsolutePath().normalize();
                this.savesRoot = worldDir;
        this.pocketHomeRoot = PocketHomePaths.pocketHomeRoot(this.savesRoot);
        try { Files.createDirectories(this.pocketHomeRoot); } catch (IOException e) {
            PocketHomeMod.LOGGER.error("[PocketHome] Failed creating root {}", this.pocketHomeRoot, e);
        }
    }

    public Path getPocketHomeRoot() { return pocketHomeRoot; }
    public PendingTeleportManager getPendingTeleports() { return pendingTeleports; }
    public Map<UUID, LoadedPocketWorld> getLoadedWorlds() { return loadedWorlds; }

    public static boolean isPocketHomeLevel(Level level) {
        return level != null && level.getDimension().getType() instanceof PocketHomeDimensionType;
    }

    public static String dimIdOf(Level level) {
        DimensionType dt = level.getDimension().getType();
        if (dt instanceof PocketHomeDimensionType) {
            return PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor(((PocketHomeDimensionType) dt).ownerUuid.toString());
        }
        ResourceLocation rl = DimensionType.getName(dt);
        return rl == null ? "minecraft:overworld" : rl.toString();
    }

    public ServerLevel resolveByDimensionType(DimensionType dt) {
        if (dt instanceof PocketHomeDimensionType) {
            LoadedPocketWorld w = getOrCreateWorld(((PocketHomeDimensionType) dt).ownerUuid);
            return w == null ? null : w.serverLevel;
        }
        return null;
    }

    public String getCurrentWorldId() { return server.getLevelIdName(); }

    public PlayerTeleportRecord getOrLoadRecord(UUID playerUuid, String currentDimId) {
        PlayerTeleportRecord cached = teleportRecords.get(playerUuid);
        if (cached != null) return cached;
        Path file = PocketHomePaths.returnStateFile(savesRoot, playerUuid);
        PlayerTeleportRecord loaded = null;
        if (Files.exists(file)) {
            try {
                loaded = PlayerTeleportRecord.fromMap(MiniJson.parseObject(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)), playerUuid, System.currentTimeMillis());
            } catch (Exception ignored) {}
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
        } catch (IOException e) { PocketHomeMod.LOGGER.error("[PocketHome] Failed persisting record {}", record.getPlayerUuid(), e); }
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

            LevelStorage storage = new LevelStorage(pocketHomeRoot.toFile(), ownerUuid.toString(), server, server.getFixerUpper());
            LevelSettings settings = new LevelSettings(0L, GameType.SURVIVAL, false, false, LevelType.FLAT);
            LevelData levelData = new LevelData(settings, ownerUuid.toString());
            levelData.setDayTime(worldState.getSavedDayTime());
            levelData.setGameTime(0L);
            levelData.setInitialized(true);
            levelData.setDifficulty(Difficulty.NORMAL);

            GameRules rules = levelData.getGameRules();
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            rules.getRule(GameRules.RULE_MOBGRIEFING).set(false, null);
            rules.getRule(GameRules.RULE_DOFIRETICK).set(false, null);
            rules.getRule(GameRules.RULE_DOINSOMNIA).set(false, null);
            rules.getRule(GameRules.RULE_DAYLIGHT).set(true, null);
            rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
            rules.getRule(GameRules.RULE_KEEPINVENTORY).set(true, null);
            rules.getRule(GameRules.RULE_FALL_DAMAGE).set(false, null);
            rules.getRule(GameRules.RULE_DROWNING_DAMAGE).set(false, null);
            rules.getRule(GameRules.RULE_FIRE_DAMAGE).set(false, null);

            Path levelDat = worldDir.resolve("level.dat");
            if (Files.exists(levelDat)) {
                try (FileInputStream fis = new FileInputStream(levelDat.toFile())) {
                    CompoundTag root = NbtIo.readCompressed(fis);
                    if (root.contains("Data")) {
                        CompoundTag data = root.getCompound("Data");
                        if (data.contains("DayTime")) levelData.setDayTime(data.getLong("DayTime"));
                        if (data.contains("Time")) levelData.setGameTime(data.getLong("Time"));
                    }
                } catch (Exception ignored) {}
            }

            PocketHomeDimensionType dt = PocketHomeDimensionType.getOrRegister(ownerUuid, PocketHomeDimensionType.computeDimensionId(ownerUuid));
            MinecraftServerAccessor acc = (MinecraftServerAccessor) server;
            ServerLevel serverLevel = new ServerLevel(server, acc.pockethome$getExecutor(), storage, levelData, dt, server.getProfiler(), NOOP_PROGRESS);
            WorldBorder border = serverLevel.getWorldBorder();
            border.setCenter(0.0, 0.0);
            border.setSize(PlatformGeometry.borderDiameterBlocks(cfg.getBorderRadiusChunks()));
            border.setDamagePerBlock(0.0);
            border.setWarningBlocks(4);
            levelData.setSpawn(new BlockPos(0, cfg.getSpawnY(), 0));
            acc.pockethome$getLevels().put(dt, serverLevel);

            LoadedPocketWorld loaded = new LoadedPocketWorld(ownerUuid, dt, storage, levelData, serverLevel, worldDir, worldStateFile, worldState);
            loadedWorlds.put(ownerUuid, loaded);
            PocketHomeMod.LOGGER.info("[PocketHome] Loaded isolated personal world {} (dimId={}) at {}", ownerUuid, dt.getId(), worldDir);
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
            if (level.getBlockState(pos).getBlock() != Blocks.BEDROCK) level.setBlock(pos, bedrock, 3);
        }
        if (!world.worldState.isInitialExtrasGenerated()) {
            for (ExtraBlockEntry entry : cfg.getExtraBlocks()) {
                Optional<Block> opt = Registry.BLOCK.getOptional(new ResourceLocation(entry.getBlockId()));
                if (!opt.isPresent() || (opt.get() == Blocks.AIR && !"minecraft:air".equals(entry.getBlockId()))) {
                    PocketHomeMod.LOGGER.warn("[PocketHome] Extra block '{}' missing; skipping safely.", entry.getBlockId());
                    continue;
                }
                int wy = PocketHomeConstants.PLATFORM_Y + entry.getHeightAboveBedrock();
                if (wy <= cfg.getMaxBuildHeight()) level.setBlock(new BlockPos(entry.getRelativeX(), wy, entry.getRelativeZ()), opt.get().defaultBlockState(), 3);
            }
            world.worldState = world.worldState.markExtrasGenerated().withSavedDayTime(world.levelData.getDayTime());
            try { world.worldState.save(world.worldStateFile); } catch (IOException ignored) {}
        }
    }

    public void requestToggle(ServerPlayer player) {
        String currentDim = dimIdOf(player.getLevel());
        PlayerTeleportRecord rec = getOrLoadRecord(player.getUUID(), currentDim);
        TeleportRequestHandler.Action act = TeleportRequestHandler.resolveToggleAction(rec, currentDim);
        if (act == TeleportRequestHandler.Action.IGNORE_IN_PROGRESS) {
            player.sendMessage(new TextComponent("[PocketHome] " + PocketHomeMessages.TELEPORT_ALREADY_PENDING_EN));
        } else if (act == TeleportRequestHandler.Action.RETURN_TO_SOURCE) {
            executeReturn(player, "hotkey");
        } else if (act == TeleportRequestHandler.Action.ENTER_OWN) {
            scheduleOrExecute(player, PendingTeleport.Direction.ENTER);
        } else {
            player.sendMessage(new TextComponent("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN));
        }
    }

    private void scheduleOrExecute(ServerPlayer player, PendingTeleport.Direction dir) {
        if (dir == PendingTeleport.Direction.RETURN) { executeReturn(player, "hotkey"); return; }
        int delay = PocketHomeMod.CONFIG_STORE.getActiveConfig().getTeleportDelaySeconds();
        PendingTeleportManager.ScheduleResult res = pendingTeleports.scheduleOrCheck(
            player.getUUID(), dir, player.getX(), player.getY(), player.getZ(), delay, serverTickCounter
        );
        if (res.getStatus() == PendingTeleportManager.ScheduleStatus.ALREADY_PENDING) {
            player.sendMessage(new TextComponent("[PocketHome] " + PocketHomeMessages.TELEPORT_ALREADY_PENDING_EN));
        } else if (res.getStatus() == PendingTeleportManager.ScheduleStatus.SCHEDULED) {
            player.sendMessage(new TextComponent("[PocketHome] " + String.format(PocketHomeMessages.TELEPORT_WARMUP_ENTER_EN, delay)));
        } else {
            executeEnterImmediate(player, player.getUUID());
        }
    }

    public void cancelPending(ServerPlayer player, CancelReason reason) {
        CancelReason cancelled = pendingTeleports.cancel(player.getUUID(), reason);
        if (cancelled != null) player.sendMessage(new TextComponent("[PocketHome] " + cancelled.getDefaultEnglishMessage()));
    }

    public void executeEnterImmediate(ServerPlayer player, UUID targetOwnerUuid) {
        if (!PocketHomeAccessControl.canAccessWorld(player.getUUID(), targetOwnerUuid, player.hasPermissions(2))) {
            player.sendMessage(new TextComponent("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN));
            return;
        }
        String currentDim = dimIdOf(player.getLevel());
        if (PocketHomeConstants.isPocketHomeDimensionId(currentDim)) { executeReturn(player, "reenter_guard"); return; }
        PlayerTeleportRecord current = getOrLoadRecord(player.getUUID(), currentDim);
        ReturnPoint rp = new ReturnPoint(getCurrentWorldId(), currentDim, player.getX(), player.getY(), player.getZ(), player.yRot, player.xRot, System.currentTimeMillis());
        String targetDim = PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor(targetOwnerUuid.toString());
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginEnter(current, currentDim, targetDim, rp, System.currentTimeMillis());
        if (!begin.isAccepted()) { player.sendMessage(new TextComponent("[PocketHome] " + begin.getMessage())); return; }
        teleportRecords.put(player.getUUID(), begin.getRecord()); saveRecord(begin.getRecord());
        try {
            LoadedPocketWorld world = getOrCreateWorld(targetOwnerUuid);
            ensurePlatformAndOneTimeExtras(world);
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeInt(world.dimType.getId());
            buf.writeLong(targetOwnerUuid.getMostSignificantBits());
            buf.writeLong(targetOwnerUuid.getLeastSignificantBits());
            ServerPlayNetworking.send(player, PocketHomeMod.REGISTER_DIM_ID, buf);

            PocketHomeConfig cfg = PocketHomeMod.CONFIG_STORE.getActiveConfig();
            PlatformGeometry geom = cfg.getPlatformGeometry();
            player.teleportTo(world.serverLevel, geom.getCenterEntityX(), cfg.getSpawnY(), geom.getCenterEntityZ(), 0.0F, 0.0F);
            player.fallDistance = 0.0F;
            player.setDeltaMovement(0.0, 0.0, 0.0);
            player.hurtMarked = true;
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
            player.connection.send(new ClientboundSetBorderPacket(world.serverLevel.getWorldBorder(), ClientboundSetBorderPacket.Type.INITIALIZE));
            player.connection.send(new ClientboundSetTimePacket(world.serverLevel.getGameTime(), world.serverLevel.getDayTime(), world.serverLevel.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)));

            TeleportStateMachine.TransitionResult done = TeleportStateMachine.completeEnter(begin.getRecord(), System.currentTimeMillis());
            teleportRecords.put(player.getUUID(), done.getRecord()); saveRecord(done.getRecord());
        } catch (Exception e) {
            TeleportStateMachine.TransitionResult abort = TeleportStateMachine.abortEnter(begin.getRecord(), e.getMessage(), System.currentTimeMillis());
            teleportRecords.put(player.getUUID(), abort.getRecord()); saveRecord(abort.getRecord());
            player.sendMessage(new TextComponent("[PocketHome] Failed entering PocketHome: " + e.getMessage()));
        }
    }

    public void executeReturn(ServerPlayer player, String reason) {
        String currentDim = dimIdOf(player.getLevel());
        PlayerTeleportRecord current = getOrLoadRecord(player.getUUID(), currentDim);
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginReturn(current, currentDim, System.currentTimeMillis());
        if (!begin.isAccepted()) return;
        teleportRecords.put(player.getUUID(), begin.getRecord()); saveRecord(begin.getRecord());
        try {
            ReturnPoint rp = begin.getRecord().getReturnPoint();
            ServerLevel target = null;
            boolean usedFallback = false;
            String missingDim = null;
            if (rp != null && !PocketHomeConstants.isPocketHomeDimensionId(rp.getSourceDimensionId())) {
                ResourceLocation rl = ResourceLocation.tryParse(rp.getSourceDimensionId());
                if (rl != null) {
                    DimensionType dt = DimensionType.getByName(rl);
                    if (dt != null) target = server.getLevel(dt);
                }
                if (target == null) { usedFallback = true; missingDim = rp.getSourceDimensionId(); }
            } else { usedFallback = true; missingDim = rp == null ? "<missing>" : rp.getSourceDimensionId(); }
            double dx, dy, dz; float yaw, pitch;
            if (usedFallback || target == null) {
                target = server.getLevel(DimensionType.OVERWORLD);
                BlockPos sp = target.getSharedSpawnPos();
                dx = sp.getX() + 0.5; dy = sp.getY() + 1.0; dz = sp.getZ() + 0.5; yaw = 0.0F; pitch = 0.0F;
            } else {
                dx = rp.getX(); dy = rp.getY(); dz = rp.getZ(); yaw = rp.getYaw(); pitch = rp.getPitch();
            }
            player.fallDistance = 0.0F;
            double vx = player.getDeltaMovement().x, vz = player.getDeltaMovement().z;
            player.teleportTo(target, dx, dy, dz, yaw, pitch);
            player.fallDistance = 0.0F;
            player.setDeltaMovement(vx, 0.0, vz);
            player.hurtMarked = true;
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
            player.connection.send(new ClientboundSetBorderPacket(target.getWorldBorder(), ClientboundSetBorderPacket.Type.INITIALIZE));
            player.connection.send(new ClientboundSetTimePacket(target.getGameTime(), target.getDayTime(), target.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)));
            player.invulnerableTime = 0;

            TeleportStateMachine.TransitionResult done = TeleportStateMachine.completeReturn(begin.getRecord(), System.currentTimeMillis());
            teleportRecords.put(player.getUUID(), done.getRecord()); saveRecord(done.getRecord());
            if (usedFallback) player.sendMessage(new TextComponent("[PocketHome] " + String.format(PocketHomeMessages.FALLBACK_DIMENSION_MISSING_EN, missingDim)));
        } catch (Exception e) {
            TeleportStateMachine.TransitionResult abort = TeleportStateMachine.abortReturn(begin.getRecord(), e.getMessage(), System.currentTimeMillis());
            teleportRecords.put(player.getUUID(), abort.getRecord()); saveRecord(abort.getRecord());
        }
    }

    public void onServerTick() {
        serverTickCounter++;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            CancelReason moved = pendingTeleports.checkMovement(player.getUUID(), player.getX(), player.getY(), player.getZ());
            if (moved != null) player.sendMessage(new TextComponent("[PocketHome] " + moved.getDefaultEnglishMessage()));
            if (isPocketHomeLevel(player.getLevel())) {
                if (player.getY() <= PocketHomeConstants.VOID_FALL_RETURN_Y) { executeReturn(player, "void_fall"); continue; }
                String dimId = dimIdOf(player.getLevel());
                if (!PocketHomeAccessControl.canEnterDimensionId(player.getUUID(), dimId, player.hasPermissions(2))) {
                    player.sendMessage(new TextComponent("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN));
                    executeReturn(player, "unauthorized_access_eviction");
                }
            }
        }
        for (PendingTeleport ready : pendingTeleports.drainReady(serverTickCounter)) {
            ServerPlayer player = server.getPlayerList().getPlayer(ready.getPlayerUuid());
            if (player != null) executeEnterImmediate(player, player.getUUID());
        }
        if (serverTickCounter % 20L == 0L) {
            for (LoadedPocketWorld w : loadedWorlds.values()) {
                ClientboundSetTimePacket pkt = new ClientboundSetTimePacket(w.serverLevel.getGameTime(), w.serverLevel.getDayTime(), w.serverLevel.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT));
                for (ServerPlayer p : w.serverLevel.players()) p.connection.send(pkt);
            }
        }
    }

    public void saveAll() {
        for (LoadedPocketWorld w : loadedWorlds.values()) {
            try {
                w.serverLevel.save(null, true, false);
                w.storage.saveLevelData(w.levelData);
                w.worldState = w.worldState.withSavedDayTime(w.levelData.getDayTime());
                w.worldState.save(w.worldStateFile);
            } catch (Exception e) { PocketHomeMod.LOGGER.error("[PocketHome] Failed saving {}", w.ownerUuid, e); }
        }
    }

    public void shutdown() {
        saveAll();
        MinecraftServerAccessor acc = (MinecraftServerAccessor) server;
        for (LoadedPocketWorld w : loadedWorlds.values()) {
            acc.pockethome$getLevels().remove(w.dimType);
            try { w.serverLevel.close(); } catch (Exception ignored) {}
        }
        loadedWorlds.clear();
        teleportRecords.clear();
        pendingTeleports.clear();
    }
}
