package io.github.ipoleksenko.pockethome.core.runtime;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.ExtraBlockEntry;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.geometry.BlockCoordinate;
import io.github.ipoleksenko.pockethome.core.geometry.PlatformGeometry;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single shared PocketHome runtime engine used across all Minecraft eras and mod loaders.
 *
 * Centralizes:
 * - Isolated per-UUID world state & directory layout ({@code saves/PocketHome/<UUID>/})
 * - State-machine anti-softlock guards (OUTSIDE / ENTERING / INSIDE / RETURNING)
 * - Enter-only warmup delay (default 0) and immediate return
 * - Warmup cancellation (movement ignores yaw/pitch; attack/interact/item/damage cancel)
 * - Void-fall automatic return at {@code Y <= -5} sharing the exact hotkey return path
 * - Real world-border clamping around {@code (0, 0)}
 * - Y=0 bedrock-only restoration on every entry + one-time extra blocks with missing-ID safety
 * - Independent daylight time persistence per personal world
 * - Safe fallback to overworld spawn when the original modded dimension was removed
 * - Centralized protection policy checks for blocks, height, damage, hunger, beds, mobs, and explosions
 */
public final class PocketHomeRuntime<W, P> {
    private final PlatformAdapter<W, P> adapter;
    private final PocketHomeConfigStore configStore;
    private final Path savesRoot;
    private final String logTag;

    private final Map<UUID, W> pocketWorlds = new ConcurrentHashMap<UUID, W>();
    private final Map<UUID, PocketHomeWorldState> worldStates = new ConcurrentHashMap<UUID, PocketHomeWorldState>();
    private final Map<UUID, PlayerTeleportRecord> records = new ConcurrentHashMap<UUID, PlayerTeleportRecord>();
    private final PendingTeleportManager pendingTeleports = new PendingTeleportManager();

    private final ThreadLocal<Boolean> restoringPlatform = new ThreadLocal<Boolean>() {
        @Override
        protected Boolean initialValue() {
            return Boolean.FALSE;
        }
    };

    private long tickCounter;
    private volatile boolean stopped;

    public PocketHomeRuntime(
        PlatformAdapter<W, P> adapter,
        PocketHomeConfigStore configStore,
        Path savesRoot,
        String logTag
    ) {
        this.adapter = adapter;
        this.configStore = configStore;
        this.savesRoot = savesRoot.toAbsolutePath().normalize();
        this.logTag = logTag;
        this.configStore.lockForActiveWorld();
    }

    public PocketHomeConfig getActiveConfig() {
        return this.configStore.getActiveConfig();
    }

    public Path getSavesRoot() {
        return this.savesRoot;
    }

    public Path getPlayerWorldDir(UUID owner) {
        return PocketHomePaths.playerWorldDir(this.savesRoot, owner);
    }

    public W getLoadedPocketWorld(UUID owner) {
        return this.pocketWorlds.get(owner);
    }

    public boolean isRestoringPlatform() {
        return Boolean.TRUE.equals(this.restoringPlatform.get());
    }

    public boolean hasPendingTeleport(UUID playerUuid) {
        return this.pendingTeleports.hasPending(playerUuid);
    }

    public void shutdown() {
        if (this.stopped) {
            return;
        }
        this.stopped = true;
        saveAll(true);
        this.pocketWorlds.clear();
        this.worldStates.clear();
        this.records.clear();
        this.pendingTeleports.clear();
        this.configStore.unlockAfterWorldStopped();
    }

    private PlayerTeleportRecord getOrLoadRecord(UUID uuid, String currentDim) {
        PlayerTeleportRecord rec = this.records.get(uuid);
        if (rec != null) {
            return rec;
        }
        Path file = PocketHomePaths.returnStateFile(this.savesRoot, uuid);
        PlayerTeleportRecord loaded = null;
        if (Files.exists(file)) {
            try {
                Map<String, Object> map = MiniJson.parseObject(
                    new String(Files.readAllBytes(file), StandardCharsets.UTF_8)
                );
                loaded = PlayerTeleportRecord.fromMap(map, uuid, System.currentTimeMillis());
            } catch (Exception e) {
                System.err.println("[" + this.logTag + "] Failed reading return state: " + e.getMessage());
            }
        }
        rec = TeleportStateMachine.recoverAfterJoinOrCrash(loaded, uuid, currentDim, System.currentTimeMillis());
        this.records.put(uuid, rec);
        saveRecord(rec);
        return rec;
    }

    private void saveRecord(PlayerTeleportRecord record) {
        try {
            Path file = PocketHomePaths.returnStateFile(this.savesRoot, record.getPlayerUuid());
            Files.createDirectories(file.getParent());
            Files.write(file, (MiniJson.stringify(record.toMap()) + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            System.err.println("[" + this.logTag + "] Failed writing return state: " + e.getMessage());
        }
    }

    public W getOrCreatePocketWorld(UUID owner) {
        W existing = this.pocketWorlds.get(owner);
        if (existing != null) {
            return existing;
        }
        PocketHomeConfig cfg = getActiveConfig();
        Path playerDir = getPlayerWorldDir(owner);
        try {
            Files.createDirectories(playerDir.resolve("data"));
        } catch (IOException e) {
            throw new IllegalStateException("[" + this.logTag + "] Failed creating directory " + playerDir, e);
        }
        Path stateFile = PocketHomePaths.worldStateFile(this.savesRoot, owner);
        PocketHomeWorldState state;
        try {
            state = PocketHomeWorldState.loadOrCreate(
                stateFile, owner, cfg.getPlatformSize(), cfg.getMaxBuildHeight(),
                cfg.getBorderRadiusChunks(), System.currentTimeMillis()
            );
        } catch (IOException e) {
            throw new IllegalStateException("[" + this.logTag + "] Failed loading world state " + stateFile, e);
        }
        this.worldStates.put(owner, state);

        W world = this.adapter.getOrCreatePocketWorld(owner, state.getSavedDayTime(), cfg);
        this.pocketWorlds.put(owner, world);
        return world;
    }

    public void requestToggle(P player) {
        UUID uuid = this.adapter.getPlayerUuid(player);
        String curDim = this.adapter.getCurrentDimensionKey(player);
        PlayerTeleportRecord rec = getOrLoadRecord(uuid, curDim);
        TeleportRequestHandler.Action action = TeleportRequestHandler.resolveToggleAction(rec, curDim);
        if (action == TeleportRequestHandler.Action.IGNORE_IN_PROGRESS) {
            this.adapter.sendMessage(player, PocketHomeMessages.TELEPORT_ALREADY_PENDING_EN);
        } else if (action == TeleportRequestHandler.Action.RETURN_TO_SOURCE) {
            executeReturn(player, "toggle");
        } else if (action == TeleportRequestHandler.Action.ENTER_OWN) {
            int delay = getActiveConfig().getTeleportDelaySeconds();
            PendingTeleportManager.ScheduleResult res = this.pendingTeleports.scheduleOrCheck(
                uuid, PendingTeleport.Direction.ENTER,
                this.adapter.getX(player), this.adapter.getY(player), this.adapter.getZ(player),
                delay, this.tickCounter
            );
            if (res.getStatus() == PendingTeleportManager.ScheduleStatus.EXECUTE_NOW) {
                executeEnter(player);
            } else if (res.getStatus() == PendingTeleportManager.ScheduleStatus.SCHEDULED) {
                this.adapter.sendMessage(player, String.format(PocketHomeMessages.TELEPORT_WARMUP_ENTER_EN, delay));
            }
        }
    }

    public boolean cancelPending(P player, CancelReason reason) {
        if (player == null) {
            return false;
        }
        CancelReason cancelled = this.pendingTeleports.cancel(this.adapter.getPlayerUuid(player), reason);
        if (cancelled != null) {
            this.adapter.sendMessage(player, cancelled.getDefaultEnglishMessage());
            return true;
        }
        return false;
    }

    public boolean executeEnter(P player) {
        UUID owner = this.adapter.getPlayerUuid(player);
        String curDim = this.adapter.getCurrentDimensionKey(player);
        String targetDim = PocketHomeConstants.MOD_ID + ":" + PocketHomeConstants.dimensionPathFor(owner.toString());
        if (curDim.equals(targetDim)) {
            return executeReturn(player, "reenter_guard");
        }
        ReturnPoint rp = new ReturnPoint(
            this.adapter.getSourceWorldId(),
            curDim,
            this.adapter.getX(player),
            this.adapter.getY(player),
            this.adapter.getZ(player),
            this.adapter.getYaw(player),
            this.adapter.getPitch(player),
            System.currentTimeMillis()
        );
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginEnter(
            getOrLoadRecord(owner, curDim), curDim, targetDim, rp, System.currentTimeMillis()
        );
        if (!begin.isAccepted()) {
            return false;
        }
        this.records.put(owner, begin.getRecord());
        saveRecord(begin.getRecord());

        try {
            PocketHomeConfig cfg = getActiveConfig();
            W dest = getOrCreatePocketWorld(owner);
            ensurePlatformAndOneTimeExtras(dest, owner, cfg);
            PlatformGeometry geom = cfg.getPlatformGeometry();
            int spawnY = cfg.getSpawnY();
            this.adapter.teleportToWorld(player, dest, geom.getCenterEntityX(), spawnY, geom.getCenterEntityZ(), 0.0F, 0.0F);

            PlayerTeleportRecord done = TeleportStateMachine.completeEnter(
                begin.getRecord(), System.currentTimeMillis()
            ).getRecord();
            this.records.put(owner, done);
            saveRecord(done);
            return true;
        } catch (Throwable t) {
            PlayerTeleportRecord aborted = TeleportStateMachine.abortEnter(
                begin.getRecord(), t.getMessage(), System.currentTimeMillis()
            ).getRecord();
            this.records.put(owner, aborted);
            saveRecord(aborted);
            this.adapter.sendMessage(player, "Failed entering PocketHome: " + t.getMessage());
            t.printStackTrace();
            return false;
        }
    }

    public boolean executeReturn(P player, String reason) {
        UUID owner = this.adapter.getPlayerUuid(player);
        String curDim = this.adapter.getCurrentDimensionKey(player);
        TeleportStateMachine.TransitionResult begin = TeleportStateMachine.beginReturn(
            getOrLoadRecord(owner, curDim), curDim, System.currentTimeMillis()
        );
        if (!begin.isAccepted()) {
            return false;
        }

        ReturnPoint rp = begin.getRecord().getReturnPoint();
        boolean fallback = false;
        W dest = null;
        if (rp != null && rp.getSourceDimensionId() != null) {
            dest = this.adapter.resolveSourceWorld(rp.getSourceWorldId(), rp.getSourceDimensionId());
        }
        if (dest == null) {
            dest = this.adapter.getDefaultOverworld();
            fallback = true;
        }

        double[] spawn = this.adapter.getWorldSpawn(dest);
        double dx = (rp == null || fallback) ? spawn[0] : rp.getX();
        double dy = (rp == null || fallback) ? spawn[1] : rp.getY();
        double dz = (rp == null || fallback) ? spawn[2] : rp.getZ();
        float yaw = (rp == null || fallback) ? 0.0F : rp.getYaw();
        float pitch = (rp == null || fallback) ? 0.0F : rp.getPitch();

        this.adapter.teleportToWorld(player, dest, dx, dy, dz, yaw, pitch);

        PlayerTeleportRecord done = TeleportStateMachine.completeReturn(
            begin.getRecord(), System.currentTimeMillis()
        ).getRecord();
        this.records.put(owner, done);
        saveRecord(done);
        if (fallback) {
            this.adapter.sendMessage(
                player,
                String.format(
                    PocketHomeMessages.FALLBACK_DIMENSION_MISSING_EN,
                    rp == null ? "<missing>" : rp.getSourceDimensionId()
                )
            );
        }
        System.out.println("[" + this.logTag + "] Returned via '" + reason + "'" + (fallback ? " (fallback)" : ""));
        return true;
    }

    public void ensurePlatformAndOneTimeExtras(W world, UUID owner, PocketHomeConfig cfg) {
        PlatformGeometry geom = cfg.getPlatformGeometry();
        this.restoringPlatform.set(Boolean.TRUE);
        try {
            // Strictly restore ONLY the Y=0 bedrock layer — never overwrite player builds above Y=0.
            for (BlockCoordinate c : geom.allPlatformBlocks()) {
                if (!this.adapter.isBedrock(world, c.getX(), c.getY(), c.getZ())) {
                    this.adapter.setBedrock(world, c.getX(), c.getY(), c.getZ());
                }
            }
            PocketHomeWorldState state = this.worldStates.get(owner);
            if (state != null && !state.isInitialExtrasGenerated()) {
                for (ExtraBlockEntry entry : cfg.getExtraBlocks()) {
                    int wy = PocketHomeConstants.PLATFORM_Y + entry.getHeightAboveBedrock();
                    if (wy <= cfg.getMaxBuildHeight()) {
                        boolean placed = this.adapter.placeExtraBlock(world, entry, wy);
                        if (!placed) {
                            System.err.println(
                                "[" + this.logTag + "] Extra block '" + entry.getBlockId()
                                    + "' missing or unsupported; skipping safely."
                            );
                        }
                    }
                }
                state = state.markExtrasGenerated().withSavedDayTime(this.adapter.getDayTime(world));
                this.worldStates.put(owner, state);
                try {
                    state.save(PocketHomePaths.worldStateFile(this.savesRoot, owner));
                } catch (IOException e) {
                    System.err.println("[" + this.logTag + "] Failed saving world state: " + e.getMessage());
                }
            }
        } finally {
            this.restoringPlatform.set(Boolean.FALSE);
        }
    }

    public void onTick(boolean tickPocketWorlds) {
        this.tickCounter++;
        if (tickPocketWorlds) {
            for (W world : this.pocketWorlds.values()) {
                try {
                    this.adapter.tickWorld(world);
                } catch (Throwable t) {
                    System.err.println("[" + this.logTag + "] World tick error: " + t.getMessage());
                }
            }
        }

        PocketHomeConfig cfg = getActiveConfig();
        double halfBorder = PlatformGeometry.borderDiameterBlocks(cfg.getBorderRadiusChunks()) / 2.0 - 0.5;
        for (P player : this.adapter.getOnlinePlayers()) {
            UUID uuid = this.adapter.getPlayerUuid(player);
            double px = this.adapter.getX(player);
            double py = this.adapter.getY(player);
            double pz = this.adapter.getZ(player);
            CancelReason moved = this.pendingTeleports.checkMovement(uuid, px, py, pz);
            if (moved != null) {
                this.adapter.sendMessage(player, moved.getDefaultEnglishMessage());
            }
            String dimKey = this.adapter.getCurrentDimensionKey(player);
            if (dimKey != null && dimKey.startsWith(PocketHomeConstants.MOD_ID + ":")) {
                if (py <= PocketHomeConstants.VOID_FALL_RETURN_Y) {
                    executeReturn(player, "void_fall");
                    continue;
                }
                double cx = Math.max(-halfBorder, Math.min(halfBorder, px));
                double cz = Math.max(-halfBorder, Math.min(halfBorder, pz));
                if (cx != px || cz != pz) {
                    this.adapter.clampPlayerPosition(player, cx, py, cz);
                }
            }
        }

        for (PendingTeleport ready : this.pendingTeleports.drainReady(this.tickCounter)) {
            for (P player : this.adapter.getOnlinePlayers()) {
                if (this.adapter.getPlayerUuid(player).equals(ready.getPlayerUuid())) {
                    if (ready.getDirection() == PendingTeleport.Direction.ENTER) {
                        executeEnter(player);
                    } else {
                        executeReturn(player, "warmup");
                    }
                    break;
                }
            }
        }
    }

    public void saveAll(boolean force) {
        for (Map.Entry<UUID, W> entry : this.pocketWorlds.entrySet()) {
            UUID owner = entry.getKey();
            W world = entry.getValue();
            try {
                this.adapter.saveWorld(world, force);
                PocketHomeWorldState state = this.worldStates.get(owner);
                if (state != null) {
                    state = state.withSavedDayTime(this.adapter.getDayTime(world));
                    this.worldStates.put(owner, state);
                    state.save(PocketHomePaths.worldStateFile(this.savesRoot, owner));
                }
            } catch (Exception e) {
                System.err.println("[" + this.logTag + "] Save error for " + owner + ": " + e.getMessage());
            }
        }
    }

    public boolean shouldProtectBlockWrite(W world, int x, int y, int z) {
        if (isRestoringPlatform() || !this.adapter.isPocketWorld(world)) {
            return false;
        }
        return PocketHomeProtectionPolicy.shouldProtectBedrockBlock(x, y, z, getActiveConfig());
    }

    public boolean isAboveMaxBuild(W world, int y) {
        if (isRestoringPlatform() || !this.adapter.isPocketWorld(world)) {
            return false;
        }
        return PocketHomeProtectionPolicy.isAboveMaxBuildHeight(y, getActiveConfig());
    }
}
