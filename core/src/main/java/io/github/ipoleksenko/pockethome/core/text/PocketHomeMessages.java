package io.github.ipoleksenko.pockethome.core.text;

/**
 * Unified PocketHome descriptions and user-facing messages shared across every version and loader.
 */
public final class PocketHomeMessages {
    public static final String DESCRIPTION_EN =
        "PocketHome gives every player a private, isolated, persistent void world tied to their account UUID. "
            + "Press H (configurable) or use the PocketHome menu to enter after a server-checked warmup delay, "
            + "and press it again (or step below the platform) to return safely to your exact previous world, "
            + "dimension, and coordinates. Each world is saved separately under saves/PocketHome/<UUID>/, "
            + "protected from mob spawns, third-party terrain generation, explosions, fire spread, damage, "
            + "and hunger loss, while preserving an indestructible Y=0 bedrock platform with optional "
            + "one-time starter blocks, day/night cycle, bed sleep without changing respawn, and full daylight.";

    public static final String CONFIG_LOCKED_EN =
        "PocketHome settings are locked while a world or server is running. Fully stop the world/server and restart to apply changes.";

    public static final String FALLBACK_DIMENSION_MISSING_EN =
        "Original dimension '%s' is no longer available (mod removed or unloaded). Returned safely to Overworld spawn.";

    public static final String ACCESS_DENIED_EN =
        "Access denied: you do not have permission to enter another player's PocketHome.";

    public static final String BUILD_HEIGHT_LIMIT_EN =
        "Cannot place blocks above PocketHome maxBuildHeight (%d).";

    public static final String TELEPORT_WARMUP_ENTER_EN =
        "Teleporting to your PocketHome in %d second(s)... Do not move, attack, or interact.";

    public static final String TELEPORT_WARMUP_RETURN_EN =
        "Returning from PocketHome in %d second(s)... Do not move, attack, or interact.";

    public static final String TELEPORT_ALREADY_PENDING_EN =
        "A PocketHome teleport is already in progress.";

    public static final String BED_RESPAWN_BLOCKED_EN =
        "You slept in PocketHome. Your respawn point and return coordinates were kept unchanged.";

    public static final String COMMAND_BLOCK_OWNER_ONLY_EN =
        "Only the owner of this PocketHome world can use, edit, place, or break command blocks here.";

    private PocketHomeMessages() {
    }
}
