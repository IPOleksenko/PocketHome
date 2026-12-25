package io.github.ipoleksenko.pockethome.mc1165.fabric.mixin;

import io.github.ipoleksenko.pockethome.mc1165.fabric.PocketHomeLevelManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(Explosion.class)
public abstract class ExplosionMixin {
    @Shadow @Final private Level level;
    @Shadow @Final private List<BlockPos> toBlow;

    @Inject(method = "finalizeExplosion", at = @At("HEAD"))
    private void pockethome$clearAffectedBlocks(boolean spawnParticles, CallbackInfo ci) {
        if (PocketHomeLevelManager.isPocketHomeLevel(this.level)) {
            this.toBlow.clear();
        }
    }
}
