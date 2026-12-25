package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Disables natural mob spawning entirely inside PocketHome.
 */
@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnerMixin {
    @Inject(method = "spawnForChunk", at = @At("HEAD"), cancellable = true)
    private static void pockethome$disableChunkSpawning(ServerLevel level, LevelChunk chunk,
                                                        NaturalSpawner.SpawnState spawnState,
                                                        boolean spawnFriendlies, boolean spawnMonsters,
                                                        boolean forceSpawn, CallbackInfo ci) {
        if (PocketHomeHooks.isPocketHomeWorld(level)) {
            PocketHomeGenerationGuard.recordBlockedMobSpawn();
            ci.cancel();
        }
    }
}
