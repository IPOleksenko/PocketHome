package io.github.ipoleksenko.pockethome.core;

/**
 * Shared constants across every Minecraft version and mod loader supported by PocketHome.
 */
public final class PocketHomeConstants {
    public static final String MOD_ID = "pockethome";
    public static final String MOD_NAME = "PocketHome";
    public static final String AUTHOR = "IPOleksenko";
    public static final String MOD_VERSION = "1.0.0";
    public static final int SCHEMA_VERSION = 1;

    public static final String BIOME_ID = MOD_ID + ":pockethome";
    public static final String DIMENSION_TYPE_ID = MOD_ID + ":pockethome";
    public static final String DIMENSION_PATH_PREFIX = "home_";

    public static final String SAVES_SUBFOLDER = "PocketHome";
    public static final String CONFIG_FILE_NAME = "pockethome.json";
    public static final String WORLD_STATE_FILE_NAME = "pockethome_world_state.json";
    public static final String RETURN_STATE_FILE_NAME = "pockethome_return_state.json";

    public static final int PLATFORM_Y = 0;
    public static final double VOID_FALL_RETURN_Y = -5.0;
    public static final int SPAWN_OFFSET_ABOVE_MAX_BUILD_HEIGHT = 5;

    public static final int DEFAULT_MAX_BUILD_HEIGHT = 256;
    public static final int DEFAULT_PLATFORM_SIZE = 15;
    public static final int DEFAULT_BORDER_RADIUS_CHUNKS = 8;
    public static final int DEFAULT_TELEPORT_DELAY_SECONDS = 0;

    public static final int MIN_PLATFORM_SIZE = 1;
    public static final int MAX_PLATFORM_SIZE = 256;
    public static final int MIN_BORDER_RADIUS_CHUNKS = 1;
    public static final int MAX_BORDER_RADIUS_CHUNKS = 1024;
    public static final int MIN_BUILD_HEIGHT = 16;
    public static final int MIN_TELEPORT_DELAY_SECONDS = 0;
    public static final int MAX_TELEPORT_DELAY_SECONDS = 300;

    public static final double MOVEMENT_CANCEL_DISTANCE_SQ = 0.04; // 0.2 blocks

    private PocketHomeConstants() {
    }

    /**
     * Converts a player UUID to the dimension path used inside PocketHome's namespace.
     */
    public static String dimensionPathFor(String uuidString) {
        if (uuidString == null || uuidString.trim().isEmpty()) {
            throw new IllegalArgumentException("UUID must not be null or blank");
        }
        return DIMENSION_PATH_PREFIX + uuidString.trim().toLowerCase().replace("-", "");
    }

    /**
     * Returns true if the given dimension identifier belongs to a PocketHome personal world.
     */
    public static boolean isPocketHomeDimensionId(String dimensionId) {
        if (dimensionId == null) {
            return false;
        }
        return dimensionId.startsWith(MOD_ID + ":" + DIMENSION_PATH_PREFIX);
    }

    /**
     * Extracts the 32-hex-char owner UUID prefix (without dashes) if valid, otherwise null.
     */
    public static String extractCompactUuidFromDimensionId(String dimensionId) {
        if (!isPocketHomeDimensionId(dimensionId)) {
            return null;
        }
        String compact = dimensionId.substring((MOD_ID + ":" + DIMENSION_PATH_PREFIX).length());
        if (compact.length() != 32) {
            return null;
        }
        for (int i = 0; i < compact.length(); i++) {
            char c = compact.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!hex) {
                return null;
            }
        }
        return compact.toLowerCase();
    }
}
