package io.github.ipoleksenko.pockethome.mc1201.fabric.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.config.ExtraBlockEntry;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfig;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigStore;
import io.github.ipoleksenko.pockethome.core.config.PocketHomeConfigValidator;
import io.github.ipoleksenko.pockethome.core.geometry.PlatformGeometry;
import io.github.ipoleksenko.pockethome.core.text.PocketHomeMessages;
import io.github.ipoleksenko.pockethome.mc1201.fabric.PocketHomeMod;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Standard Fabric/Quilt config integration via Mod Menu + Cloth Config (no custom settings GUI).
 */
public final class PocketHomeModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        if (!FabricLoader.getInstance().isModLoaded("cloth-config")) {
            return parent -> null;
        }
        return ClothConfigScreenFactory::create;
    }

    private static final class ClothConfigScreenFactory {
        static Screen create(Screen parent) {
            PocketHomeConfigStore store = PocketHomeMod.CONFIG_STORE;
            PocketHomeConfig current = PocketHomeClient.getDisplayConfig();
            boolean locked = PocketHomeClient.isWorldRunning() || store.isLocked();
            int maxAllowedBuild = PocketHomeMod.VERSION_TOP_EXCLUSIVE_Y - PocketHomeConstants.SPAWN_OFFSET_ABOVE_MAX_BUILD_HEIGHT - 1;

            AtomicReference<Integer> maxBuildRef = new AtomicReference<>(current.getMaxBuildHeight());
            AtomicReference<Integer> platformRef = new AtomicReference<>(current.getPlatformSize());
            AtomicReference<Integer> borderRef = new AtomicReference<>(current.getBorderRadiusChunks());
            AtomicReference<Integer> delayRef = new AtomicReference<>(current.getTeleportDelaySeconds());
            List<String> initialExtras = new ArrayList<>();
            for (ExtraBlockEntry e : current.getExtraBlocks()) {
                StringBuilder props = new StringBuilder();
                for (Map.Entry<String, String> p : e.getProperties().entrySet()) {
                    if (props.length() > 0) props.append(',');
                    props.append(p.getKey()).append('=').append(p.getValue());
                }
                initialExtras.add(e.getBlockId() + "|" + props + "|" + e.getRelativeX() + "|" + e.getRelativeZ() + "|" + e.getHeightAboveBedrock());
            }
            AtomicReference<List<String>> extrasRef = new AtomicReference<>(initialExtras);

            ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(new net.minecraft.network.chat.TranslatableComponent("text.pockethome.config.title"))
                .setEditable(!locked);

            ConfigCategory general = builder.getOrCreateCategory(new net.minecraft.network.chat.TranslatableComponent("text.pockethome.config.category.general"));
            ConfigEntryBuilder eb = builder.entryBuilder();

            if (locked) {
                general.addEntry(eb.startTextDescription(
                    new net.minecraft.network.chat.TranslatableComponent("text.pockethome.config.locked_warning").withStyle(ChatFormatting.RED)
                ).build());
            }

            general.addEntry(eb.startIntField(new net.minecraft.network.chat.TranslatableComponent("text.pockethome.config.max_build_height"), current.getMaxBuildHeight())
                .setMin(PocketHomeConstants.MIN_BUILD_HEIGHT).setMax(maxAllowedBuild)
                .setDefaultValue(PocketHomeConstants.DEFAULT_MAX_BUILD_HEIGHT)
                .setTooltip(new net.minecraft.network.chat.TranslatableComponent("text.pockethome.config.max_build_height.tooltip"))
                .requireRestart().setSaveConsumer(maxBuildRef::set).build());

            general.addEntry(eb.startIntField(new net.minecraft.network.chat.TranslatableComponent("text.pockethome.config.platform_size"), current.getPlatformSize())
                .setMin(1).setMax(PocketHomeConstants.MAX_PLATFORM_SIZE)
                .setDefaultValue(PocketHomeConstants.DEFAULT_PLATFORM_SIZE)
                .setTooltip(new net.minecraft.network.chat.TranslatableComponent("text.pockethome.config.platform_size.tooltip"))
                .setErrorSupplier(val -> {
                    platformRef.set(val);
                    int minR = new PlatformGeometry(val).minimumBorderRadiusChunks();
                    if (borderRef.get() < minR) return java.util.Optional.of(new net.minecraft.network.chat.TextComponent("Border radius must be >= " + minR + " chunks for platform size " + val + "."));
                    return java.util.Optional.empty();
                })
                .requireRestart().setSaveConsumer(platformRef::set).build());

            general.addEntry(eb.startIntField(new net.minecraft.network.chat.TranslatableComponent("text.pockethome.config.border_radius"), current.getBorderRadiusChunks())
                .setMin(1).setMax(1875000)
                .setDefaultValue(PocketHomeConstants.DEFAULT_BORDER_RADIUS_CHUNKS)
                .setTooltip(new net.minecraft.network.chat.TranslatableComponent("text.pockethome.config.border_radius.tooltip"))
                .setErrorSupplier(val -> {
                    borderRef.set(val);
                    int minR = new PlatformGeometry(platformRef.get()).minimumBorderRadiusChunks();
                    if (val < minR) return java.util.Optional.of(new net.minecraft.network.chat.TextComponent("Minimum border radius for platform size " + platformRef.get() + " is " + minR + " chunk(s)."));
                    return java.util.Optional.empty();
                })
                .requireRestart().setSaveConsumer(borderRef::set).build());

            general.addEntry(eb.startIntField(new net.minecraft.network.chat.TranslatableComponent("text.pockethome.config.teleport_delay"), current.getTeleportDelaySeconds())
                .setMin(0).setMax(PocketHomeConstants.MAX_TELEPORT_DELAY_SECONDS)
                .setDefaultValue(PocketHomeConstants.DEFAULT_TELEPORT_DELAY_SECONDS)
                .setTooltip(new net.minecraft.network.chat.TranslatableComponent("text.pockethome.config.teleport_delay.tooltip"))
                .requireRestart().setSaveConsumer(delayRef::set).build());

            general.addEntry(eb.startStrList(new net.minecraft.network.chat.TranslatableComponent("text.pockethome.config.extra_blocks"), initialExtras)
                .setDefaultValue(Collections.emptyList())
                .setTooltip(new net.minecraft.network.chat.TranslatableComponent("text.pockethome.config.extra_blocks.tooltip"))
                .requireRestart().setSaveConsumer(extrasRef::set).build());

            builder.setSavingRunnable(() -> {
                if (PocketHomeClient.isWorldRunning() || store.isLocked()) {
                    PocketHomeMod.LOGGER.warn("[PocketHome] {}", PocketHomeMessages.CONFIG_LOCKED_EN);
                    return;
                }
                List<ExtraBlockEntry> parsedExtras = new ArrayList<>();
                for (String raw : extrasRef.get()) {
                    if (raw == null || raw.trim().isEmpty()) continue;
                    String[] parts = raw.split("\\|", -1);
                    if (parts.length != 5) continue;
                    try {
                        Map<String, String> props = new LinkedHashMap<>();
                        if (!parts[1].trim().isEmpty()) {
                            for (String kv : parts[1].split(",")) {
                                int eq = kv.indexOf('=');
                                if (eq > 0 && eq < kv.length() - 1) props.put(kv.substring(0, eq).trim(), kv.substring(eq + 1).trim());
                            }
                        }
                        parsedExtras.add(new ExtraBlockEntry(parts[0].trim(), props,
                            Integer.parseInt(parts[2].trim()), Integer.parseInt(parts[3].trim()), Integer.parseInt(parts[4].trim())));
                    } catch (Exception ignored) {
                    }
                }
                PocketHomeConfig candidate = new PocketHomeConfig(
                    maxBuildRef.get(), platformRef.get(), borderRef.get(), delayRef.get(), parsedExtras
                );
                try {
                    PocketHomeConfigValidator.ValidationResult res = store.saveCandidate(candidate);
                    if (!res.isValid()) {
                        PocketHomeMod.LOGGER.warn("[PocketHome] Rejected invalid config: {}", res.getErrors());
                    }
                } catch (Exception ex) {
                    PocketHomeMod.LOGGER.error("[PocketHome] Failed saving config", ex);
                }
            });

            return builder.build();
        }
    }
}
