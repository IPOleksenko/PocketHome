package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Defense-in-depth against third-party mods that invoke ConfiguredFeature.place() directly
 * inside a PocketHome world (bypassing ChunkGenerator.applyBiomeDecoration).
 */
@Mixin(ConfiguredFeature.class)
public abstract class WorldGenFeatureMixin {
    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void pockethome$blockConfiguredFeature(WorldGenLevel level, ChunkGenerator generator,
                                                   RandomSource random, BlockPos pos,
                                                   CallbackInfoReturnable<Boolean> cir) {
        if (level == null) {
            return;
        }
        ServerLevel serverLevel = level.getLevel();
        if (serverLevel != null
            && PocketHomeConstants.isPocketHomeDimensionId(serverLevel.dimension().location().toString())
            && !PocketHomeGenerationGuard.isAuthorizedWrite()) {
            PocketHomeGenerationGuard.recordBlockedFeature();
            cir.setReturnValue(false);
        }
    }
}
