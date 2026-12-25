package io.github.ipoleksenko.pockethome.mc1211.fabric.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.ExtraBlockEntry;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigValidator;
import io.github.ipoleksenko.pockethome.core.geometry.PlatformGeometry;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import io.github.ipoleksenko.pockethome.mc1211.fabric.PocketHomeMod;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Standard Fabric config integration via Mod Menu + Cloth Config (no custom settings GUI).
 */
public final class PocketHomeModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        if (!FabricLoader.getInstance().isModLoaded("cloth-config")) {
            return parent -> null;
        }
        return ClothConfigScreenFactory::create;
    }

    public static Screen createConfigScreen(Screen parent) {
        if (!FabricLoader.getInstance().isModLoaded("cloth-config")) {
            return null;
        }
        return ClothConfigScreenFactory.create(parent);
    }

    private static final class ClothConfigScreenFactory {
        static Screen create(Screen parent) {
            PocketHomeConfigStore store = PocketHomeMod.CONFIG_STORE;
            PocketHomeConfig current = PocketHomeClient.getDisplayConfig();
            boolean locked = PocketHomeClient.isWorldRunning() || store.isLocked();
            boolean editable = !locked;
            int maxAllowedBuild = PocketHomeMod.VERSION_TOP_EXCLUSIVE_Y - PocketHomeConstants.SPAWN_OFFSET_ABOVE_MAX_BUILD_HEIGHT - 1;

            AtomicReference<Integer> maxBuildRef = new AtomicReference<>(current.getMaxBuildHeight());
            AtomicReference<Integer> platformRef = new AtomicReference<>(current.getPlatformSize());
            AtomicReference<Integer> borderRef = new AtomicReference<>(current.getBorderRadiusChunks());
            AtomicReference<Integer> delayRef = new AtomicReference<>(current.getTeleportDelaySeconds());
            List<String> initialExtras = new ArrayList<>();
            for (ExtraBlockEntry e : current.getExtraBlocks()) {
                initialExtras.add(formatExtra(e));
            }
            AtomicReference<List<String>> extrasRef = new AtomicReference<>(initialExtras);

            ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.translatable("text.pockethome.config.title"))
                .setEditable(editable);

            ConfigCategory general = builder.getOrCreateCategory(Component.translatable("text.pockethome.config.category.general"));
            ConfigEntryBuilder eb = builder.entryBuilder();

            if (locked) {
                general.addEntry(eb.startTextDescription(
                    Component.translatable("text.pockethome.config.locked_warning").withColor(0xFF8080)
                ).build());
            }

            general.addEntry(eb.startIntField(Component.translatable("text.pockethome.config.max_build_height"), current.getMaxBuildHeight())
                .setMin(PocketHomeConstants.MIN_BUILD_HEIGHT)
                .setMax(maxAllowedBuild)
                .setDefaultValue(PocketHomeConstants.DEFAULT_MAX_BUILD_HEIGHT)
                .setTooltip(Component.translatable("text.pockethome.config.max_build_height.tooltip"))
                .requireRestart()
                .setSaveConsumer(maxBuildRef::set)
                .build());

            general.addEntry(eb.startIntField(Component.translatable("text.pockethome.config.platform_size"), current.getPlatformSize())
                .setMin(1)
                .setMax(PocketHomeConstants.MAX_PLATFORM_SIZE)
                .setDefaultValue(PocketHomeConstants.DEFAULT_PLATFORM_SIZE)
                .setTooltip(Component.translatable("text.pockethome.config.platform_size.tooltip"))
                .setErrorSupplier(val -> {
                    platformRef.set(val);
                    int minR = new PlatformGeometry(val).minimumBorderRadiusChunks();
                    if (borderRef.get() < minR) {
                        return java.util.Optional.of(Component.literal("Border radius must be >= " + minR + " chunks for platform size " + val + "."));
                    }
                    return java.util.Optional.empty();
                })
                .requireRestart()
                .setSaveConsumer(platformRef::set)
                .build());

            general.addEntry(eb.startIntField(Component.translatable("text.pockethome.config.border_radius"), current.getBorderRadiusChunks())
                .setMin(1)
                .setMax(1875000)
                .setDefaultValue(PocketHomeConstants.DEFAULT_BORDER_RADIUS_CHUNKS)
                .setTooltip(Component.translatable("text.pockethome.config.border_radius.tooltip"))
                .setErrorSupplier(val -> {
                    borderRef.set(val);
                    int minR = new PlatformGeometry(platformRef.get()).minimumBorderRadiusChunks();
                    if (val < minR) {
                        return java.util.Optional.of(Component.literal("Minimum border radius for platform size " + platformRef.get() + " is " + minR + " chunk(s)."));
                    }
                    return java.util.Optional.empty();
                })
                .requireRestart()
                .setSaveConsumer(borderRef::set)
                .build());

            general.addEntry(eb.startIntField(Component.translatable("text.pockethome.config.teleport_delay"), current.getTeleportDelaySeconds())
                .setMin(0)
                .setMax(PocketHomeConstants.MAX_TELEPORT_DELAY_SECONDS)
                .setDefaultValue(PocketHomeConstants.DEFAULT_TELEPORT_DELAY_SECONDS)
                .setTooltip(Component.translatable("text.pockethome.config.teleport_delay.tooltip"))
                .requireRestart()
                .setSaveConsumer(delayRef::set)
                .build());

            general.addEntry(eb.startStrList(Component.translatable("text.pockethome.config.extra_blocks"), initialExtras)
                .setDefaultValue(List.of())
                .setTooltip(Component.translatable("text.pockethome.config.extra_blocks.tooltip"))
                .requireRestart()
                .setSaveConsumer(extrasRef::set)
                .build());

            builder.setSavingRunnable(() -> {
                if (PocketHomeClient.isWorldRunning() || store.isLocked()) {
                    PocketHomeMod.LOGGER.warn("[PocketHome] {}", PocketHomeMessages.CONFIG_LOCKED_EN);
                    return;
                }
                List<ExtraBlockEntry> parsedExtras = new ArrayList<>();
                for (String raw : extrasRef.get()) {
                    ExtraBlockEntry e = parseExtra(raw);
                    if (e != null) parsedExtras.add(e);
                }
                PocketHomeConfig candidate = new PocketHomeConfig(
                    maxBuildRef.get(), platformRef.get(), borderRef.get(), delayRef.get(), parsedExtras
                );
                try {
                    PocketHomeConfigValidator.ValidationResult res = store.saveCandidate(candidate);
                    if (!res.isValid()) {
                        PocketHomeMod.LOGGER.warn("[PocketHome] Rejected invalid config from Cloth Config: {}", res.getErrors());
                    }
                    for (String w : res.getWarnings()) {
                        PocketHomeMod.LOGGER.warn("[PocketHome] Config warning: {}", w);
                    }
                } catch (Exception ex) {
                    PocketHomeMod.LOGGER.error("[PocketHome] Failed saving config from Cloth Config", ex);
                }
            });

            return builder.build();
        }

        private static String formatExtra(ExtraBlockEntry e) {
            StringBuilder props = new StringBuilder();
            for (Map.Entry<String, String> p : e.getProperties().entrySet()) {
                if (props.length() > 0) props.append(',');
                props.append(p.getKey()).append('=').append(p.getValue());
            }
            return e.getBlockId() + "|" + props + "|" + e.getRelativeX() + "|" + e.getRelativeZ() + "|" + e.getHeightAboveBedrock();
        }

        private static ExtraBlockEntry parseExtra(String raw) {
            if (raw == null || raw.trim().isEmpty()) return null;
            String[] parts = raw.split("\\|", -1);
            if (parts.length != 5) {
                PocketHomeMod.LOGGER.warn("[PocketHome] Ignoring malformed extra block entry '{}'", raw);
                return null;
            }
            try {
                Map<String, String> props = new LinkedHashMap<>();
                if (!parts[1].trim().isEmpty()) {
                    for (String kv : parts[1].split(",")) {
                        int eq = kv.indexOf('=');
                        if (eq > 0 && eq < kv.length() - 1) props.put(kv.substring(0, eq).trim(), kv.substring(eq + 1).trim());
                    }
                }
                return new ExtraBlockEntry(parts[0].trim(), props,
                    Integer.parseInt(parts[2].trim()), Integer.parseInt(parts[3].trim()), Integer.parseInt(parts[4].trim()));
            } catch (Exception ex) {
                PocketHomeMod.LOGGER.warn("[PocketHome] Ignoring invalid extra block entry '{}': {}", raw, ex.getMessage());
                return null;
            }
        }
    }
}
