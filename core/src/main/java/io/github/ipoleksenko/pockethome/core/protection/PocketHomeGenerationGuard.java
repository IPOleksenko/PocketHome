package io.github.ipoleksenko.pockethome.core.protection;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Shared loader- and version-independent generation & protection guard.
 * Tracks authorized internal PocketHome block writes, external worldgen/chunk-load writes,
 * intentional player-triggered mob spawns (/summon, spawn eggs, breeding), and audit counters
 * across every Minecraft era and mod loader.
 */
public final class PocketHomeGenerationGuard {
    private static final ThreadLocal<Integer> AUTHORIZED_DEPTH = new ThreadLocal<Integer>() {
        @Override protected Integer initialValue() { return 0; }
    };
    private static final ThreadLocal<Integer> WORLDGEN_DEPTH = new ThreadLocal<Integer>() {
        @Override protected Integer initialValue() { return 0; }
    };
    private static final ThreadLocal<Integer> CHUNK_LOAD_EVENT_DEPTH = new ThreadLocal<Integer>() {
        @Override protected Integer initialValue() { return 0; }
    };
    private static final ThreadLocal<Integer> INTENTIONAL_SPAWN_DEPTH = new ThreadLocal<Integer>() {
        @Override protected Integer initialValue() { return 0; }
    };

    private static final AtomicLong BLOCKED_FEATURE_ATTEMPTS = new AtomicLong();
    private static final AtomicLong BLOCKED_CHUNK_LOAD_WRITES = new AtomicLong();
    private static final AtomicLong BLOCKED_PLATFORM_WRITES = new AtomicLong();
    private static final AtomicLong BLOCKED_MOB_SPAWNS = new AtomicLong();
    private static final AtomicLong BLOCKED_EXPLOSION_BLOCKS = new AtomicLong();
    private static final AtomicLong BLOCKED_FIRE_SPREADS = new AtomicLong();
    private static final AtomicLong BLOCKED_DAMAGE_EVENTS = new AtomicLong();
    private static final AtomicInteger LOGGED_BLOCK_WARNINGS = new AtomicInteger();

    private PocketHomeGenerationGuard() {
    }

    public static void runAuthorizedWrite(Runnable action) {
        int prev = AUTHORIZED_DEPTH.get();
        AUTHORIZED_DEPTH.set(prev + 1);
        try {
            action.run();
        } finally {
            AUTHORIZED_DEPTH.set(prev);
        }
    }

    public static boolean isAuthorizedWrite() { return AUTHORIZED_DEPTH.get() > 0; }
    public static void enterWorldgenCall() { WORLDGEN_DEPTH.set(WORLDGEN_DEPTH.get() + 1); }
    public static void exitWorldgenCall() { WORLDGEN_DEPTH.set(Math.max(0, WORLDGEN_DEPTH.get() - 1)); }
    public static boolean isInWorldgenCall() { return WORLDGEN_DEPTH.get() > 0; }
    public static void enterChunkLoadEventDispatch() { CHUNK_LOAD_EVENT_DEPTH.set(CHUNK_LOAD_EVENT_DEPTH.get() + 1); }
    public static void exitChunkLoadEventDispatch() { CHUNK_LOAD_EVENT_DEPTH.set(Math.max(0, CHUNK_LOAD_EVENT_DEPTH.get() - 1)); }
    public static boolean isInChunkLoadEventDispatch() { return CHUNK_LOAD_EVENT_DEPTH.get() > 0; }
    public static void enterIntentionalSpawn() { INTENTIONAL_SPAWN_DEPTH.set(INTENTIONAL_SPAWN_DEPTH.get() + 1); }
    public static void exitIntentionalSpawn() { INTENTIONAL_SPAWN_DEPTH.set(Math.max(0, INTENTIONAL_SPAWN_DEPTH.get() - 1)); }
    public static boolean isIntentionalSpawnAllowed() { return INTENTIONAL_SPAWN_DEPTH.get() > 0; }
    public static boolean shouldBlockExternalGenerationWrite() { return isInWorldgenCall() || isInChunkLoadEventDispatch(); }

    public static void recordBlockedFeature() { BLOCKED_FEATURE_ATTEMPTS.incrementAndGet(); }
    public static void recordBlockedChunkLoadWrite() {
        long c = BLOCKED_CHUNK_LOAD_WRITES.incrementAndGet();
        if (LOGGED_BLOCK_WARNINGS.incrementAndGet() <= 20 || c % 100 == 0) {
            System.out.println("[PocketHome] Blocked third-party block write during chunk load (total=" + c + ")");
        }
    }
    public static void recordBlockedPlatformWrite() { BLOCKED_PLATFORM_WRITES.incrementAndGet(); }
    public static void recordBlockedMobSpawn() { BLOCKED_MOB_SPAWNS.incrementAndGet(); }
    public static void recordBlockedExplosionBlocks(int count) { BLOCKED_EXPLOSION_BLOCKS.addAndGet(count); }
    public static void recordBlockedFireSpread() { BLOCKED_FIRE_SPREADS.incrementAndGet(); }
    public static void recordBlockedDamage() { BLOCKED_DAMAGE_EVENTS.incrementAndGet(); }

    public static long getBlockedFeatureAttempts() { return BLOCKED_FEATURE_ATTEMPTS.get(); }
    public static long getBlockedChunkLoadWrites() { return BLOCKED_CHUNK_LOAD_WRITES.get(); }
    public static long getBlockedPlatformWrites() { return BLOCKED_PLATFORM_WRITES.get(); }
    public static long getBlockedMobSpawns() { return BLOCKED_MOB_SPAWNS.get(); }
    public static long getBlockedExplosionBlocks() { return BLOCKED_EXPLOSION_BLOCKS.get(); }
    public static long getBlockedFireSpreads() { return BLOCKED_FIRE_SPREADS.get(); }
    public static long getBlockedDamageEvents() { return BLOCKED_DAMAGE_EVENTS.get(); }

    public static void resetCountersForTest() {
        BLOCKED_FEATURE_ATTEMPTS.set(0);
        BLOCKED_CHUNK_LOAD_WRITES.set(0);
        BLOCKED_PLATFORM_WRITES.set(0);
        BLOCKED_MOB_SPAWNS.set(0);
        BLOCKED_EXPLOSION_BLOCKS.set(0);
        BLOCKED_FIRE_SPREADS.set(0);
        BLOCKED_DAMAGE_EVENTS.set(0);
        LOGGED_BLOCK_WARNINGS.set(0);
    }
}
