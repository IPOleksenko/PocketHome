package io.github.ipoleksenko.pockethome.mc1211.neoforge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.ExtraBlockEntry;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigValidator;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Built-in NeoForge ModConfigSpec (pockethome-common.toml) backing NeoForge's native ConfigurationScreen.
 * All settings are marked gameRestart() and snapshotted once before world/server start so they remain
 * immutable during a running session.
 */
public final class PocketHomeNeoForgeConfig {
    public static final PocketHomeNeoForgeConfig INSTANCE;
    public static final ModConfigSpec SPEC;

    static {
        Pair<PocketHomeNeoForgeConfig, ModConfigSpec> pair = new ModConfigSpec.Builder().configure(PocketHomeNeoForgeConfig::new);
        INSTANCE = pair.getLeft();
        SPEC = pair.getRight();
    }

    public final ModConfigSpec.IntValue maxBuildHeight;
    public final ModConfigSpec.IntValue platformSize;
    public final ModConfigSpec.IntValue borderRadiusChunks;
    public final ModConfigSpec.IntValue teleportDelaySeconds;
    public final ModConfigSpec.ConfigValue<List<? extends String>> extraBlocks;

    private PocketHomeNeoForgeConfig(ModConfigSpec.Builder builder) {
        builder.push("general");
        maxBuildHeight = builder
            .comment("Maximum allowed build height inside PocketHome. Spawn Y = maxBuildHeight + 5.")
            .translation("pockethome.configuration.maxBuildHeight")
            .gameRestart()
            .defineInRange("maxBuildHeight", PocketHomeConstants.DEFAULT_MAX_BUILD_HEIGHT, PocketHomeConstants.MIN_BUILD_HEIGHT, 313);
        platformSize = builder
            .comment("Square Y=0 bedrock platform width in blocks, symmetric around (0, 0).")
            .translation("pockethome.configuration.platformSize")
            .gameRestart()
            .defineInRange("platformSize", PocketHomeConstants.DEFAULT_PLATFORM_SIZE, 1, PocketHomeConstants.MAX_PLATFORM_SIZE);
        borderRadiusChunks = builder
            .comment("World border radius in chunks centered at (0, 0). Must enclose the bedrock platform.")
            .translation("pockethome.configuration.borderRadiusChunks")
            .gameRestart()
            .defineInRange("borderRadiusChunks", PocketHomeConstants.DEFAULT_BORDER_RADIUS_CHUNKS, 1, 1875000);
        teleportDelaySeconds = builder
            .comment("Server-side warmup delay before teleporting (seconds).")
            .translation("pockethome.configuration.teleportDelaySeconds")
            .gameRestart()
            .defineInRange("teleportDelaySeconds", PocketHomeConstants.DEFAULT_TELEPORT_DELAY_SECONDS, 0, PocketHomeConstants.MAX_TELEPORT_DELAY_SECONDS);
        extraBlocks = builder
            .comment("One-time starter blocks placed on first world creation. Format: blockId|prop=val,prop2=val2|relX|relZ|heightAboveBedrock")
            .translation("pockethome.configuration.extraBlocks")
            .gameRestart()
            .defineListAllowEmpty(
                "extraBlocks",
                Collections.emptyList(),
                () -> "blockId||0|0|1",
                obj -> obj instanceof String && !((String) obj).trim().isEmpty()
            );
        builder.pop();
    }

    public static PocketHomeConfig toValidatedPocketHomeConfig(int versionTopExclusiveY) {
        List<ExtraBlockEntry> parsedExtras = new ArrayList<>();
        for (String line : INSTANCE.extraBlocks.get()) {
            ExtraBlockEntry e = parseExtraBlockLine(line);
            if (e != null) {
                parsedExtras.add(e);
            }
        }
        PocketHomeConfig raw = new PocketHomeConfig(
            INSTANCE.maxBuildHeight.get(),
            INSTANCE.platformSize.get(),
            INSTANCE.borderRadiusChunks.get(),
            INSTANCE.teleportDelaySeconds.get(),
            parsedExtras
        );
        PocketHomeConfigValidator.ValidationResult res = PocketHomeConfigValidator.sanitizeForStartup(raw, versionTopExclusiveY);
        for (String w : res.getWarnings()) {
            PocketHomeMod.LOGGER.warn("[PocketHome] Config warning: {}", w);
        }
        return res.getSanitizedConfig();
    }

    public static ExtraBlockEntry parseExtraBlockLine(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        String[] parts = raw.split("\\|", -1);
        if (parts.length != 5) {
            PocketHomeMod.LOGGER.warn("[PocketHome] Ignoring malformed extraBlocks entry '{}'; expected blockId|props|dX|dZ|+Y", raw);
            return null;
        }
        try {
            String blockId = parts[0].trim();
            Map<String, String> props = new LinkedHashMap<>();
            String propRaw = parts[1].trim();
            if (!propRaw.isEmpty()) {
                for (String kv : propRaw.split(",")) {
                    int eq = kv.indexOf('=');
                    if (eq > 0 && eq < kv.length() - 1) {
                        props.put(kv.substring(0, eq).trim(), kv.substring(eq + 1).trim());
                    }
                }
            }
            int dx = Integer.parseInt(parts[2].trim());
            int dz = Integer.parseInt(parts[3].trim());
            int dy = Integer.parseInt(parts[4].trim());
            return new ExtraBlockEntry(blockId, props, dx, dz, dy);
        } catch (Exception e) {
            PocketHomeMod.LOGGER.warn("[PocketHome] Ignoring invalid extraBlocks entry '{}': {}", raw, e.getMessage());
            return null;
        }
    }
}
