package io.github.ipoleksenko.pockethome.core.state;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Complete saved origin position from which a player entered PocketHome.
 */
public final class ReturnPoint {
    private final String sourceWorldId;
    private final String sourceDimensionId;
    private final double x;
    private final double y;
    private final double z;
    private final float yaw;
    private final float pitch;
    private final long savedAtEpochMillis;

    public ReturnPoint(
        String sourceWorldId,
        String sourceDimensionId,
        double x,
        double y,
        double z,
        float yaw,
        float pitch,
        long savedAtEpochMillis
    ) {
        if (sourceWorldId == null || sourceWorldId.trim().isEmpty()) {
            throw new IllegalArgumentException("sourceWorldId must not be empty");
        }
        if (sourceDimensionId == null || sourceDimensionId.trim().isEmpty()) {
            throw new IllegalArgumentException("sourceDimensionId must not be empty");
        }
        this.sourceWorldId = sourceWorldId.trim();
        this.sourceDimensionId = sourceDimensionId.trim();
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.savedAtEpochMillis = savedAtEpochMillis;
    }

    public String getSourceWorldId() {
        return sourceWorldId;
    }

    public String getSourceDimensionId() {
        return sourceDimensionId;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public double getZ() {
        return z;
    }

    public float getYaw() {
        return yaw;
    }

    public float getPitch() {
        return pitch;
    }

    public long getSavedAtEpochMillis() {
        return savedAtEpochMillis;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("sourceWorldId", sourceWorldId);
        map.put("sourceDimensionId", sourceDimensionId);
        map.put("x", x);
        map.put("y", y);
        map.put("z", z);
        map.put("yaw", (double) yaw);
        map.put("pitch", (double) pitch);
        map.put("savedAtEpochMillis", savedAtEpochMillis);
        return map;
    }

    public static ReturnPoint fromMap(Map<String, Object> map) {
        if (map == null) {
            return null;
        }
        Object worldObj = map.get("sourceWorldId");
        Object dimObj = map.get("sourceDimensionId");
        if (worldObj == null || dimObj == null) {
            return null;
        }
        String world = String.valueOf(worldObj);
        String dim = String.valueOf(dimObj);
        if (world.trim().isEmpty() || dim.trim().isEmpty()) {
            return null;
        }
        return new ReturnPoint(
            world,
            dim,
            toDouble(map.get("x"), 0.0),
            toDouble(map.get("y"), 64.0),
            toDouble(map.get("z"), 0.0),
            (float) toDouble(map.get("yaw"), 0.0),
            (float) toDouble(map.get("pitch"), 0.0),
            toLong(map.get("savedAtEpochMillis"), 0L)
        );
    }

    private static double toDouble(Object o, double fallback) {
        if (o instanceof Number) {
            double v = ((Number) o).doubleValue();
            return Double.isFinite(v) ? v : fallback;
        }
        return fallback;
    }

    private static long toLong(Object o, long fallback) {
        return o instanceof Number ? ((Number) o).longValue() : fallback;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ReturnPoint)) return false;
        ReturnPoint that = (ReturnPoint) o;
        return Double.compare(that.x, x) == 0
            && Double.compare(that.y, y) == 0
            && Double.compare(that.z, z) == 0
            && Float.compare(that.yaw, yaw) == 0
            && Float.compare(that.pitch, pitch) == 0
            && savedAtEpochMillis == that.savedAtEpochMillis
            && sourceWorldId.equals(that.sourceWorldId)
            && sourceDimensionId.equals(that.sourceDimensionId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(sourceWorldId, sourceDimensionId, x, y, z, yaw, pitch, savedAtEpochMillis);
    }

    @Override
    public String toString() {
        return sourceWorldId + "/" + sourceDimensionId
            + " @ (" + x + ", " + y + ", " + z + ") yaw=" + yaw + " pitch=" + pitch;
    }
}
