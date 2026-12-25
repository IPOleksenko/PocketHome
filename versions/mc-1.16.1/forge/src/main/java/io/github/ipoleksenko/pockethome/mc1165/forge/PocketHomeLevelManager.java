package io.github.ipoleksenko.pockethome.mc1165.forge;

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
import io.github.ipoleksenko.pockethome.mc1165.forge.mixin.MinecraftServerAccessor;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.network.play.server.SEntityVelocityPacket;
import net.minecraft.network.play.server.SUpdateTimePacket;
import net.minecraft.network.play.server.SWorldBorderPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RegistryKey;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.datafix.codec.DatapackCodec;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.vector.Vector3d;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DimensionType;
import net.minecraft.world.GameRules;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.listener.IChunkStatusListener;
import net.minecraft.world.gen.settings.DimensionGeneratorSettings;
import net.minecraft.world.server.ServerWorld;
import net.minecraft.world.storage.FolderName;
import net.minecraft.world.storage.SaveFormat;
import net.minecraft.world.storage.ServerWorldInfo;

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
    private static final RegistryKey<DimensionType> POCKET_DIM_TYPE_KEY = RegistryKey.func_240903_a_(
        Registry.DIMENSION_TYPE_KEY,
        new ResourceLocation(PocketHomeConstants.MOD_ID, "pockethome")
    );
    private static final RegistryKey<Biome> POCKET_BIOME_KEY = RegistryKey.func_240903_a_(
        Registry.BIOME_KEY,
        new ResourceLocation(PocketHomeConstants.MOD_ID, "pockethome")
    );

    private static final IChunkStatusListener NOOP_PROGRESS = new IChunkStatusListener() {
        @Override public void start(ChunkPos pos) {}
        @Override public void statusChanged(ChunkPos pos, ChunkStatus status) {}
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
        public final RegistryKey<World> levelKey;
        public final SaveFormat.LevelSave storageAccess;
        public final ServerWorldInfo levelData;
        public final ServerWorld serverLevel;
        public final Path worldDir;
        public final Path worldStateFile;
        public PocketHomeWorldState worldState;

        LoadedPocketWorld(UUID ownerUuid, RegistryKey<World> levelKey, SaveFormat.LevelSave storageAccess,
                          ServerWorldInfo levelData, ServerWorld serverLevel, Path worldDir, Path worldStateFile,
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
        Path worldRoot = server.func_240776_a_(FolderName.DOT).toAbsolutePath().normalize();
                this.savesRoot = worldRoot;
        this.pocketHomeRoot = PocketHomePaths.pocketHomeRoot(this.savesRoot);
        try {
            Files.createDirectories(this.pocketHomeRoot);
        } catch (IOException e) {
            PocketHomeMod.LOGGER.error("[PocketHome] Failed creating root directory {}", this.pocketHomeRoot, e);
        }
    }

    public Path getPocketHomeRoot() { return pocketHomeRoot; }
    public PendingTeleportManager getPendingTeleports() { return pendingTeleports; }
    public Map<UUID, LoadedPocketWorld> getLoadedWorlds() { return loadedWorlds; }

    public static RegistryKey<World> levelKeyFor(UUID ownerUuid) {
        return RegistryKey.func_240903_a_(
            Registry.WORLD_KEY,
            new ResourceLocation(PocketHomeConstants.MOD_ID, PocketHomeConstants.dimensionPathFor(ownerUuid.toString()))
        );
    }

    public static boolean isPocketHomeLevel(World level) {
        return level != null && PocketHomeConstants.isPocketHomeDimensionId(level.getDimensionKey().func_240901_a_().toString());
    }

    public String getCurrentWorldId() {
        return server.func_240776_a_(FolderName.DOT).toAbsolutePath().normalize().getFileName().toString();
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

            SaveFormat storageSource = new SaveFormat(pocketHomeRoot, pocketHomeRoot, server.getDataFixer());
            SaveFormat.LevelSave access = storageSource.getLevelSave(ownerUuid.toString());
            ((PocketHomeStorageMarker) access).pockethome$markAsPocketHomeRoot();

            GameRules rules = new GameRules();
            rules.get(GameRules.DO_MOB_SPAWNING).set(false, null);
            rules.get(GameRules.MOB_GRIEFING).set(false, null);
            rules.get(GameRules.DO_FIRE_TICK).set(false, null);
            rules.get(GameRules.DO_INSOMNIA).set(false, null);
            rules.get(GameRules.DO_DAYLIGHT_CYCLE).set(true, null);
            rules.get(GameRules.DO_WEATHER_CYCLE).set(false, null);
            rules.get(GameRules.DO_TRADER_SPAWNING).set(false, null);
            rules.get(GameRules.DO_PATROL_SPAWNING).set(false, null);
            rules.get(GameRules.KEEP_INVENTORY).set(true, null);

            WorldSettings settings = new WorldSettings(ownerUuid.toString(), GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, DatapackCodec.field_234880_a_);
            Registry<DimensionType> dimTypes = ((MinecraftServerAccessor) server).pockethome$getRegistryHolder().func_230520_a_();
            Registry<Biome> biomes = Registry.BIOME;
            DimensionGeneratorSettings wgs = DimensionGeneratorSettings.func_236210_a_();
            ServerWorldInfo levelData = new ServerWorldInfo(settings, wgs, Lifecycle.stable());
            levelData.setDayTime(worldState.getSavedDayTime());
            levelData.setGameTime(0L);
            levelData.setInitialized(true);

            Path levelDat = worldDir.resolve("level.dat");
            if (Files.exists(levelDat)) {
                try (FileInputStream fis = new FileInputStream(levelDat.toFile())) {
                    CompoundNBT root = CompressedStreamTools.readCompressed(fis);
                    if (root.contains("Data")) {
                        CompoundNBT data = root.getCompound("Data");
                        if (data.contains("DayTime")) levelData.setDayTime(data.getLong("DayTime"));
                        if (data.contains("Time")) levelData.setGameTime(data.getLong("Time"));
                    }
                } catch (Exception ignored) {}
            }

            DimensionType dimType = dimTypes.getValueForKey(POCKET_DIM_TYPE_KEY);
            if (dimType == null) dimType = DimensionType.func_236019_a_();
            Biome pocketBiome = biomes.getValueForKey(POCKET_BIOME_KEY);
            PocketHomeChunkGenerator generator = new PocketHomeChunkGenerator(pocketBiome);
            RegistryKey<World> levelKey = levelKeyFor(ownerUuid);

            MinecraftServerAccessor accessor = (MinecraftServerAccessor) server;
            ServerWorld serverLevel = new ServerWorld(
                server,
                accessor.pockethome$getExecutor(),
                access,
                levelData,
                levelKey,
                POCKET_DIM_TYPE_KEY,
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
            border.setTransition(PlatformGeometry.borderDiameterBlocks(cfg.getBorderRadiusChunks()));
            border.setDamagePerBlock(0.0);
            border.setWarningDistance(4);
            serverLevel.func_241124_a__(new BlockPos(0, cfg.getSpawnY(), 0));
            accessor.pockethome$getLevels().put(levelKey, serverLevel);

            LoadedPocketWorld loaded = new LoadedPocketWorld(ownerUuid, levelKey, access, levelData, serverLevel, worldDir, worldStateFile, worldState);
            loadedWorlds.put(ownerUuid, loaded);
            PocketHomeMod.LOGGER.info("[PocketHome] Loaded isolated personal world {} at {} (dayTime={})", levelKey.func_240901_a_(), worldDir, levelData.getDayTime());
            return loaded;
        } catch (Exception e) {
            PocketHomeMod.LOGGER.error("[PocketHome] Failed creating/loading PocketHome for {}", ownerUuid, e);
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
            if (level.getBlockState(pos).getBlock() != Blocks.BEDROCK) {
                level.setBlockState(pos, bedrock, 3);
            }
        }
        if (!world.worldState.isInitialExtrasGenerated()) {
            for (ExtraBlockEntry entry : cfg.getExtraBlocks()) {
                Optional<Block> opt = Registry.BLOCK.getValue(new ResourceLocation(entry.getBlockId()));
                if (!opt.isPresent() || (opt.get() == Blocks.AIR && !"minecraft:air".equals(entry.getBlockId()))) {
                    PocketHomeMod.LOGGER.warn("[PocketHome] Extra block '{}' missing; skipping safely.", entry.getBlockId());
                    continue;
                }
                int wy = PocketHomeConstants.PLATFORM_Y + entry.getHeightAboveBedrock();
                if (wy <= cfg.getMaxBuildHeight()) {
                    level.setBlockState(new BlockPos(entry.getRelativeX(), wy, entry.getRelativeZ()), opt.get().getDefaultState(), 3);
                }
            }
            world.worldState = world.worldState.markExtrasGenerated().withSavedDayTime(world.levelData.getDayTime());
            try { world.worldState.save(world.worldStateFile); } catch (IOException ignored) {}
        }
    }

    public void requestToggle(ServerPlayerEntity player) {
        String currentDim = player.getServerWorld().getDimensionKey().func_240901_a_().toString();
        PlayerTeleportRecord rec = getOrLoadRecord(player.getUniqueID(), currentDim);
        TeleportRequestHandler.Action act = TeleportRequestHandler.resolveToggleAction(rec, currentDim);
        if (act == TeleportRequestHandler.Action.IGNORE_IN_PROGRESS) {
            player.sendMessage(new StringTextComponent("[PocketHome] " + PocketHomeMessages.TELEPORT_ALREADY_PENDING_EN), player.getUniqueID());
        } else if (act == TeleportRequestHandler.Action.RETURN_TO_SOURCE) {
            scheduleOrExecute(player, PendingTeleport.Direction.RETURN);
        } else if (act == TeleportRequestHandler.Action.ENTER_OWN) {
            scheduleOrExecute(player, PendingTeleport.Direction.ENTER);
        }
    }

    private void scheduleOrExecute(ServerPlayerEntity player, PendingTeleport.Direction dir) {
        if (dir == PendingTeleport.Direction.RETURN) {
            executeReturn(player, "hotkey");
            return;
        }
        int delay = PocketHomeMod.CONFIG_STORE.getActiveConfig().getTeleportDelaySeconds();
        PendingTeleportManager.ScheduleResult res = pendingTeleports.scheduleOrCheck(
            player.getUniqueID(), dir, player.getPosX(), player.getPosY(), player.getPosZ(), delay, serverTickCounter
        );
        if (res.getStatus() == PendingTeleportManager.ScheduleStatus.EXECUTE_NOW) {
            executeEnterImmediate(player, player.getUniqueID());
        } else if (res.getStatus() == PendingTeleportManager.ScheduleStatus.SCHEDULED) {
            player.sendMessage(new StringTextComponent("[PocketHome] " + String.format(PocketHomeMessages.TELEPORT_WARMUP_ENTER_EN, delay)), player.getUniqueID());
        }
    }

    public void cancelPending(ServerPlayerEntity player, CancelReason reason) {
        CancelReason c = pendingTeleports.cancel(player.getUniqueID(), reason);
        if (c != null) player.sendMessage(new StringTextComponent("[PocketHome] " + c.getDefaultEnglishMessage()), player.getUniqueID());
    }

    public void executeEnterImmediate(ServerPlayerEntity player, UUID targetOwnerUuid) {
        UUID actor = player.getUniqueID();
        if (!PocketHomeAccessControl.canAccessWorld(actor, targetOwnerUuid, player.hasPermissionLevel(2))) {
            player.sendMessage(new StringTextComponent("[PocketHome] " + PocketHomeMessages.ACCESS_DENIED_EN), actor);
            return;
        }
        String currentDim = player.getServerWorld().getDimensionKey().func_240901_a_().toString();
        if (PocketHomeConstants.isPocketHomeDimensionId(currentDim)) {
            executeReturn(player, "reenter_guard");
            return;
        }
        ReturnPoint rp = new ReturnPoint(getCurrentWorldId(), currentDim, player.getPosX(), player.getPosY(), player.getPosZ(), player.rotationYaw, player.rotationPitch, System.currentTimeMillis());
        String targetDim = PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor(targetOwnerUuid.toString());
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginEnter(getOrLoadRecord(actor, currentDim), currentDim, targetDim, rp, System.currentTimeMillis());
        if (!begin.isAccepted()) return;
        teleportRecords.put(actor, begin.getRecord());
        saveRecord(begin.getRecord());

        try {
            LoadedPocketWorld world = getOrCreateWorld(targetOwnerUuid);
            ensurePlatformAndOneTimeExtras(world);
            sendRegisterDimension(player, world.levelKey.func_240901_a_());
            PocketHomeConfig cfg = PocketHomeMod.CONFIG_STORE.getActiveConfig();
            PlatformGeometry geom = cfg.getPlatformGeometry();
            player.teleport(world.serverLevel, geom.getCenterEntityX(), cfg.getSpawnY(), geom.getCenterEntityZ(), 0.0F, 0.0F);
            player.fallDistance = 0.0F;
            player.setMotion(Vector3d.ZERO);
            player.connection.sendPacket(new SEntityVelocityPacket(player));
            player.connection.sendPacket(new SWorldBorderPacket(world.serverLevel.getWorldBorder(), SWorldBorderPacket.Action.INITIALIZE));
            player.connection.sendPacket(new SUpdateTimePacket(world.serverLevel.getGameTime(), world.serverLevel.getDayTime(), world.serverLevel.getGameRules().getBoolean(GameRules.DO_DAYLIGHT_CYCLE)));
            TeleportStateMachine.TransitionResult done = TeleportStateMachine.completeEnter(begin.getRecord(), System.currentTimeMillis());
            teleportRecords.put(actor, done.getRecord());
            saveRecord(done.getRecord());
        } catch (Exception e) {
            teleportRecords.put(actor, TeleportStateMachine.abortEnter(begin.getRecord(), e.getMessage(), System.currentTimeMillis()).getRecord());
            PocketHomeMod.LOGGER.error("[PocketHome] Enter failed for {}", actor, e);
        }
    }

    public void executeReturn(ServerPlayerEntity player, String reason) {
        UUID uuid = player.getUniqueID();
        String currentDim = player.getServerWorld().getDimensionKey().func_240901_a_().toString();
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginReturn(getOrLoadRecord(uuid, currentDim), currentDim, System.currentTimeMillis());
        if (!begin.isAccepted()) return;
        ReturnPoint rp = begin.getRecord().getReturnPoint();
        ServerWorld target = null;
        boolean fallback = true;
        if (rp != null && !PocketHomeConstants.isPocketHomeDimensionId(rp.getSourceDimensionId())) {
            ResourceLocation src = ResourceLocation.tryCreate(rp.getSourceDimensionId());
            if (src != null) {
                target = server.getWorld(RegistryKey.func_240903_a_(Registry.WORLD_KEY, src));
                if (target != null) fallback = false;
            }
        }
        if (fallback || target == null) target = server.func_241755_D_();
        BlockPos sp = target.getSpawnPoint();
        double dx = fallback ? sp.getX() + 0.5 : rp.getX();
        double dy = fallback ? sp.getY() + 1.0 : rp.getY();
        double dz = fallback ? sp.getZ() + 0.5 : rp.getZ();
        float yaw = fallback ? 0.0F : rp.getYaw();
        float pitch = fallback ? 0.0F : rp.getPitch();

        player.fallDistance = 0.0F;
        player.teleport(target, dx, dy, dz, yaw, pitch);
        player.fallDistance = 0.0F;
        player.setMotion(player.getMotion().x, 0.0, player.getMotion().z);
        player.connection.sendPacket(new SEntityVelocityPacket(player));
        player.connection.sendPacket(new SWorldBorderPacket(target.getWorldBorder(), SWorldBorderPacket.Action.INITIALIZE));
        player.connection.sendPacket(new SUpdateTimePacket(target.getGameTime(), target.getDayTime(), target.getGameRules().getBoolean(GameRules.DO_DAYLIGHT_CYCLE)));
        player.hurtResistantTime = 0;

        TeleportStateMachine.TransitionResult done = TeleportStateMachine.completeReturn(begin.getRecord(), System.currentTimeMillis());
        teleportRecords.put(uuid, done.getRecord());
        saveRecord(done.getRecord());
        if (fallback) {
            player.sendMessage(new StringTextComponent("[PocketHome] " + String.format(PocketHomeMessages.FALLBACK_DIMENSION_MISSING_EN, rp == null ? "<missing>" : rp.getSourceDimensionId())), uuid);
        }
    }

    private void sendRegisterDimension(ServerPlayerEntity player, ResourceLocation dimId) {
        PocketHomeNetworking.sendRegisterDimension(player, dimId);
    }

    public void onServerTick() {
        serverTickCounter++;
        for (ServerPlayerEntity p : server.getPlayerList().getPlayers()) {
            CancelReason moved = pendingTeleports.checkMovement(p.getUniqueID(), p.getPosX(), p.getPosY(), p.getPosZ());
            if (moved != null) p.sendMessage(new StringTextComponent("[PocketHome] " + moved.getDefaultEnglishMessage()), p.getUniqueID());
            if (isPocketHomeLevel(p.getServerWorld()) && p.getPosY() <= PocketHomeConstants.VOID_FALL_RETURN_Y) {
                executeReturn(p, "void_fall");
            }
        }
        for (PendingTeleport ready : pendingTeleports.drainReady(serverTickCounter)) {
            ServerPlayerEntity p = server.getPlayerList().getPlayerByUUID(ready.getPlayerUuid());
            if (p != null) {
                if (ready.getDirection() == PendingTeleport.Direction.ENTER) executeEnterImmediate(p, p.getUniqueID());
                else executeReturn(p, "warmup_complete");
            }
        }
        if (serverTickCounter % 20L == 0L) {
            for (LoadedPocketWorld w : loadedWorlds.values()) {
                SUpdateTimePacket pkt = new SUpdateTimePacket(w.serverLevel.getGameTime(), w.serverLevel.getDayTime(), w.serverLevel.getGameRules().getBoolean(GameRules.DO_DAYLIGHT_CYCLE));
                for (ServerPlayerEntity p : w.serverLevel.getPlayers()) p.connection.sendPacket(pkt);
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
                w.storageAccess.saveLevel(((MinecraftServerAccessor) server).pockethome$getRegistryHolder(), w.levelData);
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
