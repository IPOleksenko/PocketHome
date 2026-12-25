package io.github.ipoleksenko.pockethome.core.config;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Defines a single optional block placed once during initial creation of a PocketHome world.
 */
public final class ExtraBlockEntry {
    private final String blockId;
    private final Map<String, String> properties;
    private final int relativeX;
    private final int relativeZ;
    private final int heightAboveBedrock;

    public ExtraBlockEntry(
        String blockId,
        Map<String, String> properties,
        int relativeX,
        int relativeZ,
        int heightAboveBedrock
    ) {
        if (blockId == null || blockId.trim().isEmpty()) {
            throw new IllegalArgumentException("Block ID must not be empty");
        }
        if (heightAboveBedrock < 1) {
            throw new IllegalArgumentException("heightAboveBedrock must be >= 1, got: " + heightAboveBedrock);
        }
        this.blockId = blockId.trim();
        Map<String, String> copy = new LinkedHashMap<String, String>();
        if (properties != null) {
            for (Map.Entry<String, String> e : properties.entrySet()) {
                if (e.getKey() != null && !e.getKey().trim().isEmpty() && e.getValue() != null) {
                    copy.put(e.getKey().trim(), e.getValue().trim());
                }
            }
        }
        this.properties = Collections.unmodifiableMap(copy);
        this.relativeX = relativeX;
        this.relativeZ = relativeZ;
        this.heightAboveBedrock = heightAboveBedrock;
    }

    public String getBlockId() {
        return blockId;
    }

    public Map<String, String> getProperties() {
        return properties;
    }

    public int getRelativeX() {
        return relativeX;
    }

    public int getRelativeZ() {
        return relativeZ;
    }

    public int getHeightAboveBedrock() {
        return heightAboveBedrock;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("blockId", blockId);
        map.put("properties", new LinkedHashMap<String, Object>(properties));
        map.put("relativeX", relativeX);
        map.put("relativeZ", relativeZ);
        map.put("heightAboveBedrock", heightAboveBedrock);
        return map;
    }

    @SuppressWarnings("unchecked")
    public static ExtraBlockEntry fromMap(Map<String, Object> map) {
        Object idObj = map.get("blockId");
        String id = idObj == null ? "" : String.valueOf(idObj);
        Map<String, String> props = new LinkedHashMap<String, String>();
        Object propsObj = map.get("properties");
        if (propsObj instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) propsObj).entrySet()) {
                props.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
            }
        }
        int rx = toInt(map.get("relativeX"), 0);
        int rz = toInt(map.get("relativeZ"), 0);
        int h = toInt(map.get("heightAboveBedrock"), 1);
        return new ExtraBlockEntry(id, props, rx, rz, h);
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
        if (!(o instanceof ExtraBlockEntry)) return false;
        ExtraBlockEntry that = (ExtraBlockEntry) o;
        return relativeX == that.relativeX
            && relativeZ == that.relativeZ
            && heightAboveBedrock == that.heightAboveBedrock
            && blockId.equals(that.blockId)
            && properties.equals(that.properties);
    }

    @Override
    public int hashCode() {
        return Objects.hash(blockId, properties, relativeX, relativeZ, heightAboveBedrock);
    }

    @Override
    public String toString() {
        return blockId + properties + " @ (" + relativeX + ", +" + heightAboveBedrock + ", " + relativeZ + ")";
    }
}
