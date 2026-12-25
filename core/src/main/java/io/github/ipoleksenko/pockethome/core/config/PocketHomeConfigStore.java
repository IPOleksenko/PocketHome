package io.github.ipoleksenko.pockethome.core.config;

import io.github.ipoleksenko.pockethome.core.util.MiniJson;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

/**
 * Handles loading, saving, and enforcing runtime immutability of PocketHome settings.
 * Once {@link #lockForActiveWorld()} is called, configuration changes are strictly rejected
 * until {@link #unlockAfterWorldStopped()} is invoked after full shutdown.
 */
public final class PocketHomeConfigStore {
    private final Path configFile;
    private final int versionTopExclusiveY;
    private volatile PocketHomeConfig activeConfig;
    private volatile boolean locked;

    public PocketHomeConfigStore(Path configFile, int versionTopExclusiveY) {
        this.configFile = configFile;
        this.versionTopExclusiveY = versionTopExclusiveY;
        this.activeConfig = PocketHomeConfig.defaultsForVersionCeiling(versionTopExclusiveY);
        this.locked = false;
    }

    public Path getConfigFile() {
        return configFile;
    }

    public int getVersionTopExclusiveY() {
        return versionTopExclusiveY;
    }

    public PocketHomeConfig getActiveConfig() {
        return activeConfig;
    }

    public boolean isLocked() {
        return locked;
    }

    public synchronized void lockForActiveWorld() {
        this.locked = true;
    }

    public synchronized void unlockAfterWorldStopped() {
        this.locked = false;
    }

    /**
     * Loads settings from disk (creating defaults if missing) and sanitizes against version limits.
     */
    public synchronized PocketHomeConfigValidator.ValidationResult loadFromDisk() throws IOException {
        if (!Files.exists(configFile)) {
            PocketHomeConfig defaults = PocketHomeConfig.defaultsForVersionCeiling(versionTopExclusiveY);
            PocketHomeConfigValidator.ValidationResult res =
                PocketHomeConfigValidator.sanitizeForStartup(defaults, versionTopExclusiveY);
            this.activeConfig = res.getSanitizedConfig();
            writeAtomically(this.activeConfig);
            return res;
        }
        String content = new String(Files.readAllBytes(configFile), StandardCharsets.UTF_8);
        Map<String, Object> raw = MiniJson.parseObject(content);
        PocketHomeConfig parsed = PocketHomeConfig.fromMap(raw);
        PocketHomeConfigValidator.ValidationResult res =
            PocketHomeConfigValidator.sanitizeForStartup(parsed, versionTopExclusiveY);
        this.activeConfig = res.getSanitizedConfig();
        return res;
    }

    /**
     * Applies and persists new settings ONLY when no world or server is running.
     */
    public synchronized PocketHomeConfigValidator.ValidationResult saveCandidate(PocketHomeConfig candidate) throws IOException {
        if (locked) {
            throw new ConfigLockException(
                "PocketHome settings cannot be changed while a world or server is running. "
                    + "Stop the world/server completely, change settings, and restart."
            );
        }
        PocketHomeConfigValidator.ValidationResult validation =
            PocketHomeConfigValidator.validate(candidate, versionTopExclusiveY);
        if (!validation.isValid()) {
            return validation;
        }
        this.activeConfig = candidate;
        writeAtomically(candidate);
        return validation;
    }

    /**
     * Validates a candidate without mutating or persisting anything (safe while locked).
     */
    public PocketHomeConfigValidator.ValidationResult validateCandidate(PocketHomeConfig candidate) {
        return PocketHomeConfigValidator.validate(candidate, versionTopExclusiveY);
    }

    public List<String> getValidationErrorsForCandidate(PocketHomeConfig candidate) {
        return validateCandidate(candidate).getErrors();
    }

    private void writeAtomically(PocketHomeConfig config) throws IOException {
        Path parent = configFile.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        String json = MiniJson.stringify(config.toMap()) + "\n";
        Path tmp = configFile.resolveSibling(configFile.getFileName().toString() + ".tmp");
        Files.write(tmp, json.getBytes(StandardCharsets.UTF_8));
        try {
            Files.move(tmp, configFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, configFile, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
