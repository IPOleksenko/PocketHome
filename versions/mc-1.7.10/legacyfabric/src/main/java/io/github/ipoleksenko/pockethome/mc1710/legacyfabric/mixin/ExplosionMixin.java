package io.github.ipoleksenko.pockethome.mc1710.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1710.legacyfabric.PocketHomeServerManager1710LF;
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
    @Shadow public List affectedBlocks;
    @Shadow public boolean createFire;

    @Inject(method = "affectWorld", at = @At("HEAD"))
    private void pockethome$preserveBlocks(boolean particles, CallbackInfo ci) {
        if (PocketHomeServerManager1710LF.isPocketHomeWorld(this.world)) {
            this.affectedBlocks.clear();
            this.createFire = false;
        }
    }
}
