package io.github.ipoleksenko.pockethome.mc100.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc100.ornithe.PocketHomeWorldManager100;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class WorldMixin {
    @Inject(method = "setBlockWithMetadataQuietly", at = @At("HEAD"), cancellable = true)
    private void pockethome$guardSetBlockMetaQuiet(int x, int y, int z, int id, int meta, CallbackInfoReturnable<Boolean> cir) {
        PocketHomeWorldManager100 mgr = PocketHomeWorldManager100.get();
        if (mgr != null && (mgr.shouldProtectBlockWrite((World) (Object) this, x, y, z)
            || (id != 0 && mgr.isAboveMaxBuild((World) (Object) this, y)))) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "setBlockQuietly", at = @At("HEAD"), cancellable = true)
    private void pockethome$guardSetBlockQuiet(int x, int y, int z, int id, CallbackInfoReturnable<Boolean> cir) {
        PocketHomeWorldManager100 mgr = PocketHomeWorldManager100.get();
        if (mgr != null && (mgr.shouldProtectBlockWrite((World) (Object) this, x, y, z)
            || (id != 0 && mgr.isAboveMaxBuild((World) (Object) this, y)))) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "setBlockMetadataQuietly", at = @At("HEAD"), cancellable = true)
    private void pockethome$guardSetMetaQuiet(int x, int y, int z, int meta, CallbackInfoReturnable<Boolean> cir) {
        PocketHomeWorldManager100 mgr = PocketHomeWorldManager100.get();
        if (mgr != null && mgr.shouldProtectBlockWrite((World) (Object) this, x, y, z)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "tickWeather", at = @At("HEAD"), cancellable = true)
    private void pockethome$noWeather(CallbackInfo ci) {
        if (PocketHomeWorldManager100.isPocketHomeWorld((World) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "addParticle", at = @At("HEAD"), cancellable = true)
    private void pockethome$noVoidParticles(String name, double x, double y, double z, double vx, double vy, double vz, CallbackInfo ci) {
        if ("depthsuspend".equals(name) && PocketHomeWorldManager100.isPocketHomeWorld((World) (Object) this)) {
            ci.cancel();
        }
    }
}
