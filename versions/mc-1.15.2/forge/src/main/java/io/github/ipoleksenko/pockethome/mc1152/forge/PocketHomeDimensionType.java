package io.github.ipoleksenko.pockethome.mc1152.forge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.registry.MutableRegistry;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.biome.FuzzedBiomeMagnifier;
import net.minecraft.world.dimension.DimensionType;

import java.io.File;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Per-UUID DimensionType redirecting getDirectory to saves/PocketHome/<UUID>/ on MC 1.15.2 Forge. */
public final class PocketHomeDimensionType extends DimensionType {
    private static final Map<UUID, PocketHomeDimensionType> BY_UUID = new ConcurrentHashMap<>();
    private static final Map<Integer, PocketHomeDimensionType> BY_ID = new ConcurrentHashMap<>();

    public final UUID ownerUuid;

    private PocketHomeDimensionType(int id, UUID ownerUuid) {
        super(id, "", "", PocketHomeDimension::new, true, FuzzedBiomeMagnifier.INSTANCE, null, null);
        this.ownerUuid = ownerUuid;
    }

    public static int computeDimensionId(UUID ownerUuid) {
        return 10000 + ((ownerUuid.hashCode() & 0x3FFFFFFF) % 900000);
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
            if (Registry.DIMENSION_TYPE instanceof MutableRegistry) {
                ((MutableRegistry<DimensionType>) Registry.DIMENSION_TYPE).register(id + 1, rl, dt);
            }
        } catch (Throwable ignored) {}
        BY_UUID.put(ownerUuid, dt);
        BY_ID.put(id, dt);
        return dt;
    }

    public static PocketHomeDimensionType byUuid(UUID ownerUuid) { return BY_UUID.get(ownerUuid); }
    public static PocketHomeDimensionType byId(int id) { return BY_ID.get(id); }

    @Override
    public File getDirectory(File baseFolder) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null) return new File(mgr.getPocketHomeRoot().toFile(), this.ownerUuid.toString());
        return new File(new File(baseFolder.getParentFile(), "PocketHome"), this.ownerUuid.toString());
    }
}
