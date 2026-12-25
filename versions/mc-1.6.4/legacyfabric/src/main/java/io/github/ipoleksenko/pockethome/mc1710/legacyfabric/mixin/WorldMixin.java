package io.github.ipoleksenko.pockethome.mc1710.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1710.legacyfabric.PocketHomeServerManager1710LF;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class WorldMixin {
    @Inject(method = "method_4721", at = @At("HEAD"), cancellable = true)
    private void pockethome$guardSetBlock(int x, int y, int z, int blockId, int meta, int flags, CallbackInfoReturnable<Boolean> cir) {
        PocketHomeServerManager1710LF mgr = PocketHomeServerManager1710LF.get();
        World self = (World) (Object) this;
        if (mgr != null && (mgr.shouldProtectBlockWrite(self, x, y, z)
            || (blockId != 0 && mgr.isAboveMaxBuild(self, y)))) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "method_4718", at = @At("HEAD"), cancellable = true)
    private void pockethome$guardSetData(int x, int y, int z, int data, int flags, CallbackInfoReturnable<Boolean> cir) {
        PocketHomeServerManager1710LF mgr = PocketHomeServerManager1710LF.get();
        if (mgr != null && mgr.shouldProtectBlockWrite((World) (Object) this, x, y, z)) cir.setReturnValue(false);
    }

    @Inject(method = "tickWeather", at = @At("HEAD"), cancellable = true)
    private void pockethome$noWeather(CallbackInfo ci) {
        if (PocketHomeServerManager1710LF.isPocketHomeWorld((World) (Object) this)) ci.cancel();
    }
}