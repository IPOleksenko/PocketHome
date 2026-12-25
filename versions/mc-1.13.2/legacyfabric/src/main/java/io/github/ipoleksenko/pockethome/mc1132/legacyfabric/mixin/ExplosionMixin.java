package io.github.ipoleksenko.pockethome.mc1132.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1132.legacyfabric.PocketHomeLevelManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;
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
    @Shadow @Final private List<BlockPos> affectedBlocks;

    @Inject(method = "affectWorld", at = @At("HEAD"))
    private void pockethome$clear(boolean particles, CallbackInfo ci) {
        if (PocketHomeLevelManager.isPocketHomeLevel(this.world)) this.affectedBlocks.clear();
    }
}
