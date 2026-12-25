package io.github.ipoleksenko.pockethome.mc1710.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc1710.ornithe.PocketHomeServerManager1710;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(Explosion.class)
public abstract class ExplosionMixin {
    @Shadow private World world;
    @Shadow public List damagedBlocks;
    @Shadow public boolean createFire;

    @Inject(method = "damageBlocks", at = @At("HEAD"))
    private void pockethome$preserveBlocks(boolean particles, CallbackInfo ci) {
        if (PocketHomeServerManager1710.isPocketHomeWorld(this.world)) {
            this.damagedBlocks.clear();
            this.createFire = false;
        }
    }
}
