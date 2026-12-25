package io.github.ipoleksenko.pockethome.shared.modern;

import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.progress.ChunkProgressListener;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Tiny 4-method compatibility seam between 1.20.1 and 1.21.1 (Fabric, Quilt, Forge, NeoForge).
 */
public interface ModernMojangCompat {
    ResourceLocation id(String namespace, String path);

    ChunkGenerator createVoidGenerator(Holder<Biome> biomeHolder);

    ChunkProgressListener createNoopProgressListener();

    CompoundTag readCompressedNbt(Path levelDat) throws IOException;

    void sendRegisterDimension(ServerPlayer player, ResourceLocation dimensionId);
}
