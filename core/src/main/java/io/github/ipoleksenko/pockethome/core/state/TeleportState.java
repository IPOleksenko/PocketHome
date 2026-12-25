package io.github.ipoleksenko.pockethome.core.state;

/**
 * Controlled finite states for PocketHome teleportation to prevent softlocks and re-entrant loops.
 */
public enum TeleportState {
    OUTSIDE,
    ENTERING,
    INSIDE,
    RETURNING
}
