package io.github.ipoleksenko.pockethome.mc1152.fabric;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.FuzzyOffsetBiomeZoomer;
import net.minecraft.world.level.dimension.DimensionType;

import java.io.File;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-UUID DimensionType for MC 1.14.4-1.15.2. Redirects getStorageFolder directly to
 * saves/PocketHome/<UUID>/ and maps deterministically to a unique integer ID synced to clients.
 */
public final class PocketHomeDimensionType extends DimensionType {
    private static final Map<UUID, PocketHomeDimensionType> BY_UUID = new ConcurrentHashMap<>();
    private static final Map<Integer, PocketHomeDimensionType> BY_ID = new ConcurrentHashMap<>();

    public final UUID ownerUuid;

    private PocketHomeDimensionType(int id, UUID ownerUuid) {
        super(id, "", "", PocketHomeDimension::new, true, FuzzyOffsetBiomeZoomer.INSTANCE);
        this.ownerUuid = ownerUuid;
    }

    public static int computeDimensionId(UUID ownerUuid) {
        int h = (ownerUuid.hashCode() & 0x3FFFFFFF);
        return 10000 + (h % 900000);
    }

    @SuppressWarnings("unchecked")
    public static synchronized PocketHomeDimensionType getOrRegister(UUID ownerUuid, int dimId) {
        PocketHomeDimensionType existing = BY_UUID.get(ownerUuid);
        if (existing != null) return existing;
        int id = dimId;
        while (BY_ID.containsKey(id) && !BY_ID.get(id).ownerUuid.equals(ownerUuid)) id++;
        PocketHomeDimensionType dt = new PocketHomeDimensionType(id, ownerUuid);
        ResourceLocation rl = new ResourceLocation(PocketHomeConstants.MOD_ID, PocketHomeConstants.dimensionPathFor(ownerUuid.toString()));
        try {
            if (Registry.DIMENSION_TYPE instanceof MappedRegistry) {
                ((MappedRegistry<DimensionType>) Registry.DIMENSION_TYPE).registerMapping(id + 1, rl, dt);
            }
        } catch (Throwable ignored) {}
        BY_UUID.put(ownerUuid, dt);
        BY_ID.put(id, dt);
        return dt;
    }

    public static PocketHomeDimensionType byUuid(UUID ownerUuid) { return BY_UUID.get(ownerUuid); }
    public static PocketHomeDimensionType byId(int id) { return BY_ID.get(id); }

    @Override
    public File getStorageFolder(File baseFolder) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null) {
            return new File(mgr.getPocketHomeRoot().toFile(), this.ownerUuid.toString());
        }
        return new File(new File(baseFolder.getParentFile(), "PocketHome"), this.ownerUuid.toString());
    }
}
