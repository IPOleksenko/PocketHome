package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Explosion mixin for Minecraft 1.21.2+ (ServerExplosion):
 * Keeps explosion sound, particles, and knockback while preventing all block destruction and fire creation.
 */
@Mixin(ServerExplosion.class)
public abstract class ExplosionMixin {
    @Shadow @Final private ServerLevel level;

    @Inject(method = "interactWithBlocks", at = @At("HEAD"), cancellable = true)
    private void pockethome$blockExplosionBlocks(List<BlockPos> positions, CallbackInfo ci) {
        if (PocketHomeProtectionPolicy.shouldBlockExplosionBlockDamage(PocketHomeHooks.isPocketHomeWorld(this.level))) {
            if (positions != null && !positions.isEmpty()) {
                PocketHomeGenerationGuard.recordBlockedExplosionBlocks(positions.size());
            }
            ci.cancel();
        }
    }

    @Inject(method = "createFire", at = @At("HEAD"), cancellable = true)
    private void pockethome$blockExplosionFire(List<BlockPos> positions, CallbackInfo ci) {
        if (PocketHomeProtectionPolicy.shouldBlockExplosionBlockDamage(PocketHomeHooks.isPocketHomeWorld(this.level))) {
            ci.cancel();
        }
    }
}
