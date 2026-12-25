package io.github.ipoleksenko.pockethome.shared.modern;

import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Compatibility seam for MC 1.21.9+ where ChunkProgressListener was removed.
 */
public interface ModernMojangCompat {
    ResourceLocation id(String namespace, String path);

    ChunkGenerator createVoidGenerator(Holder<Biome> biomeHolder);

    CompoundTag readCompressedNbt(Path levelDat) throws IOException;

    void sendRegisterDimension(ServerPlayer player, ResourceLocation dimensionId);
}
