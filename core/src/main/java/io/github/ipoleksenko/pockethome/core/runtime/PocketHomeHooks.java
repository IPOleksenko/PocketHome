package io.github.ipoleksenko.pockethome.core.runtime;

import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;

import java.util.UUID;

/**
 * Shared loader- and version-independent runtime hook bridge.
 * Shared Mixins call these static methods instead of importing loader-specific mod classes,
 * so one single Mixin implementation compiles cleanly across Fabric, Quilt, Forge, NeoForge,
 * Legacy Fabric, and Ornithe.
 */
public final class PocketHomeHooks {
    public interface Delegate {
        boolean isPocketHomeWorld(Object world);

        boolean shouldProtectBlockWrite(Object world, int x, int y, int z);

        boolean isAboveMaxBuild(Object world, int y);

        boolean isRestoringPlatform();

        boolean isIntentionalSpawnAllowed();

        boolean isOwnerOfWorld(Object world, UUID actorUuid);

        boolean cancelWarmup(Object player, String cancelReasonName);

        default Object resolveDynamicWorld(String dimensionId) {
            return null;
        }

        default void saveAll() {
        }

        default PocketHomeConfig getActiveConfig() {
            return null;
        }
    }

    private static volatile Delegate activeDelegate;
    private static final ThreadLocal<Integer> INTENTIONAL_SPAWN_DEPTH = new ThreadLocal<Integer>() {
        @Override
        protected Integer initialValue() {
            return 0;
        }
    };

    private PocketHomeHooks() {
    }

    public static void install(Delegate delegate) {
        activeDelegate = delegate;
    }

    public static void clear() {
        activeDelegate = null;
    }

    public static Delegate get() {
        return activeDelegate;
    }

    public static void beginIntentionalSpawn() {
        INTENTIONAL_SPAWN_DEPTH.set(INTENTIONAL_SPAWN_DEPTH.get() + 1);
    }

    public static void endIntentionalSpawn() {
        int next = INTENTIONAL_SPAWN_DEPTH.get() - 1;
        INTENTIONAL_SPAWN_DEPTH.set(Math.max(0, next));
    }

    public static boolean isIntentionalSpawnAllowed() {
        if (INTENTIONAL_SPAWN_DEPTH.get() > 0) {
            return true;
        }
        Delegate d = activeDelegate;
        return d != null && d.isIntentionalSpawnAllowed();
    }

    public static boolean isPocketHomeWorld(Object world) {
        Delegate d = activeDelegate;
        return d != null && d.isPocketHomeWorld(world);
    }

    public static boolean shouldProtectBlockWrite(Object world, int x, int y, int z) {
        Delegate d = activeDelegate;
        return d != null && d.shouldProtectBlockWrite(world, x, y, z);
    }

    public static boolean isAboveMaxBuild(Object world, int y) {
        Delegate d = activeDelegate;
        return d != null && d.isAboveMaxBuild(world, y);
    }

    public static boolean isRestoringPlatform() {
        Delegate d = activeDelegate;
        return d != null && d.isRestoringPlatform();
    }

    public static boolean isOwnerOfWorld(Object world, UUID actorUuid) {
        Delegate d = activeDelegate;
        return d == null || d.isOwnerOfWorld(world, actorUuid);
    }

    public static boolean cancelWarmup(Object player, String reasonName) {
        Delegate d = activeDelegate;
        return d != null && d.cancelWarmup(player, reasonName);
    }

    public static Object resolveDynamicWorld(String dimensionId) {
        Delegate d = activeDelegate;
        return d == null ? null : d.resolveDynamicWorld(dimensionId);
    }

    public static void saveAll() {
        Delegate d = activeDelegate;
        if (d != null) {
            d.saveAll();
        }
    }

    public static PocketHomeConfig getActiveConfig() {
        Delegate d = activeDelegate;
        return d == null ? null : d.getActiveConfig();
    }
}
