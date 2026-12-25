package io.github.ipoleksenko.pockethome.core.config;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.geometry.PlatformGeometry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable PocketHome configuration shared conceptually across all versions and loaders.
 */
public final class PocketHomeConfig {
    private final int schemaVersion;
    private final int maxBuildHeight;
    private final int platformSize;
    private final int borderRadiusChunks;
    private final int teleportDelaySeconds;
    private final List<ExtraBlockEntry> extraBlocks;

    public PocketHomeConfig(
        int maxBuildHeight,
        int platformSize,
        int borderRadiusChunks,
        int teleportDelaySeconds,
        List<ExtraBlockEntry> extraBlocks
    ) {
        this(PocketHomeConstants.SCHEMA_VERSION, maxBuildHeight, platformSize, borderRadiusChunks, teleportDelaySeconds, extraBlocks);
    }

    public PocketHomeConfig(
        int schemaVersion,
        int maxBuildHeight,
        int platformSize,
        int borderRadiusChunks,
        int teleportDelaySeconds,
        List<ExtraBlockEntry> extraBlocks
    ) {
        this.schemaVersion = schemaVersion;
        this.maxBuildHeight = maxBuildHeight;
        this.platformSize = platformSize;
        this.borderRadiusChunks = borderRadiusChunks;
        this.teleportDelaySeconds = teleportDelaySeconds;
        this.extraBlocks = extraBlocks == null
            ? Collections.<ExtraBlockEntry>emptyList()
            : Collections.unmodifiableList(new ArrayList<ExtraBlockEntry>(extraBlocks));
    }

    public static PocketHomeConfig defaults() {
        return new PocketHomeConfig(
            PocketHomeConstants.SCHEMA_VERSION,
            PocketHomeConstants.DEFAULT_MAX_BUILD_HEIGHT,
            PocketHomeConstants.DEFAULT_PLATFORM_SIZE,
            PocketHomeConstants.DEFAULT_BORDER_RADIUS_CHUNKS,
            PocketHomeConstants.DEFAULT_TELEPORT_DELAY_SECONDS,
            Collections.<ExtraBlockEntry>emptyList()
        );
    }

    public static PocketHomeConfig defaultsForVersionCeiling(int versionMaxHeight) {
        int clampedBuildHeight = Math.min(
            PocketHomeConstants.DEFAULT_MAX_BUILD_HEIGHT,
            Math.max(PocketHomeConstants.MIN_BUILD_HEIGHT, versionMaxHeight - PocketHomeConstants.SPAWN_OFFSET_ABOVE_MAX_BUILD_HEIGHT - 1)
        );
        return new PocketHomeConfig(
            PocketHomeConstants.SCHEMA_VERSION,
            clampedBuildHeight,
            PocketHomeConstants.DEFAULT_PLATFORM_SIZE,
            PocketHomeConstants.DEFAULT_BORDER_RADIUS_CHUNKS,
            PocketHomeConstants.DEFAULT_TELEPORT_DELAY_SECONDS,
            Collections.<ExtraBlockEntry>emptyList()
        );
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public int getMaxBuildHeight() {
        return maxBuildHeight;
    }

    public int getPlatformSize() {
        return platformSize;
    }

    public int getBorderRadiusChunks() {
        return borderRadiusChunks;
    }

    public int getTeleportDelaySeconds() {
        return teleportDelaySeconds;
    }

    public List<ExtraBlockEntry> getExtraBlocks() {
        return extraBlocks;
    }

    /**
     * Player spawn height inside PocketHome: always maxBuildHeight + 5.
     */
    public int getSpawnY() {
        return maxBuildHeight + PocketHomeConstants.SPAWN_OFFSET_ABOVE_MAX_BUILD_HEIGHT;
    }

    public PlatformGeometry getPlatformGeometry() {
        return new PlatformGeometry(platformSize);
    }

    public PocketHomeConfig withMaxBuildHeight(int value) {
        return new PocketHomeConfig(schemaVersion, value, platformSize, borderRadiusChunks, teleportDelaySeconds, extraBlocks);
    }

    public PocketHomeConfig withPlatformSize(int value) {
        return new PocketHomeConfig(schemaVersion, maxBuildHeight, value, borderRadiusChunks, teleportDelaySeconds, extraBlocks);
    }

    public PocketHomeConfig withBorderRadiusChunks(int value) {
        return new PocketHomeConfig(schemaVersion, maxBuildHeight, platformSize, value, teleportDelaySeconds, extraBlocks);
    }

    public PocketHomeConfig withTeleportDelaySeconds(int value) {
        return new PocketHomeConfig(schemaVersion, maxBuildHeight, platformSize, borderRadiusChunks, value, extraBlocks);
    }

    public PocketHomeConfig withExtraBlocks(List<ExtraBlockEntry> value) {
        return new PocketHomeConfig(schemaVersion, maxBuildHeight, platformSize, borderRadiusChunks, teleportDelaySeconds, value);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("schemaVersion", schemaVersion);
        map.put("maxBuildHeight", maxBuildHeight);
        map.put("platformSize", platformSize);
        map.put("borderRadiusChunks", borderRadiusChunks);
        map.put("teleportDelaySeconds", teleportDelaySeconds);
        List<Object> extras = new ArrayList<Object>(extraBlocks.size());
        for (ExtraBlockEntry entry : extraBlocks) {
            extras.add(entry.toMap());
        }
        map.put("extraBlocks", extras);
        return map;
    }

    @SuppressWarnings("unchecked")
    public static PocketHomeConfig fromMap(Map<String, Object> map) {
        int schema = toInt(map.get("schemaVersion"), PocketHomeConstants.SCHEMA_VERSION);
        int maxBuildHeight = toInt(map.get("maxBuildHeight"), PocketHomeConstants.DEFAULT_MAX_BUILD_HEIGHT);
        int platformSize = toInt(map.get("platformSize"), PocketHomeConstants.DEFAULT_PLATFORM_SIZE);
        int borderRadius = toInt(map.get("borderRadiusChunks"), PocketHomeConstants.DEFAULT_BORDER_RADIUS_CHUNKS);
        int delay = toInt(map.get("teleportDelaySeconds"), PocketHomeConstants.DEFAULT_TELEPORT_DELAY_SECONDS);
        List<ExtraBlockEntry> extras = new ArrayList<ExtraBlockEntry>();
        Object extrasObj = map.get("extraBlocks");
        if (extrasObj instanceof List) {
            for (Object item : (List<?>) extrasObj) {
                if (item instanceof Map) {
                    try {
                        extras.add(ExtraBlockEntry.fromMap((Map<String, Object>) item));
                    } catch (IllegalArgumentException ignored) {
                        // Invalid entry skipped here; validator surfaces explicit warnings on raw input.
                    }
                }
            }
        }
        return new PocketHomeConfig(schema, maxBuildHeight, platformSize, borderRadius, delay, extras);
    }

    private static int toInt(Object val, int fallback) {
        if (val instanceof Number) {
            return ((Number) val).intValue();
        }
        if (val instanceof String) {
            try {
                return Integer.parseInt(((String) val).trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PocketHomeConfig)) return false;
        PocketHomeConfig that = (PocketHomeConfig) o;
        return schemaVersion == that.schemaVersion
            && maxBuildHeight == that.maxBuildHeight
            && platformSize == that.platformSize
            && borderRadiusChunks == that.borderRadiusChunks
            && teleportDelaySeconds == that.teleportDelaySeconds
            && extraBlocks.equals(that.extraBlocks);
    }

    @Override
    public int hashCode() {
        return Objects.hash(schemaVersion, maxBuildHeight, platformSize, borderRadiusChunks, teleportDelaySeconds, extraBlocks);
    }
}
