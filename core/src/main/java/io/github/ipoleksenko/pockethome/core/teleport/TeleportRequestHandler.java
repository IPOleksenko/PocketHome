package io.github.ipoleksenko.pockethome.core.teleport;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.security.PocketHomeAccessControl;
import io.github.ipoleksenko.pockethome.core.state.PlayerTeleportRecord;
import io.github.ipoleksenko.pockethome.core.state.TeleportState;

import java.util.UUID;

/**
 * Resolves what action a PocketHome toggle/enter/return request should take, enforcing
 * anti-cycle rules and owner access checks.
 */
public final class TeleportRequestHandler {
    public enum Action {
        ENTER_OWN,
        RETURN_TO_SOURCE,
        DENY_ACCESS,
        IGNORE_IN_PROGRESS
    }

    private TeleportRequestHandler() {
    }

    /**
     * Decides the action when the player presses the PocketHome hotkey or clicks the toggle button.
     */
    public static Action resolveToggleAction(PlayerTeleportRecord record, String currentDimensionId) {
        if (record != null && (record.getState() == TeleportState.ENTERING || record.getState() == TeleportState.RETURNING)) {
            return Action.IGNORE_IN_PROGRESS;
        }
        if (PocketHomeConstants.isPocketHomeDimensionId(currentDimensionId)) {
            return Action.RETURN_TO_SOURCE;
        }
        if (record != null && record.getState() == TeleportState.INSIDE) {
            return Action.RETURN_TO_SOURCE;
        }
        return Action.ENTER_OWN;
    }

    /**
     * Decides the action when explicitly requesting entry to a specific owner's PocketHome dimension.
     * Prevents entering another player's world without admin override, and turns re-entry into return.
     */
    public static Action resolveExplicitEnter(
        UUID actorUuid,
        UUID targetOwnerUuid,
        boolean hasAdminOverride,
        PlayerTeleportRecord record,
        String currentDimensionId
    ) {
        if (!PocketHomeAccessControl.canAccessWorld(actorUuid, targetOwnerUuid, hasAdminOverride)) {
            return Action.DENY_ACCESS;
        }
        if (record != null && (record.getState() == TeleportState.ENTERING || record.getState() == TeleportState.RETURNING)) {
            return Action.IGNORE_IN_PROGRESS;
        }
        if (PocketHomeConstants.isPocketHomeDimensionId(currentDimensionId)) {
            return Action.RETURN_TO_SOURCE;
        }
        return Action.ENTER_OWN;
    }
}
