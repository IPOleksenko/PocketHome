package io.github.ipoleksenko.pockethome.mc1211.neoforge;

import io.github.ipoleksenko.pockethome.core.config.ExtraBlockEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.Map;
import java.util.Optional;

/**
 * Safely resolves block IDs and blockstate properties from PocketHome configuration.
 * Missing blocks from removed mods emit a clear warning and never crash world loading.
 */
public final class PocketHomeBlockHelper {
    private PocketHomeBlockHelper() {
    }

    public static BlockState resolveExtraBlockState(ExtraBlockEntry entry) {
        ResourceLocation id = ResourceLocation.tryParse(entry.getBlockId());
        if (id == null) {
            PocketHomeMod.LOGGER.warn("[PocketHome] Invalid extra block identifier '{}'; skipping.", entry.getBlockId());
            return null;
        }
        Optional<Block> blockOpt = BuiltInRegistries.BLOCK.getOptional(id);
        if (blockOpt.isEmpty()) {
            PocketHomeMod.LOGGER.warn(
                "[PocketHome] Extra block '{}' is not registered (missing mod?); skipping safely without crashing.",
                entry.getBlockId()
            );
            return null;
        }
        Block block = blockOpt.get();
        if (block == Blocks.AIR && !id.equals(ResourceLocation.withDefaultNamespace("air"))) {
            PocketHomeMod.LOGGER.warn(
                "[PocketHome] Extra block '{}' resolved to air (missing registration?); skipping safely.",
                entry.getBlockId()
            );
            return null;
        }

        BlockState state = block.defaultBlockState();
        for (Map.Entry<String, String> propEntry : entry.getProperties().entrySet()) {
            Property<?> property = block.getStateDefinition().getProperty(propEntry.getKey());
            if (property == null) {
                PocketHomeMod.LOGGER.warn(
                    "[PocketHome] Unknown property '{}' on block '{}'; ignoring property.",
                    propEntry.getKey(),
                    entry.getBlockId()
                );
                continue;
            }
            state = applyPropertyValue(state, property, propEntry.getValue(), entry.getBlockId());
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState applyPropertyValue(
        BlockState state,
        Property<T> property,
        String rawValue,
        String blockId
    ) {
        Optional<T> parsed = property.getValue(rawValue);
        if (parsed.isPresent()) {
            return state.setValue(property, parsed.get());
        }
        PocketHomeMod.LOGGER.warn(
            "[PocketHome] Invalid value '{}' for property '{}' on block '{}'; keeping default.",
            rawValue,
            property.getName(),
            blockId
        );
        return state;
    }
}
