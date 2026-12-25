package io.github.ipoleksenko.pockethome.core.config;

/**
 * Thrown when an attempt is made to modify PocketHome settings while a world or server is running.
 */
public final class ConfigLockException extends IllegalStateException {
    public ConfigLockException(String message) {
        super(message);
    }
}
