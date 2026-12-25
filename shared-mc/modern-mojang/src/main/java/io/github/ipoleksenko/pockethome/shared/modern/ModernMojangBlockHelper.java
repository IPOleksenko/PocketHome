package io.github.ipoleksenko.pockethome.shared.modern;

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
 * Shared safe block & blockstate resolver for 1.20.1 and 1.21.1 across
 * Fabric, Quilt, Forge, and NeoForge.
 * Missing blocks from removed mods emit a clear warning and never crash world loading.
 */
public final class ModernMojangBlockHelper {
    private ModernMojangBlockHelper() {
    }

    public static BlockState resolveExtraBlockState(ExtraBlockEntry entry) {
        ResourceLocation id = ResourceLocation.tryParse(entry.getBlockId());
        if (id == null) {
            System.err.println("[PocketHome] Invalid extra block identifier '" + entry.getBlockId() + "'; skipping.");
            return null;
        }
        Optional<Block> blockOpt = BuiltInRegistries.BLOCK.getOptional(id);
        if (!blockOpt.isPresent()) {
            System.err.println("[PocketHome] Extra block '" + entry.getBlockId()
                + "' is not registered (missing mod?); skipping safely without crashing.");
            return null;
        }
        Block block = blockOpt.get();
        if (block == Blocks.AIR && !("minecraft".equals(id.getNamespace()) && "air".equals(id.getPath()))) {
            System.err.println("[PocketHome] Extra block '" + entry.getBlockId()
                + "' resolved to air (missing registration?); skipping safely.");
            return null;
        }
        BlockState state = block.defaultBlockState();
        for (Map.Entry<String, String> propEntry : entry.getProperties().entrySet()) {
            Property<?> property = block.getStateDefinition().getProperty(propEntry.getKey());
            if (property == null) {
                System.err.println("[PocketHome] Unknown property '" + propEntry.getKey()
                    + "' on block '" + entry.getBlockId() + "'; ignoring property.");
                continue;
            }
            state = applyPropertyValue(state, property, propEntry.getValue(), entry.getBlockId());
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState applyPropertyValue(
        BlockState state, Property<T> property, String rawValue, String blockId
    ) {
        Optional<T> parsed = property.getValue(rawValue);
        if (parsed.isPresent()) {
            return state.setValue(property, parsed.get());
        }
        System.err.println("[PocketHome] Invalid value '" + rawValue + "' for property '"
            + property.getName() + "' on block '" + blockId + "'; keeping default.");
        return state;
    }
}
