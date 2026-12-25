package io.github.ipoleksenko.pockethome.core.teleport;

import java.util.UUID;

/**
 * Represents an in-progress server-side teleport countdown for a specific player UUID.
 */
public final class PendingTeleport {
    public enum Direction {
        ENTER,
        RETURN
    }

    private final UUID playerUuid;
    private final Direction direction;
    private final double startX;
    private final double startY;
    private final double startZ;
    private final long startTick;
    private final long executeAtTick;

    public PendingTeleport(
        UUID playerUuid,
        Direction direction,
        double startX,
        double startY,
        double startZ,
        long startTick,
        long executeAtTick
    ) {
        this.playerUuid = playerUuid;
        this.direction = direction;
        this.startX = startX;
        this.startY = startY;
        this.startZ = startZ;
        this.startTick = startTick;
        this.executeAtTick = executeAtTick;
    }

    public UUID getPlayerUuid() {
        return playerUuid;
    }

    public Direction getDirection() {
        return direction;
    }

    public double getStartX() {
        return startX;
    }

    public double getStartY() {
        return startY;
    }

    public double getStartZ() {
        return startZ;
    }

    public long getStartTick() {
        return startTick;
    }

    public long getExecuteAtTick() {
        return executeAtTick;
    }

    public boolean isReady(long currentTick) {
        return currentTick >= executeAtTick;
    }

    public int remainingSeconds(long currentTick) {
        long remTicks = Math.max(0L, executeAtTick - currentTick);
        return (int) ((remTicks + 19L) / 20L);
    }
}
