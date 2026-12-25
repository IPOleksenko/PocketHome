package io.github.ipoleksenko.pockethome.mc1132.forge;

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
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketEntityVelocity;
import net.minecraft.network.play.server.SPacketTimeUpdate;
import net.minecraft.network.play.server.SPacketWorldBorder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.IRegistry;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.GameRules;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.dimension.DimensionType;
import net.minecraft.world.storage.SaveHandler;
import net.minecraft.world.storage.WorldInfo;
import net.minecraft.world.storage.WorldSavedDataStorage;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Pure-Forge LevelManager for MC 1.13.2 (zero Mixin dependency). */
public final class PocketHomeLevelManager {
    private final MinecraftServer server;
    private final Path savesRoot;
    private final Path pocketHomeRoot;
    private final Map<DimensionType, WorldServer> serverWorlds;
    private final Map<UUID, LoadedPocketWorld> loadedWorlds = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerTeleportRecord> teleportRecords = new ConcurrentHashMap<>();
    private final PendingTeleportManager pendingTeleports = new PendingTeleportManager();
    private long serverTickCounter = 0L;

    public static final class LoadedPocketWorld {
        public final UUID ownerUuid;
        public final PocketHomeDimensionType dimType;
        public final SaveHandler storage;
        public final WorldInfo levelData;
        public final WorldServer serverLevel;
        public final Path worldDir;
        public final Path worldStateFile;
        public PocketHomeWorldState worldState;
        LoadedPocketWorld(UUID ownerUuid, PocketHomeDimensionType dimType, SaveHandler storage, WorldInfo levelData,
                          WorldServer serverLevel, Path worldDir, Path worldStateFile, PocketHomeWorldState worldState) {
            this.ownerUuid = ownerUuid; this.dimType = dimType; this.storage = storage; this.levelData = levelData;
            this.serverLevel = serverLevel; this.worldDir = worldDir; this.worldStateFile = worldStateFile; this.worldState = worldState;
        }
    }

    public PocketHomeLevelManager(MinecraftServer server) {
        this.server = server;
        this.serverWorlds = server.forgeGetWorldMap();
        Path worldDir = server.getActiveAnvilConverter().getFile(server.getFolderName(), "").toPath().toAbsolutePath().normalize();
                this.savesRoot = worldDir;
        this.pocketHomeRoot = PocketHomePaths.pocketHomeRoot(this.savesRoot);
        try { Files.createDirectories(this.pocketHomeRoot); } catch (IOException e) {
            PocketHomeMod.LOGGER.error("[PocketHome] Failed creating root {}", this.pocketHomeRoot, e);
        }
    }

    public Path getPocketHomeRoot() { return pocketHomeRoot; }
    public PendingTeleportManager getPendingTeleports() { return pendingTeleports; }
    public Map<UUID, LoadedPocketWorld> getLoadedWorlds() { return loadedWorlds; }

    public static boolean isPocketHomeLevel(World level) {
        return level != null && level.getDimension().getType() instanceof PocketHomeDimensionType;
    }

    public static String dimIdOf(World level) {
        DimensionType dt = level.getDimension().getType();
        if (dt instanceof PocketHomeDimensionType) {
            return PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor(((PocketHomeDimensionType) dt).ownerUuid.toString());
        }
        ResourceLocation rl = DimensionType.getKey(dt);
        return rl == null ? "minecraft:overworld" : rl.toString();
    }

    public String getCurrentWorldId() { return server.getFolderName(); }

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

            SaveHandler storage = new SaveHandler(pocketHomeRoot.toFile(), ownerUuid.toString(), server, server.getDataFixer());
            WorldSettings settings = new WorldSettings(0L, GameType.SURVIVAL, false, false, WorldType.FLAT);
            WorldInfo levelData = new WorldInfo(settings, ownerUuid.toString());
            levelData.setDayTime(worldState.getSavedDayTime());
            levelData.setGameTime(0L);
            levelData.setInitialized(true);
            levelData.setDifficulty(EnumDifficulty.NORMAL);

            GameRules rules = levelData.getGameRulesInstance();
            rules.setOrCreateGameRule("doMobSpawning", "false", server);
            rules.setOrCreateGameRule("mobGriefing", "false", server);
            rules.setOrCreateGameRule("doFireTick", "false", server);
            rules.setOrCreateGameRule("doDaylightCycle", "true", server);
            rules.setOrCreateGameRule("doWeatherCycle", "false", server);
            rules.setOrCreateGameRule("keepInventory", "true", server);

            Path levelDat = worldDir.resolve("level.dat");
            if (Files.exists(levelDat)) {
                try (FileInputStream fis = new FileInputStream(levelDat.toFile())) {
                    NBTTagCompound root = CompressedStreamTools.readCompressed(fis);
                    if (root.contains("Data")) {
                        NBTTagCompound data = root.getCompound("Data");
                        if (data.contains("DayTime")) levelData.setDayTime(data.getLong("DayTime"));
                        if (data.contains("Time")) levelData.setGameTime(data.getLong("Time"));
                    }
                } catch (Exception ignored) {}
            }

            PocketHomeDimensionType dt = PocketHomeDimensionType.getOrRegister(ownerUuid, PocketHomeDimensionType.computeDimensionId(ownerUuid));
            WorldSavedDataStorage savedData = new WorldSavedDataStorage(storage);
            WorldServer serverLevel = new WorldServer(server, storage, savedData, levelData, dt, server.profiler).init();
            WorldBorder border = serverLevel.getWorldBorder();
            border.setCenter(0.0, 0.0);
            border.setTransition(PlatformGeometry.borderDiameterBlocks(cfg.getBorderRadiusChunks()));
            border.setDamagePerBlock(0.0);
            border.setWarningDistance(4);
            levelData.setSpawn(new BlockPos(0, cfg.getSpawnY(), 0));
            serverWorlds.put(dt, serverLevel);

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
        WorldServer level = world.serverLevel;
        IBlockState bedrock = Blocks.BEDROCK.getDefaultState();
        for (BlockCoordinate c : geom.allPlatformBlocks()) {
            BlockPos pos = new BlockPos(c.getX(), c.getY(), c.getZ());
            if (level.getBlockState(pos).getBlock() != Blocks.BEDROCK) level.setBlockState(pos, bedrock, 3);
        }
        if (!world.worldState.isInitialExtrasGenerated()) {
            for (ExtraBlockEntry entry : cfg.getExtraBlocks()) {
                ResourceLocation rl = ResourceLocation.tryCreate(entry.getBlockId());
                if (rl == null || !IRegistry.BLOCK.containsKey(rl)) {
                    PocketHomeMod.LOGGER.warn("[PocketHome] Extra block '{}' missing; skipping safely.", entry.getBlockId());
                    continue;
                }
                Block b = IRegistry.BLOCK.get(rl);
                if (b == null || (b == Blocks.AIR && !"minecraft:air".equals(entry.getBlockId()))) continue;
                int wy = PocketHomeConstants.PLATFORM_Y + entry.getHeightAboveBedrock();
                if (wy <= cfg.getMaxBuildHeight()) level.setBlockState(new BlockPos(entry.getRelativeX(), wy, entry.getRelativeZ()), b.getDefaultState(), 3);
            }
            world.worldState = world.worldState.markExtrasGenerated().withSavedDayTime(world.levelData.getDayTime());
            try { world.worldState.save(world.worldStateFile); } catch (IOException ignored) {}
        }
    }

    public void requestToggle(EntityPlayerMP player) {
        String currentDim = dimIdOf(player.getServerWorld());
        PlayerTeleportRecord rec = getOrLoadRecord(player.getUniqueID(), currentDim);
        TeleportRequestHandler.Action act = TeleportRequestHandler.resolveToggleAction(rec, currentDim);
        if (act == TeleportRequestHandler.Action.IGNORE_IN_PROGRESS) {
            player.sendMessage(new TextComponentString("[PocketHome] " + PocketHomeMessages.TELEPORT_ALREADY_PENDING_EN));
        } else if (act == TeleportRequestHandler.Action.RETURN_TO_SOURCE) {
            executeReturn(player, "hotkey");
        } else if (act == TeleportRequestHandler.Action.ENTER_OWN) {
            scheduleOrExecute(player, PendingTeleport.Direction.ENTER);
        } else {
            player.sendMessage(new TextComponentString("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN));
        }
    }

    private void scheduleOrExecute(EntityPlayerMP player, PendingTeleport.Direction dir) {
        if (dir == PendingTeleport.Direction.RETURN) { executeReturn(player, "hotkey"); return; }
        int delay = PocketHomeMod.CONFIG_STORE.getActiveConfig().getTeleportDelaySeconds();
        PendingTeleportManager.ScheduleResult res = pendingTeleports.scheduleOrCheck(
            player.getUniqueID(), dir, player.posX, player.posY, player.posZ, delay, serverTickCounter
        );
        if (res.getStatus() == PendingTeleportManager.ScheduleStatus.ALREADY_PENDING) {
            player.sendMessage(new TextComponentString("[PocketHome] " + PocketHomeMessages.TELEPORT_ALREADY_PENDING_EN));
        } else if (res.getStatus() == PendingTeleportManager.ScheduleStatus.SCHEDULED) {
            player.sendMessage(new TextComponentString("[PocketHome] " + String.format(PocketHomeMessages.TELEPORT_WARMUP_ENTER_EN, delay)));
        } else {
            executeEnterImmediate(player, player.getUniqueID());
        }
    }

    public void cancelPending(EntityPlayerMP player, CancelReason reason) {
        CancelReason cancelled = pendingTeleports.cancel(player.getUniqueID(), reason);
        if (cancelled != null) player.sendMessage(new TextComponentString("[PocketHome] " + cancelled.getDefaultEnglishMessage()));
    }

    public void executeEnterImmediate(EntityPlayerMP player, UUID targetOwnerUuid) {
        if (!PocketHomeAccessControl.canAccessWorld(player.getUniqueID(), targetOwnerUuid, player.hasPermissionLevel(2))) {
            player.sendMessage(new TextComponentString("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN));
            return;
        }
        String currentDim = dimIdOf(player.getServerWorld());
        if (PocketHomeConstants.isPocketHomeDimensionId(currentDim)) { executeReturn(player, "reenter_guard"); return; }
        PlayerTeleportRecord current = getOrLoadRecord(player.getUniqueID(), currentDim);
        ReturnPoint rp = new ReturnPoint(getCurrentWorldId(), currentDim, player.posX, player.posY, player.posZ, player.rotationYaw, player.rotationPitch, System.currentTimeMillis());
        String targetDim = PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor(targetOwnerUuid.toString());
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginEnter(current, currentDim, targetDim, rp, System.currentTimeMillis());
        if (!begin.isAccepted()) { player.sendMessage(new TextComponentString("[PocketHome] " + begin.getMessage())); return; }
        teleportRecords.put(player.getUniqueID(), begin.getRecord()); saveRecord(begin.getRecord());
        try {
            LoadedPocketWorld world = getOrCreateWorld(targetOwnerUuid);
            ensurePlatformAndOneTimeExtras(world);
            PocketHomeConfig cfg = PocketHomeMod.CONFIG_STORE.getActiveConfig();
            PlatformGeometry geom = cfg.getPlatformGeometry();
            player.teleport(world.serverLevel, geom.getCenterEntityX(), cfg.getSpawnY(), geom.getCenterEntityZ(), 0.0F, 0.0F);
            player.fallDistance = 0.0F;
            player.motionX = 0.0;
            player.motionY = 0.0;
            player.motionZ = 0.0;
            player.velocityChanged = true;
            player.connection.sendPacket(new SPacketEntityVelocity(player));
            player.connection.sendPacket(new SPacketWorldBorder(world.serverLevel.getWorldBorder(), SPacketWorldBorder.Action.INITIALIZE));
            player.connection.sendPacket(new SPacketTimeUpdate(world.serverLevel.getGameTime(), world.serverLevel.getDayTime(), world.serverLevel.getGameRules().getBoolean("doDaylightCycle")));

            TeleportStateMachine.TransitionResult done = TeleportStateMachine.completeEnter(begin.getRecord(), System.currentTimeMillis());
            teleportRecords.put(player.getUniqueID(), done.getRecord()); saveRecord(done.getRecord());
        } catch (Exception e) {
            TeleportStateMachine.TransitionResult abort = TeleportStateMachine.abortEnter(begin.getRecord(), e.getMessage(), System.currentTimeMillis());
            teleportRecords.put(player.getUniqueID(), abort.getRecord()); saveRecord(abort.getRecord());
            player.sendMessage(new TextComponentString("[PocketHome] Failed entering PocketHome: " + e.getMessage()));
        }
    }

    public void executeReturn(EntityPlayerMP player, String reason) {
        String currentDim = dimIdOf(player.getServerWorld());
        PlayerTeleportRecord current = getOrLoadRecord(player.getUniqueID(), currentDim);
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginReturn(current, currentDim, System.currentTimeMillis());
        if (!begin.isAccepted()) return;
        teleportRecords.put(player.getUniqueID(), begin.getRecord()); saveRecord(begin.getRecord());
        try {
            ReturnPoint rp = begin.getRecord().getReturnPoint();
            WorldServer target = null;
            boolean usedFallback = false;
            String missingDim = null;
            if (rp != null && !PocketHomeConstants.isPocketHomeDimensionId(rp.getSourceDimensionId())) {
                ResourceLocation rl = ResourceLocation.tryCreate(rp.getSourceDimensionId());
                if (rl != null) {
                    DimensionType dt = DimensionType.byName(rl);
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
            double vx = player.motionX, vz = player.motionZ;
            player.teleport(target, dx, dy, dz, yaw, pitch);
            player.fallDistance = 0.0F;
            player.motionX = vx;
            player.motionY = 0.0;
            player.motionZ = vz;
            player.velocityChanged = true;
            player.connection.sendPacket(new SPacketEntityVelocity(player));
            player.connection.sendPacket(new SPacketWorldBorder(target.getWorldBorder(), SPacketWorldBorder.Action.INITIALIZE));
            player.connection.sendPacket(new SPacketTimeUpdate(target.getGameTime(), target.getDayTime(), target.getGameRules().getBoolean("doDaylightCycle")));
            player.hurtResistantTime = 0;

            TeleportStateMachine.TransitionResult done = TeleportStateMachine.completeReturn(begin.getRecord(), System.currentTimeMillis());
            teleportRecords.put(player.getUniqueID(), done.getRecord()); saveRecord(done.getRecord());
            if (usedFallback) player.sendMessage(new TextComponentString("[PocketHome] " + String.format(PocketHomeMessages.FALLBACK_DIMENSION_MISSING_EN, missingDim)));
        } catch (Exception e) {
            TeleportStateMachine.TransitionResult abort = TeleportStateMachine.abortReturn(begin.getRecord(), e.getMessage(), System.currentTimeMillis());
            teleportRecords.put(player.getUniqueID(), abort.getRecord()); saveRecord(abort.getRecord());
        }
    }

    public void onServerTick() {
        serverTickCounter++;
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            CancelReason moved = pendingTeleports.checkMovement(player.getUniqueID(), player.posX, player.posY, player.posZ);
            if (moved != null) player.sendMessage(new TextComponentString("[PocketHome] " + moved.getDefaultEnglishMessage()));
            if (isPocketHomeLevel(player.getServerWorld())) {
                if (player.posY <= PocketHomeConstants.VOID_FALL_RETURN_Y) { executeReturn(player, "void_fall"); continue; }
                String dimId = dimIdOf(player.getServerWorld());
                if (!PocketHomeAccessControl.canEnterDimensionId(player.getUniqueID(), dimId, player.hasPermissionLevel(2))) {
                    player.sendMessage(new TextComponentString("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN));
                    executeReturn(player, "unauthorized_access_eviction");
                }
            }
        }
        for (PendingTeleport ready : pendingTeleports.drainReady(serverTickCounter)) {
            EntityPlayerMP player = server.getPlayerList().getPlayerByUUID(ready.getPlayerUuid());
            if (player != null) executeEnterImmediate(player, player.getUniqueID());
        }
    }

    public void saveAll() {
        for (LoadedPocketWorld w : loadedWorlds.values()) {
            try {
                w.serverLevel.saveAllChunks(true, null);
                w.storage.saveWorldInfo(w.levelData);
                w.worldState = w.worldState.withSavedDayTime(w.levelData.getDayTime());
                w.worldState.save(w.worldStateFile);
            } catch (Exception e) { PocketHomeMod.LOGGER.error("[PocketHome] Failed saving {}", w.ownerUuid, e); }
        }
    }

    public void shutdown() {
        saveAll();
        for (LoadedPocketWorld w : loadedWorlds.values()) {
            serverWorlds.remove(w.dimType);
            try { w.serverLevel.close(); } catch (Exception ignored) {}
        }
        loadedWorlds.clear();
        teleportRecords.clear();
        pendingTeleports.clear();
    }
}
