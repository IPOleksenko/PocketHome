package io.github.ipoleksenko.pockethome.mc1122.forge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.ExtraBlockEntry;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigValidator;
import net.minecraftforge.common.config.Configuration;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Built-in Forge Configuration (config/pockethome.cfg) backing Forge's native GuiConfig screen.
 * All entries require MC/world restart so active worlds remain strictly immutable.
 */
public final class PocketHomeForgeConfig {
    public static final String CATEGORY_GENERAL = "general";
    public static Configuration CONFIG;

    public static void init(File file, int versionTopExclusiveY) {
        CONFIG = new Configuration(file);
        CONFIG.load();
        readAndValidate(versionTopExclusiveY);
        if (CONFIG.hasChanged()) {
            CONFIG.save();
        }
    }

    public static PocketHomeConfig readAndValidate(int versionTopExclusiveY) {
        CONFIG.addCustomCategoryComment(CATEGORY_GENERAL,
            "PocketHome settings. All changes require restarting the world/server to take effect.");

        int maxBuild = CONFIG.getInt(
            "maxBuildHeight", CATEGORY_GENERAL, 249, PocketHomeConstants.MIN_BUILD_HEIGHT, 249,
            "Maximum allowed build height inside PocketHome. Spawn Y = maxBuildHeight + 5."
        );
        CONFIG.get(CATEGORY_GENERAL, "maxBuildHeight", 249).setRequiresMcRestart(true).setRequiresWorldRestart(true);

        int platformSize = CONFIG.getInt(
            "platformSize", CATEGORY_GENERAL, PocketHomeConstants.DEFAULT_PLATFORM_SIZE, 1, PocketHomeConstants.MAX_PLATFORM_SIZE,
            "Square Y=0 bedrock platform width centered at (0, 0)."
        );
        CONFIG.get(CATEGORY_GENERAL, "platformSize", PocketHomeConstants.DEFAULT_PLATFORM_SIZE).setRequiresMcRestart(true).setRequiresWorldRestart(true);

        int borderRadius = CONFIG.getInt(
            "borderRadiusChunks", CATEGORY_GENERAL, PocketHomeConstants.DEFAULT_BORDER_RADIUS_CHUNKS, 1, 1875000,
            "World border radius in chunks centered at (0, 0). Must enclose the bedrock platform."
        );
        CONFIG.get(CATEGORY_GENERAL, "borderRadiusChunks", PocketHomeConstants.DEFAULT_BORDER_RADIUS_CHUNKS).setRequiresMcRestart(true).setRequiresWorldRestart(true);

        int delaySec = CONFIG.getInt(
            "teleportDelaySeconds", CATEGORY_GENERAL, PocketHomeConstants.DEFAULT_TELEPORT_DELAY_SECONDS, 0, PocketHomeConstants.MAX_TELEPORT_DELAY_SECONDS,
            "Server-side warmup delay before teleporting (seconds)."
        );
        CONFIG.get(CATEGORY_GENERAL, "teleportDelaySeconds", PocketHomeConstants.DEFAULT_TELEPORT_DELAY_SECONDS).setRequiresMcRestart(true).setRequiresWorldRestart(true);

        String[] extraLines = CONFIG.getStringList(
            "extraBlocks", CATEGORY_GENERAL,
            new String[0],
            "One-time starter blocks placed strictly on first creation. Format: blockId|prop=val|relX|relZ|heightAboveBedrock"
        );
        CONFIG.get(CATEGORY_GENERAL, "extraBlocks", new String[0]).setRequiresMcRestart(true).setRequiresWorldRestart(true);

        List<ExtraBlockEntry> extras = new ArrayList<ExtraBlockEntry>();
        for (String line : extraLines) {
            ExtraBlockEntry e = parseExtra(line);
            if (e != null) extras.add(e);
        }
        PocketHomeConfig raw = new PocketHomeConfig(maxBuild, platformSize, borderRadius, delaySec, extras);
        PocketHomeConfigValidator.ValidationResult res = PocketHomeConfigValidator.sanitizeForStartup(raw, versionTopExclusiveY);
        for (String w : res.getWarnings()) {
            PocketHomeMod.LOGGER.warn("[PocketHome] Config warning: {}", w);
        }
        return res.getSanitizedConfig();
    }

    private static ExtraBlockEntry parseExtra(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        String[] parts = raw.split("\\|", -1);
        if (parts.length != 5) {
            PocketHomeMod.LOGGER.warn("[PocketHome] Ignoring malformed extraBlocks entry '{}'", raw);
            return null;
        }
        try {
            Map<String, String> props = new LinkedHashMap<String, String>();
            String propRaw = parts[1].trim();
            if (!propRaw.isEmpty()) {
                for (String kv : propRaw.split(",")) {
                    int eq = kv.indexOf('=');
                    if (eq > 0 && eq < kv.length() - 1) props.put(kv.substring(0, eq).trim(), kv.substring(eq + 1).trim());
                }
            }
            return new ExtraBlockEntry(parts[0].trim(), props,
                Integer.parseInt(parts[2].trim()), Integer.parseInt(parts[3].trim()), Integer.parseInt(parts[4].trim()));
        } catch (Exception e) {
            PocketHomeMod.LOGGER.warn("[PocketHome] Invalid extraBlocks entry '{}': {}", raw, e.getMessage());
            return null;
        }
    }
}
