package io.github.ipoleksenko.pockethome.mc1152.forge.mixin;

import io.github.ipoleksenko.pockethome.mc1152.forge.PocketHomeLevelManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(Explosion.class)
public abstract class ExplosionMixin {
    @Shadow @Final private World world;
    @Shadow @Final private List<BlockPos> affectedBlockPositions;

    @Inject(method = "doExplosionB", at = @At("HEAD"))
    private void pockethome$clearAffectedBlocks(boolean spawnParticles, CallbackInfo ci) {
        if (PocketHomeLevelManager.isPocketHomeLevel(this.world)) {
            this.affectedBlockPositions.clear();
        }
    }
}
