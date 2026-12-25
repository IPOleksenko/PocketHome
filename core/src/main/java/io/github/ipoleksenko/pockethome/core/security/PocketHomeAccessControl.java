package io.github.ipoleksenko.pockethome.core.security;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;

import java.util.UUID;

/**
 * Server-authoritative access control for PocketHome personal worlds.
 * Clients can never spoof another player's UUID or enter another player's world without privilege.
 */
public final class PocketHomeAccessControl {
    private PocketHomeAccessControl() {
    }

    public static boolean canAccessWorld(UUID actorUuid, UUID worldOwnerUuid, boolean hasAdminOverride) {
        if (actorUuid == null || worldOwnerUuid == null) {
            return false;
        }
        if (actorUuid.equals(worldOwnerUuid)) {
            return true;
        }
        return hasAdminOverride;
    }

    public static boolean canEnterDimensionId(UUID actorUuid, String targetDimensionId, boolean hasAdminOverride) {
        String compact = PocketHomeConstants.extractCompactUuidFromDimensionId(targetDimensionId);
        if (compact == null) {
            return false;
        }
        if (actorUuid == null) {
            return false;
        }
        String actorCompact = actorUuid.toString().toLowerCase().replace("-", "");
        if (actorCompact.equals(compact)) {
            return true;
        }
        return hasAdminOverride;
    }

    /**
     * Strict owner-only check (no admin override) used for privileged world mechanics such as
     * command blocks inside a PocketHome world.
     */
    public static boolean isStrictOwnerOfDimension(UUID actorUuid, String dimensionId) {
        if (actorUuid == null) {
            return false;
        }
        String compact = PocketHomeConstants.extractCompactUuidFromDimensionId(dimensionId);
        if (compact == null) {
            return false;
        }
        String actorCompact = actorUuid.toString().toLowerCase().replace("-", "");
        return actorCompact.equals(compact);
    }
}
