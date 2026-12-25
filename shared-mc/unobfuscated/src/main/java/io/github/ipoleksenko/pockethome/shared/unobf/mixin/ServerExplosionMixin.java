package io.github.ipoleksenko.pockethome.shared.unobf.mixin;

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
 * Shared across all unobfuscated 26.x releases and loaders (Fabric, Quilt, Forge, NeoForge).
 * Keeps explosions visual/audible inside PocketHome worlds while preventing block destruction and fire.
 */
@Mixin(ServerExplosion.class)
public abstract class ServerExplosionMixin {
    @Shadow @Final private ServerLevel level;

    @Inject(method = "interactWithBlocks", at = @At("HEAD"), cancellable = true)
    private void pockethome$noBlockDestruction(List<BlockPos> positions, CallbackInfo ci) {
        if (PocketHomeProtectionPolicy.shouldBlockExplosionBlockDamage(PocketHomeHooks.isPocketHomeWorld(this.level))) {
            ci.cancel();
        }
    }

    @Inject(method = "createFire", at = @At("HEAD"), cancellable = true)
    private void pockethome$noExplosionFire(List<BlockPos> positions, CallbackInfo ci) {
        if (PocketHomeProtectionPolicy.shouldBlockExplosionBlockDamage(PocketHomeHooks.isPocketHomeWorld(this.level))) {
            ci.cancel();
        }
    }
}
