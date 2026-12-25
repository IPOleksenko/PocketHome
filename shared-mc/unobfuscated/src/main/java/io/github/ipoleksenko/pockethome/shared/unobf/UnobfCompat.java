package io.github.ipoleksenko.pockethome.shared.unobf;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PrimaryLevelData;

import java.util.concurrent.Executor;

/**
 * Tiny 2-method compatibility seam for unobfuscated 26.x releases (e.g., 26.2 vs 26.4.1).
 * Everything else — world management, guards, commands, mixins, teleportation, border,
 * time sync, platform restore — is 100% shared in PocketHomeRuntime + shared-mc/unobfuscated.
 */
public interface UnobfCompat {
    ServerLevel createServerLevel(
        MinecraftServer server,
        Executor executor,
        LevelStorageSource.LevelStorageAccess access,
        PrimaryLevelData levelData,
        ResourceKey<Level> levelKey,
        LevelStem stem
    );

    LevelStem createPocketStem(Holder<net.minecraft.world.level.dimension.DimensionType> dimType, Holder<Biome> biome);

    void clearInvulnerableTime(ServerPlayer player);

    void sendRegisterDimension(ServerPlayer player, net.minecraft.resources.Identifier dimensionId);
}
