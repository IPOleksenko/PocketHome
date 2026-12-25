package io.github.ipoleksenko.pockethome.core.teleport;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative warmup manager for delayed teleports.
 * Camera rotation (yaw/pitch) is intentionally ignored when checking movement.
 */
public final class PendingTeleportManager {
    private final Map<UUID, PendingTeleport> pending = new ConcurrentHashMap<UUID, PendingTeleport>();

    /**
     * Schedules a pending teleport. Returns null if delaySeconds <= 0 (execute immediately)
     * or if a pending teleport for this player is already active (duplicate request ignored).
     */
    public synchronized ScheduleResult scheduleOrCheck(
        UUID playerUuid,
        PendingTeleport.Direction direction,
        double x,
        double y,
        double z,
        int delaySeconds,
        long currentTick
    ) {
        if (pending.containsKey(playerUuid)) {
            return new ScheduleResult(ScheduleStatus.ALREADY_PENDING, pending.get(playerUuid));
        }
        // Warmup delay applies strictly when entering PocketHome; returning to the source world is always immediate.
        if (direction == PendingTeleport.Direction.RETURN || delaySeconds <= 0) {
            return new ScheduleResult(ScheduleStatus.EXECUTE_NOW, null);
        }
        long ticks = delaySeconds * 20L;
        PendingTeleport pt = new PendingTeleport(playerUuid, direction, x, y, z, currentTick, currentTick + ticks);
        pending.put(playerUuid, pt);
        return new ScheduleResult(ScheduleStatus.SCHEDULED, pt);
    }

    public boolean hasPending(UUID playerUuid) {
        return pending.containsKey(playerUuid);
    }

    public PendingTeleport get(UUID playerUuid) {
        return pending.get(playerUuid);
    }

    /**
     * Cancels a pending teleport if the player moved beyond {@link PocketHomeConstants#MOVEMENT_CANCEL_DISTANCE_SQ}.
     * Rotation-only updates (same x, y, z) never cancel.
     */
    public synchronized CancelReason checkMovement(UUID playerUuid, double x, double y, double z) {
        PendingTeleport pt = pending.get(playerUuid);
        if (pt == null) {
            return null;
        }
        double dx = x - pt.getStartX();
        double dy = y - pt.getStartY();
        double dz = z - pt.getStartZ();
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq > PocketHomeConstants.MOVEMENT_CANCEL_DISTANCE_SQ) {
            pending.remove(playerUuid);
            return CancelReason.MOVED;
        }
        return null;
    }

    public synchronized CancelReason cancel(UUID playerUuid, CancelReason reason) {
        PendingTeleport removed = pending.remove(playerUuid);
        return removed == null ? null : reason;
    }

    public synchronized void remove(UUID playerUuid) {
        pending.remove(playerUuid);
    }

    public synchronized void clear() {
        pending.clear();
    }

    /**
     * Returns and removes all pending teleports whose warmup has elapsed by {@code currentTick}.
     */
    public synchronized List<PendingTeleport> drainReady(long currentTick) {
        if (pending.isEmpty()) {
            return Collections.emptyList();
        }
        List<PendingTeleport> ready = new ArrayList<PendingTeleport>();
        Iterator<Map.Entry<UUID, PendingTeleport>> it = pending.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, PendingTeleport> entry = it.next();
            if (entry.getValue().isReady(currentTick)) {
                ready.add(entry.getValue());
                it.remove();
            }
        }
        return ready;
    }

    public enum ScheduleStatus {
        EXECUTE_NOW,
        SCHEDULED,
        ALREADY_PENDING
    }

    public static final class ScheduleResult {
        private final ScheduleStatus status;
        private final PendingTeleport pendingTeleport;

        public ScheduleResult(ScheduleStatus status, PendingTeleport pendingTeleport) {
            this.status = status;
            this.pendingTeleport = pendingTeleport;
        }

        public ScheduleStatus getStatus() {
            return status;
        }

        public PendingTeleport getPendingTeleport() {
            return pendingTeleport;
        }
    }
}
