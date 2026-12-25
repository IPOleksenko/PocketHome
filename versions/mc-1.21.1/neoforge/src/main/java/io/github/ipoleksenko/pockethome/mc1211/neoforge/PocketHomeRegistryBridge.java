package io.github.ipoleksenko.pockethome.mc1211.neoforge;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;

public final class PocketHomeRegistryBridge {
    private PocketHomeRegistryBridge() {}

    public static <T> Holder<T> getHolder(RegistryAccess access, ResourceKey<? extends Registry<T>> regKey, ResourceKey<T> key) {
        return access.registryOrThrow(regKey).getHolderOrThrow(key);
    }
}
