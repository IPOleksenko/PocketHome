package io.github.ipoleksenko.pockethome.core.runtime;

import io.github.ipoleksenko.pockethome.core.config.ExtraBlockEntry;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;

import java.util.UUID;

/**
 * Minimal generation- and loader-agnostic adapter implemented by each era/loader shim.
 * All PocketHome business logic lives in {@link PocketHomeRuntime} — shims only map
 * engine primitives (worlds, players, coordinates, blocks, daylight time, teleporting).
 */
public interface PlatformAdapter<W, P> {
    String getSourceWorldId();

    UUID getPlayerUuid(P player);

    String getCurrentDimensionKey(P player);

    boolean isPocketWorld(W world);

    double getX(P player);

    double getY(P player);

    double getZ(P player);

    float getYaw(P player);

    float getPitch(P player);

    void sendMessage(P player, String message);

    W getOrCreatePocketWorld(UUID owner, long initialDayTime, PocketHomeConfig config);

    /**
     * Resolves the original source world/dimension, or returns {@code null} if the dimension
     * no longer exists (for example, after removing a third-party mod).
     */
    W resolveSourceWorld(String sourceWorldId, String sourceDimensionId);

    W getDefaultOverworld();

    /** Returns {@code [x, y, z]} spawn coordinates for {@code world}. */
    double[] getWorldSpawn(W world);

    boolean isBedrock(W world, int x, int y, int z);

    void setBedrock(W world, int x, int y, int z);

    /**
     * Places an optional first-time extra block if registered in the current version/modpack.
     * Must return {@code false} (without crashing) when the block ID does not exist.
     */
    boolean placeExtraBlock(W world, ExtraBlockEntry entry, int worldY);

    long getDayTime(W world);

    void setDayTime(W world, long dayTime);

    /**
     * Moves {@code player} to {@code target} at the exact coordinates and angles,
     * and resets {@code fallDistance = 0} and vertical velocity to {@code 0}.
     * Must NOT apply temporary invulnerability.
     */
    void teleportToWorld(P player, W target, double x, double y, double z, float yaw, float pitch);

    /** Clamps a player inside the real world border without resetting fall state. */
    void clampPlayerPosition(P player, double x, double y, double z);

    void tickWorld(W world);

    void saveWorld(W world, boolean force);

    Iterable<P> getOnlinePlayers();
}
