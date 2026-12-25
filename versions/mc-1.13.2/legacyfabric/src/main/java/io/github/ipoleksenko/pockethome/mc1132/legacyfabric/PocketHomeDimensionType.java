package io.github.ipoleksenko.pockethome.mc1132.legacyfabric;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import net.minecraft.util.Identifier;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.dimension.DimensionType;

import java.io.File;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PocketHomeDimensionType extends DimensionType {
    private static final Map<UUID, PocketHomeDimensionType> BY_UUID = new ConcurrentHashMap<>();
    private static final Map<Integer, PocketHomeDimensionType> BY_ID = new ConcurrentHashMap<>();
    public final UUID ownerUuid;

    private PocketHomeDimensionType(int id, UUID ownerUuid) {
        super(id, "", "", () -> new PocketHomeDimension(BY_ID.get(id)));
        this.ownerUuid = ownerUuid;
    }

    public static int computeDimensionId(UUID ownerUuid) {
        return 10000 + ((ownerUuid.hashCode() & 0x3FFFFFFF) % 900000);
    }

    public static synchronized PocketHomeDimensionType getOrRegister(UUID ownerUuid, int dimId) {
        PocketHomeDimensionType existing = BY_UUID.get(ownerUuid);
        if (existing != null) return existing;
        int id = dimId;
        while (BY_ID.containsKey(id) && !BY_ID.get(id).ownerUuid.equals(ownerUuid)) id++;
        PocketHomeDimensionType dt = new PocketHomeDimensionType(id, ownerUuid);
        BY_ID.put(id, dt);
        BY_UUID.put(ownerUuid, dt);
        Identifier rl = new Identifier(PocketHomeConstants.MOD_ID, PocketHomeConstants.dimensionPathFor(ownerUuid.toString()));
        try {
            Registry.DIMENSION_TYPE.set(id + 1, rl, dt);
        } catch (Throwable ignored) {}
        return dt;
    }

    @Override
    public File method_17197(File root) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null) return new File(mgr.getPocketHomeRoot().toFile(), this.ownerUuid.toString());
        return new File(new File(root.getParentFile(), "PocketHome"), this.ownerUuid.toString());
    }
}
