package io.github.ipoleksenko.pockethome.core.state;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Persistent teleport state record for a single player UUID.
 */
public final class PlayerTeleportRecord {
    private final int schemaVersion;
    private final UUID playerUuid;
    private final TeleportState state;
    private final ReturnPoint returnPoint;
    private final String lastTransitionReason;
    private final long updatedAtEpochMillis;

    public PlayerTeleportRecord(
        int schemaVersion,
        UUID playerUuid,
        TeleportState state,
        ReturnPoint returnPoint,
        String lastTransitionReason,
        long updatedAtEpochMillis
    ) {
        if (playerUuid == null) {
            throw new IllegalArgumentException("playerUuid must not be null");
        }
        if (state == null) {
            throw new IllegalArgumentException("state must not be null");
        }
        this.schemaVersion = schemaVersion;
        this.playerUuid = playerUuid;
        this.state = state;
        this.returnPoint = returnPoint;
        this.lastTransitionReason = lastTransitionReason == null ? "" : lastTransitionReason;
        this.updatedAtEpochMillis = updatedAtEpochMillis;
    }

    public static PlayerTeleportRecord initial(UUID playerUuid, long nowMillis) {
        return new PlayerTeleportRecord(PocketHomeConstants.SCHEMA_VERSION, playerUuid, TeleportState.OUTSIDE, null, "init", nowMillis);
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public UUID getPlayerUuid() {
        return playerUuid;
    }

    public TeleportState getState() {
        return state;
    }

    public ReturnPoint getReturnPoint() {
        return returnPoint;
    }

    public String getLastTransitionReason() {
        return lastTransitionReason;
    }

    public long getUpdatedAtEpochMillis() {
        return updatedAtEpochMillis;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("schemaVersion", schemaVersion);
        map.put("playerUuid", playerUuid.toString());
        map.put("state", state.name());
        map.put("returnPoint", returnPoint == null ? null : returnPoint.toMap());
        map.put("lastTransitionReason", lastTransitionReason);
        map.put("updatedAtEpochMillis", updatedAtEpochMillis);
        return map;
    }

    @SuppressWarnings("unchecked")
    public static PlayerTeleportRecord fromMap(Map<String, Object> map, UUID fallbackUuid, long nowMillis) {
        if (map == null) {
            return initial(fallbackUuid, nowMillis);
        }
        UUID uuid = fallbackUuid;
        Object uuidObj = map.get("playerUuid");
        if (uuidObj instanceof String) {
            try {
                uuid = UUID.fromString(((String) uuidObj).trim());
            } catch (IllegalArgumentException ignored) {
                uuid = fallbackUuid;
            }
        }
        TeleportState state = TeleportState.OUTSIDE;
        Object stateObj = map.get("state");
        if (stateObj instanceof String) {
            try {
                state = TeleportState.valueOf(((String) stateObj).trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                state = TeleportState.OUTSIDE;
            }
        }
        ReturnPoint rp = null;
        Object rpObj = map.get("returnPoint");
        if (rpObj instanceof Map) {
            try {
                rp = ReturnPoint.fromMap((Map<String, Object>) rpObj);
            } catch (IllegalArgumentException ignored) {
                rp = null;
            }
        }
        int schema = map.get("schemaVersion") instanceof Number
            ? ((Number) map.get("schemaVersion")).intValue()
            : PocketHomeConstants.SCHEMA_VERSION;
        String reason = map.get("lastTransitionReason") == null ? "" : String.valueOf(map.get("lastTransitionReason"));
        long updated = map.get("updatedAtEpochMillis") instanceof Number
            ? ((Number) map.get("updatedAtEpochMillis")).longValue()
            : nowMillis;
        return new PlayerTeleportRecord(schema, uuid, state, rp, reason, updated);
    }
}
