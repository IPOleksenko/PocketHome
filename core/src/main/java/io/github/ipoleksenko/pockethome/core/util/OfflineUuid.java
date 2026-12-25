package io.github.ipoleksenko.pockethome.core.util;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Deterministic offline UUID generator for Minecraft versions prior to 1.7.6 (e.g. 1.0.0)
 * where Mojang had not yet introduced native account UUIDs on player entities.
 */
public final class OfflineUuid {
    private OfflineUuid() {
    }

    public static UUID fromPlayerName(String playerName) {
        if (playerName == null || playerName.trim().isEmpty()) {
            throw new IllegalArgumentException("Player name must not be blank");
        }
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + playerName.trim()).getBytes(StandardCharsets.UTF_8));
    }
}
