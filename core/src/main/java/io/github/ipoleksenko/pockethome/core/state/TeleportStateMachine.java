package io.github.ipoleksenko.pockethome.core.state;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;

import java.util.UUID;

/**
 * Strict, anti-softlock state machine controlling PocketHome enter/return transitions.
 *
 * Guarantees:
 * - Never saves a PocketHome dimension as a return point.
 * - Never overwrites an existing return point while INSIDE or ENTERING.
 * - Never starts duplicate ENTERING or RETURNING transitions.
 * - Recovers cleanly after crashes or interrupted teleports left in ENTERING / RETURNING.
 */
public final class TeleportStateMachine {

    public static final class TransitionResult {
        private final boolean accepted;
        private final PlayerTeleportRecord record;
        private final String message;

        public TransitionResult(boolean accepted, PlayerTeleportRecord record, String message) {
            this.accepted = accepted;
            this.record = record;
            this.message = message;
        }

        public boolean isAccepted() {
            return accepted;
        }

        public PlayerTeleportRecord getRecord() {
            return record;
        }

        public String getMessage() {
            return message;
        }
    }

    private TeleportStateMachine() {
    }

    /**
     * Begins entering PocketHome. Rejects if already INSIDE, ENTERING, RETURNING, or if current
     * dimension is already a PocketHome dimension.
     */
    public static TransitionResult beginEnter(
        PlayerTeleportRecord current,
        String currentDimensionId,
        String targetDimensionId,
        ReturnPoint returnPoint,
        long nowMillis
    ) {
        if (current.getState() != TeleportState.OUTSIDE) {
            return new TransitionResult(false, current, "Cannot begin enter from state " + current.getState());
        }
        if (PocketHomeConstants.isPocketHomeDimensionId(currentDimensionId)) {
            return new TransitionResult(false, current, "Already inside a PocketHome dimension; refusing cyclic entry");
        }
        if (currentDimensionId != null && currentDimensionId.equals(targetDimensionId)) {
            return new TransitionResult(false, current, "Target dimension matches current dimension");
        }
        if (returnPoint == null || PocketHomeConstants.isPocketHomeDimensionId(returnPoint.getSourceDimensionId())) {
            return new TransitionResult(false, current, "Return point must not refer to a PocketHome dimension");
        }
        PlayerTeleportRecord next = new PlayerTeleportRecord(
            PocketHomeConstants.SCHEMA_VERSION,
            current.getPlayerUuid(),
            TeleportState.ENTERING,
            returnPoint,
            "begin_enter",
            nowMillis
        );
        return new TransitionResult(true, next, "Entering PocketHome");
    }

    public static TransitionResult completeEnter(PlayerTeleportRecord current, long nowMillis) {
        if (current.getState() != TeleportState.ENTERING) {
            return new TransitionResult(false, current, "Cannot complete enter from state " + current.getState());
        }
        PlayerTeleportRecord next = new PlayerTeleportRecord(
            PocketHomeConstants.SCHEMA_VERSION,
            current.getPlayerUuid(),
            TeleportState.INSIDE,
            current.getReturnPoint(),
            "complete_enter",
            nowMillis
        );
        return new TransitionResult(true, next, "Entered PocketHome");
    }

    /**
     * Aborts an in-flight enter (e.g., if creating or loading the target world failed) and restores OUTSIDE.
     */
    public static TransitionResult abortEnter(PlayerTeleportRecord current, String reason, long nowMillis) {
        if (current.getState() != TeleportState.ENTERING) {
            return new TransitionResult(false, current, "No in-flight enter to abort from state " + current.getState());
        }
        PlayerTeleportRecord next = new PlayerTeleportRecord(
            PocketHomeConstants.SCHEMA_VERSION,
            current.getPlayerUuid(),
            TeleportState.OUTSIDE,
            null,
            "abort_enter:" + reason,
            nowMillis
        );
        return new TransitionResult(true, next, "Aborted entering PocketHome");
    }

    /**
     * Begins returning to the saved source world. Rejects duplicate RETURNING transitions or
     * returning while already OUTSIDE (unless caller is already physically inside a PocketHome world,
     * in which case {@link #recoverAfterJoinOrCrash} repairs state first).
     */
    public static TransitionResult beginReturn(
        PlayerTeleportRecord current,
        String currentDimensionId,
        long nowMillis
    ) {
        if (current.getState() == TeleportState.RETURNING) {
            return new TransitionResult(false, current, "Return is already in progress");
        }
        if (current.getState() == TeleportState.ENTERING) {
            return new TransitionResult(false, current, "Enter is currently in progress");
        }
        if (current.getState() == TeleportState.OUTSIDE && !PocketHomeConstants.isPocketHomeDimensionId(currentDimensionId)) {
            return new TransitionResult(false, current, "Player is already outside PocketHome");
        }
        PlayerTeleportRecord next = new PlayerTeleportRecord(
            PocketHomeConstants.SCHEMA_VERSION,
            current.getPlayerUuid(),
            TeleportState.RETURNING,
            current.getReturnPoint(),
            "begin_return",
            nowMillis
        );
        return new TransitionResult(true, next, "Returning from PocketHome");
    }

    public static TransitionResult completeReturn(PlayerTeleportRecord current, long nowMillis) {
        if (current.getState() != TeleportState.RETURNING) {
            return new TransitionResult(false, current, "Cannot complete return from state " + current.getState());
        }
        PlayerTeleportRecord next = new PlayerTeleportRecord(
            PocketHomeConstants.SCHEMA_VERSION,
            current.getPlayerUuid(),
            TeleportState.OUTSIDE,
            null,
            "complete_return",
            nowMillis
        );
        return new TransitionResult(true, next, "Returned to source world");
    }

    /**
     * Aborts an in-flight return so the player remains cleanly INSIDE with their return point intact.
     */
    public static TransitionResult abortReturn(PlayerTeleportRecord current, String reason, long nowMillis) {
        if (current.getState() != TeleportState.RETURNING) {
            return new TransitionResult(false, current, "No in-flight return to abort from state " + current.getState());
        }
        PlayerTeleportRecord next = new PlayerTeleportRecord(
            PocketHomeConstants.SCHEMA_VERSION,
            current.getPlayerUuid(),
            TeleportState.INSIDE,
            current.getReturnPoint(),
            "abort_return:" + reason,
            nowMillis
        );
        return new TransitionResult(true, next, "Aborted returning from PocketHome");
    }

    /**
     * Reconciles persisted state with the player's actual physical dimension after a restart or crash.
     * Ensures no player is ever stuck in ENTERING or RETURNING forever.
     */
    public static PlayerTeleportRecord recoverAfterJoinOrCrash(
        PlayerTeleportRecord stored,
        UUID playerUuid,
        String actualDimensionId,
        long nowMillis
    ) {
        boolean physicallyInside = PocketHomeConstants.isPocketHomeDimensionId(actualDimensionId);
        if (stored == null) {
            return new PlayerTeleportRecord(
                PocketHomeConstants.SCHEMA_VERSION,
                playerUuid,
                physicallyInside ? TeleportState.INSIDE : TeleportState.OUTSIDE,
                null,
                "recover_missing_record",
                nowMillis
            );
        }

        ReturnPoint safeRp = stored.getReturnPoint();
        if (safeRp != null && PocketHomeConstants.isPocketHomeDimensionId(safeRp.getSourceDimensionId())) {
            safeRp = null;
        }

        if (physicallyInside) {
            if (stored.getState() != TeleportState.INSIDE || safeRp != stored.getReturnPoint()) {
                return new PlayerTeleportRecord(
                    PocketHomeConstants.SCHEMA_VERSION,
                    playerUuid,
                    TeleportState.INSIDE,
                    safeRp,
                    "recover_inside_" + stored.getState().name(),
                    nowMillis
                );
            }
            return stored;
        } else {
            if (stored.getState() != TeleportState.OUTSIDE || stored.getReturnPoint() != null) {
                return new PlayerTeleportRecord(
                    PocketHomeConstants.SCHEMA_VERSION,
                    playerUuid,
                    TeleportState.OUTSIDE,
                    null,
                    "recover_outside_" + stored.getState().name(),
                    nowMillis
                );
            }
            return stored;
        }
    }
}
