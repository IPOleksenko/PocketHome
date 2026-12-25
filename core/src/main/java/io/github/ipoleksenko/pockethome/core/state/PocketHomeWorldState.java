package io.github.ipoleksenko.pockethome.core.state;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.util.MiniJson;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Persistent metadata stored inside each personal world folder (saves/PocketHome/<UUID>/data/pockethome_world_state.json).
 * Tracks ownership, whether initial extra blocks were already generated, and schema version for safe migrations.
 */
public final class PocketHomeWorldState {
    private final int schemaVersion;
    private final UUID ownerUuid;
    private final boolean initialExtrasGenerated;
    private final int createdPlatformSize;
    private final int createdMaxBuildHeight;
    private final int createdBorderRadiusChunks;
    private final long createdAtEpochMillis;
    private final long savedDayTime;

    public PocketHomeWorldState(
        int schemaVersion,
        UUID ownerUuid,
        boolean initialExtrasGenerated,
        int createdPlatformSize,
        int createdMaxBuildHeight,
        int createdBorderRadiusChunks,
        long createdAtEpochMillis,
        long savedDayTime
    ) {
        if (ownerUuid == null) {
            throw new IllegalArgumentException("ownerUuid must not be null");
        }
        this.schemaVersion = schemaVersion;
        this.ownerUuid = ownerUuid;
        this.initialExtrasGenerated = initialExtrasGenerated;
        this.createdPlatformSize = createdPlatformSize;
        this.createdMaxBuildHeight = createdMaxBuildHeight;
        this.createdBorderRadiusChunks = createdBorderRadiusChunks;
        this.createdAtEpochMillis = createdAtEpochMillis;
        this.savedDayTime = savedDayTime;
    }

    public static PocketHomeWorldState newWorld(
        UUID ownerUuid,
        int platformSize,
        int maxBuildHeight,
        int borderRadiusChunks,
        long nowMillis
    ) {
        return new PocketHomeWorldState(
            PocketHomeConstants.SCHEMA_VERSION,
            ownerUuid,
            false,
            platformSize,
            maxBuildHeight,
            borderRadiusChunks,
            nowMillis,
            1000L
        );
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    public boolean isInitialExtrasGenerated() {
        return initialExtrasGenerated;
    }

    public int getCreatedPlatformSize() {
        return createdPlatformSize;
    }

    public int getCreatedMaxBuildHeight() {
        return createdMaxBuildHeight;
    }

    public int getCreatedBorderRadiusChunks() {
        return createdBorderRadiusChunks;
    }

    public long getCreatedAtEpochMillis() {
        return createdAtEpochMillis;
    }

    public long getSavedDayTime() {
        return savedDayTime;
    }

    public PocketHomeWorldState markExtrasGenerated() {
        return new PocketHomeWorldState(
            PocketHomeConstants.SCHEMA_VERSION,
            ownerUuid,
            true,
            createdPlatformSize,
            createdMaxBuildHeight,
            createdBorderRadiusChunks,
            createdAtEpochMillis,
            savedDayTime
        );
    }

    public PocketHomeWorldState withSavedDayTime(long dayTime) {
        return new PocketHomeWorldState(
            PocketHomeConstants.SCHEMA_VERSION,
            ownerUuid,
            initialExtrasGenerated,
            createdPlatformSize,
            createdMaxBuildHeight,
            createdBorderRadiusChunks,
            createdAtEpochMillis,
            dayTime
        );
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("schemaVersion", schemaVersion);
        map.put("ownerUuid", ownerUuid.toString());
        map.put("initialExtrasGenerated", initialExtrasGenerated);
        map.put("createdPlatformSize", createdPlatformSize);
        map.put("createdMaxBuildHeight", createdMaxBuildHeight);
        map.put("createdBorderRadiusChunks", createdBorderRadiusChunks);
        map.put("createdAtEpochMillis", createdAtEpochMillis);
        map.put("savedDayTime", savedDayTime);
        return map;
    }

    public static PocketHomeWorldState fromMap(Map<String, Object> map, UUID expectedOwnerUuid) {
        int schema = toInt(map.get("schemaVersion"), 1);
        UUID owner = expectedOwnerUuid;
        if (map.get("ownerUuid") instanceof String) {
            owner = UUID.fromString(((String) map.get("ownerUuid")).trim());
        }
        boolean generated = Boolean.TRUE.equals(map.get("initialExtrasGenerated"));
        int pSize = toInt(map.get("createdPlatformSize"), PocketHomeConstants.DEFAULT_PLATFORM_SIZE);
        int maxH = toInt(map.get("createdMaxBuildHeight"), PocketHomeConstants.DEFAULT_MAX_BUILD_HEIGHT);
        int border = toInt(map.get("createdBorderRadiusChunks"), PocketHomeConstants.DEFAULT_BORDER_RADIUS_CHUNKS);
        long createdAt = toLong(map.get("createdAtEpochMillis"), 0L);
        long dayTime = toLong(map.get("savedDayTime"), 1000L);
        // Safe migration hook: older schemas upgrade in memory without deleting world files.
        return new PocketHomeWorldState(
            Math.max(schema, PocketHomeConstants.SCHEMA_VERSION),
            owner,
            generated,
            pSize,
            maxH,
            border,
            createdAt,
            dayTime
        );
    }

    public static PocketHomeWorldState loadOrCreate(
        Path stateFile,
        UUID ownerUuid,
        int platformSize,
        int maxBuildHeight,
        int borderRadiusChunks,
        long nowMillis
    ) throws IOException {
        if (Files.exists(stateFile)) {
            String text = new String(Files.readAllBytes(stateFile), StandardCharsets.UTF_8);
            Map<String, Object> map = MiniJson.parseObject(text);
            return fromMap(map, ownerUuid);
        }
        PocketHomeWorldState created = newWorld(ownerUuid, platformSize, maxBuildHeight, borderRadiusChunks, nowMillis);
        created.save(stateFile);
        return created;
    }

    public void save(Path stateFile) throws IOException {
        Path parent = stateFile.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        String json = MiniJson.stringify(toMap()) + "\n";
        Path tmp = stateFile.resolveSibling(stateFile.getFileName().toString() + ".tmp");
        Files.write(tmp, json.getBytes(StandardCharsets.UTF_8));
        try {
            Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static int toInt(Object val, int fallback) {
        return val instanceof Number ? ((Number) val).intValue() : fallback;
    }

    private static long toLong(Object val, long fallback) {
        return val instanceof Number ? ((Number) val).longValue() : fallback;
    }
}
