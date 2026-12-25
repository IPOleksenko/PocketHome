package io.github.ipoleksenko.pockethome.core.config;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.geometry.PlatformGeometry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Validates and clamps PocketHome configuration values against geometric invariants and
 * Minecraft-version hard vertical ceilings.
 */
public final class PocketHomeConfigValidator {

    public static final class ValidationResult {
        private final PocketHomeConfig sanitizedConfig;
        private final List<String> errors;
        private final List<String> warnings;

        public ValidationResult(PocketHomeConfig sanitizedConfig, List<String> errors, List<String> warnings) {
            this.sanitizedConfig = sanitizedConfig;
            this.errors = Collections.unmodifiableList(new ArrayList<String>(errors));
            this.warnings = Collections.unmodifiableList(new ArrayList<String>(warnings));
        }

        public boolean isValid() {
            return errors.isEmpty();
        }

        public PocketHomeConfig getSanitizedConfig() {
            return sanitizedConfig;
        }

        public List<String> getErrors() {
            return errors;
        }

        public List<String> getWarnings() {
            return warnings;
        }
    }

    private PocketHomeConfigValidator() {
    }

    /**
     * Maximum allowed maxBuildHeight for a version whose exclusive top block Y is {@code versionTopExclusiveY}
     * (e.g. 320 in 1.18+, 256 in 1.2–1.17, 128 in 1.0.0).
     * Guarantees spawnY = maxBuildHeight + 5 stays safely inside the world height.
     */
    public static int maxAllowedBuildHeight(int versionTopExclusiveY) {
        return versionTopExclusiveY - PocketHomeConstants.SPAWN_OFFSET_ABOVE_MAX_BUILD_HEIGHT - 2;
    }

    /**
     * Strict validation used by GUI and config-save actions (rejects invalid combinations instead of silently changing them).
     */
    public static ValidationResult validate(PocketHomeConfig config, int versionTopExclusiveY) {
        List<String> errors = new ArrayList<String>();
        List<String> warnings = new ArrayList<String>();

        int maxAllowedBuild = maxAllowedBuildHeight(versionTopExclusiveY);
        int buildHeight = config.getMaxBuildHeight();
        if (buildHeight < PocketHomeConstants.MIN_BUILD_HEIGHT) {
            errors.add("maxBuildHeight (" + buildHeight + ") must be >= " + PocketHomeConstants.MIN_BUILD_HEIGHT);
        } else if (buildHeight > maxAllowedBuild) {
            errors.add(
                "maxBuildHeight (" + buildHeight + ") exceeds version limit " + maxAllowedBuild
                    + " (spawnY = maxBuildHeight + 5 must stay below world top " + versionTopExclusiveY + ")"
            );
        }

        int size = config.getPlatformSize();
        if (size < PocketHomeConstants.MIN_PLATFORM_SIZE || size > PocketHomeConstants.MAX_PLATFORM_SIZE) {
            errors.add(
                "platformSize (" + size + ") must be between "
                    + PocketHomeConstants.MIN_PLATFORM_SIZE + " and " + PocketHomeConstants.MAX_PLATFORM_SIZE
            );
        }

        int border = config.getBorderRadiusChunks();
        if (border < PocketHomeConstants.MIN_BORDER_RADIUS_CHUNKS || border > PocketHomeConstants.MAX_BORDER_RADIUS_CHUNKS) {
            errors.add(
                "borderRadiusChunks (" + border + ") must be between "
                    + PocketHomeConstants.MIN_BORDER_RADIUS_CHUNKS + " and " + PocketHomeConstants.MAX_BORDER_RADIUS_CHUNKS
            );
        } else if (size >= PocketHomeConstants.MIN_PLATFORM_SIZE && size <= PocketHomeConstants.MAX_PLATFORM_SIZE) {
            PlatformGeometry geom = new PlatformGeometry(size);
            int minBorder = geom.minimumBorderRadiusChunks();
            if (!geom.fitsInsideBorder(border)) {
                errors.add(
                    "borderRadiusChunks (" + border + ") is too small for platformSize (" + size
                        + "); minimum required borderRadiusChunks is " + minBorder
                );
            }
        }

        int delay = config.getTeleportDelaySeconds();
        if (delay < PocketHomeConstants.MIN_TELEPORT_DELAY_SECONDS || delay > PocketHomeConstants.MAX_TELEPORT_DELAY_SECONDS) {
            errors.add(
                "teleportDelaySeconds (" + delay + ") must be between "
                    + PocketHomeConstants.MIN_TELEPORT_DELAY_SECONDS + " and " + PocketHomeConstants.MAX_TELEPORT_DELAY_SECONDS
            );
        }

        if (size >= PocketHomeConstants.MIN_PLATFORM_SIZE && size <= PocketHomeConstants.MAX_PLATFORM_SIZE) {
            PlatformGeometry geom = new PlatformGeometry(size);
            for (ExtraBlockEntry entry : config.getExtraBlocks()) {
                if (!geom.isWithinFootprint(entry.getRelativeX(), entry.getRelativeZ())) {
                    warnings.add(
                        "Extra block " + entry.getBlockId() + " at relative (" + entry.getRelativeX() + ", "
                            + entry.getRelativeZ() + ") lies outside platformSize " + size
                    );
                }
                if (PocketHomeConstants.PLATFORM_Y + entry.getHeightAboveBedrock() > Math.min(buildHeight, maxAllowedBuild)) {
                    warnings.add(
                        "Extra block " + entry.getBlockId() + " height +" + entry.getHeightAboveBedrock()
                            + " exceeds maxBuildHeight " + Math.min(buildHeight, maxAllowedBuild)
                    );
                }
            }
        }

        return new ValidationResult(config, errors, warnings);
    }

    /**
     * Startup sanitizer that clamps out-of-range values to safe bounds while emitting clear warnings
     * so corrupted or downgraded configs never crash Minecraft.
     */
    public static ValidationResult sanitizeForStartup(PocketHomeConfig config, int versionTopExclusiveY) {
        List<String> warnings = new ArrayList<String>();
        int maxAllowedBuild = maxAllowedBuildHeight(versionTopExclusiveY);

        int buildHeight = config.getMaxBuildHeight();
        if (buildHeight < PocketHomeConstants.MIN_BUILD_HEIGHT) {
            warnings.add("Clamped maxBuildHeight from " + buildHeight + " to " + PocketHomeConstants.MIN_BUILD_HEIGHT);
            buildHeight = PocketHomeConstants.MIN_BUILD_HEIGHT;
        } else if (buildHeight > maxAllowedBuild) {
            warnings.add(
                "Clamped maxBuildHeight from " + buildHeight + " to version limit " + maxAllowedBuild
                    + " so spawnY stays within world top " + versionTopExclusiveY
            );
            buildHeight = maxAllowedBuild;
        }

        int size = config.getPlatformSize();
        if (size < PocketHomeConstants.MIN_PLATFORM_SIZE) {
            warnings.add("Clamped platformSize from " + size + " to " + PocketHomeConstants.MIN_PLATFORM_SIZE);
            size = PocketHomeConstants.MIN_PLATFORM_SIZE;
        } else if (size > PocketHomeConstants.MAX_PLATFORM_SIZE) {
            warnings.add("Clamped platformSize from " + size + " to " + PocketHomeConstants.MAX_PLATFORM_SIZE);
            size = PocketHomeConstants.MAX_PLATFORM_SIZE;
        }

        PlatformGeometry geom = new PlatformGeometry(size);
        int minBorder = geom.minimumBorderRadiusChunks();
        int border = config.getBorderRadiusChunks();
        if (border < minBorder) {
            warnings.add(
                "Raised borderRadiusChunks from " + border + " to minimum " + minBorder
                    + " to enclose platformSize " + size
            );
            border = minBorder;
        } else if (border > PocketHomeConstants.MAX_BORDER_RADIUS_CHUNKS) {
            warnings.add("Clamped borderRadiusChunks from " + border + " to " + PocketHomeConstants.MAX_BORDER_RADIUS_CHUNKS);
            border = PocketHomeConstants.MAX_BORDER_RADIUS_CHUNKS;
        }

        int delay = config.getTeleportDelaySeconds();
        if (delay < PocketHomeConstants.MIN_TELEPORT_DELAY_SECONDS) {
            warnings.add("Clamped teleportDelaySeconds from " + delay + " to " + PocketHomeConstants.MIN_TELEPORT_DELAY_SECONDS);
            delay = PocketHomeConstants.MIN_TELEPORT_DELAY_SECONDS;
        } else if (delay > PocketHomeConstants.MAX_TELEPORT_DELAY_SECONDS) {
            warnings.add("Clamped teleportDelaySeconds from " + delay + " to " + PocketHomeConstants.MAX_TELEPORT_DELAY_SECONDS);
            delay = PocketHomeConstants.MAX_TELEPORT_DELAY_SECONDS;
        }

        PocketHomeConfig sanitized = new PocketHomeConfig(
            PocketHomeConstants.SCHEMA_VERSION,
            buildHeight,
            size,
            border,
            delay,
            config.getExtraBlocks()
        );
        return new ValidationResult(sanitized, Collections.<String>emptyList(), warnings);
    }
}
