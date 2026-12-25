package io.github.ipoleksenko.pockethome.core.protection;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.geometry.PlatformGeometry;

/**
 * Unified, version-independent protection policy decisions inside any PocketHome world.
 */
public final class PocketHomeProtectionPolicy {
    private PocketHomeProtectionPolicy() {
    }

    public static boolean shouldProtectBedrockBlock(int x, int y, int z, PocketHomeConfig config) {
        PlatformGeometry geom = config.getPlatformGeometry();
        return geom.isPlatformBlock(x, y, z);
    }

    public static boolean isAboveMaxBuildHeight(int y, PocketHomeConfig config) {
        return y > config.getMaxBuildHeight();
    }

    public static boolean shouldTriggerVoidReturn(double y) {
        return y <= PocketHomeConstants.VOID_FALL_RETURN_Y;
    }

    public static boolean shouldCancelPlayerDamage(boolean insidePocketHome) {
        return insidePocketHome;
    }

    public static boolean shouldBlockHungerLoss(boolean insidePocketHome) {
        return insidePocketHome;
    }

    public static boolean canSprintRegardlessOfFood(boolean insidePocketHome) {
        return insidePocketHome;
    }

    public static boolean canNaturallyRegenerateHealth(boolean insidePocketHome, int foodLevel) {
        if (!insidePocketHome) {
            return true;
        }
        return foodLevel >= 20;
    }

    public static boolean shouldBlockExplosionBlockDamage(boolean insidePocketHome) {
        return insidePocketHome;
    }

    public static boolean shouldBlockFireSpreadAndBurn(boolean insidePocketHome) {
        return insidePocketHome;
    }

    public static boolean shouldBlockRespawnPointUpdate(boolean insidePocketHome) {
        return insidePocketHome;
    }

    public static boolean shouldBlockNonPlayerSpawn(boolean insidePocketHome, boolean isPlayer) {
        return insidePocketHome && !isPlayer;
    }

    /**
     * Natural spawns are blocked inside PocketHome, while intentional spawns via
     * commands, spawn eggs, or breeding are allowed.
     */
    public static boolean isAllowedIntentionalSpawnType(String spawnTypeName) {
        if (spawnTypeName == null) {
            return false;
        }
        String norm = spawnTypeName.trim().toUpperCase();
        return norm.equals("COMMAND") || norm.equals("SPAWN_EGG") || norm.equals("BREEDING");
    }

    /**
     * Command blocks inside a PocketHome world may only be used, edited, placed, or broken
     * by the strict owner UUID (no override for other users).
     */
    public static boolean shouldBlockCommandBlockInteraction(boolean insidePocketHome, boolean isStrictOwner) {
        return insidePocketHome && !isStrictOwner;
    }
}
