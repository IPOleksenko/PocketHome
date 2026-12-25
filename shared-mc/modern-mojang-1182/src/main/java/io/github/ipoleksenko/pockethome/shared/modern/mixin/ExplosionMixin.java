package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * 1.18.2 Explosion.toBlow has field type List<BlockPos> (changed to ObjectArrayList in 1.19+).
 */
@Mixin(Explosion.class)
public abstract class ExplosionMixin {
    @Shadow @Final private Level level;
    @Shadow @Final private List<BlockPos> toBlow;
    @Shadow @Final @Mutable private boolean fire;

    @Inject(method = "explode", at = @At("RETURN"))
    private void pockethome$clearExplosionBlocks(CallbackInfo ci) {
        if (PocketHomeProtectionPolicy.shouldBlockExplosionBlockDamage(PocketHomeHooks.isPocketHomeWorld(this.level))) {
            int count = this.toBlow.size();
            if (count > 0) {
                PocketHomeGenerationGuard.recordBlockedExplosionBlocks(count);
                this.toBlow.clear();
            }
            this.fire = false;
        }
    }

    @Inject(method = "finalizeExplosion", at = @At("HEAD"))
    private void pockethome$guardFinalizeExplosion(boolean spawnParticles, CallbackInfo ci) {
        if (PocketHomeProtectionPolicy.shouldBlockExplosionBlockDamage(PocketHomeHooks.isPocketHomeWorld(this.level))) {
            int count = this.toBlow.size();
            if (count > 0) {
                PocketHomeGenerationGuard.recordBlockedExplosionBlocks(count);
                this.toBlow.clear();
            }
            this.fire = false;
        }
    }
}
