package io.github.ipoleksenko.pockethome.core.security;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;

import java.nio.file.Path;
import java.util.UUID;

/**
 * Resolves isolated personal world directories strictly by player UUID:
 * {@code <savesRoot>/PocketHome/<UUID>/}.
 * Never uses player nicknames and guards against path traversal.
 */
public final class PocketHomePaths {
    private PocketHomePaths() {
    }

    public static Path pocketHomeRoot(Path savesRoot) {
        if (savesRoot == null) {
            throw new IllegalArgumentException("savesRoot must not be null");
        }
        return savesRoot.toAbsolutePath().normalize().resolve(PocketHomeConstants.SAVES_SUBFOLDER);
    }

    public static Path playerWorldDir(Path savesRoot, UUID ownerUuid) {
        if (ownerUuid == null) {
            throw new IllegalArgumentException("ownerUuid must not be null");
        }
        Path root = pocketHomeRoot(savesRoot);
        String folderName = ownerUuid.toString().toLowerCase();
        Path resolved = root.resolve(folderName).normalize();
        if (!resolved.startsWith(root) || !resolved.getFileName().toString().equals(folderName)) {
            throw new SecurityException("Resolved PocketHome path escaped root directory: " + resolved);
        }
        return resolved;
    }

    public static Path worldStateFile(Path savesRoot, UUID ownerUuid) {
        return playerWorldDir(savesRoot, ownerUuid)
            .resolve("data")
            .resolve(PocketHomeConstants.WORLD_STATE_FILE_NAME);
    }

    public static Path returnStateFile(Path savesRoot, UUID ownerUuid) {
        return playerWorldDir(savesRoot, ownerUuid)
            .resolve("data")
            .resolve(PocketHomeConstants.RETURN_STATE_FILE_NAME);
    }
}
