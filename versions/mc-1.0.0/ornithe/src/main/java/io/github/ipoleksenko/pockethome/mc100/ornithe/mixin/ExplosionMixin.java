package io.github.ipoleksenko.pockethome.mc100.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc100.ornithe.PocketHomeWorldManager100;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

@Mixin(Explosion.class)
public abstract class ExplosionMixin {
    @Shadow private World world;
    @Shadow public Set damagedBlocks;
    @Shadow public boolean createFire;

    @Inject(method = "damageBlocks", at = @At("HEAD"))
    private void pockethome$preserveBlocks(boolean particles, CallbackInfo ci) {
        if (PocketHomeWorldManager100.isPocketHomeWorld(this.world)) {
            this.damagedBlocks.clear();
            this.createFire = false;
        }
    }
}
