package io.github.ipoleksenko.pockethome.core.text;

import io.github.ipoleksenko.pockethome.core.util.MiniJson;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Loads PocketHome's base English localization and supports user-editable overrides or custom
 * language files placed under {@code config/pockethome/lang/<locale>.json} (in addition to
 * standard Minecraft resource packs overriding {@code assets/pockethome/lang/<locale>.json}).
 */
public final class PocketHomeLocalization {
    private static volatile Map<String, String> overrides = Collections.emptyMap();

    private PocketHomeLocalization() {
    }

    public static void loadOverrides(Path langDir, String activeLocale) {
        Map<String, String> merged = new LinkedHashMap<String, String>();
        if (langDir == null) {
            overrides = Collections.emptyMap();
            return;
        }
        try {
            Files.createDirectories(langDir);
            loadFileInto(langDir.resolve("en_us.json"), merged);
            if (activeLocale != null && !activeLocale.trim().isEmpty()) {
                String normalized = activeLocale.trim().toLowerCase();
                if (!normalized.equals("en_us")) {
                    loadFileInto(langDir.resolve(normalized + ".json"), merged);
                }
            }
        } catch (IOException ignored) {
            // Fall back to bundled English strings if override directory cannot be read.
        }
        overrides = Collections.unmodifiableMap(merged);
    }

    private static void loadFileInto(Path file, Map<String, String> target) {
        if (!Files.exists(file)) {
            return;
        }
        try {
            String raw = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            Map<String, Object> parsed = MiniJson.parseObject(raw);
            for (Map.Entry<String, Object> e : parsed.entrySet()) {
                if (e.getValue() != null) {
                    target.put(e.getKey(), String.valueOf(e.getValue()));
                }
            }
        } catch (Exception ignored) {
            // Ignore malformed custom translation files rather than crashing the game.
        }
    }

    public static String translate(String key, String fallbackEnglish, Object... args) {
        String template = overrides.getOrDefault(key, fallbackEnglish);
        if (args == null || args.length == 0) {
            return template;
        }
        try {
            return String.format(template, args);
        } catch (Exception ignored) {
            return template;
        }
    }
}
