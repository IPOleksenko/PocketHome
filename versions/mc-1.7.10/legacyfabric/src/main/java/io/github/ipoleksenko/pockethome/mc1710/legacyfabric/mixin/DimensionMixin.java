package io.github.ipoleksenko.pockethome.mc1710.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1710.legacyfabric.PocketHomeDimension1710LF;
import io.github.ipoleksenko.pockethome.mc1710.legacyfabric.PocketHomeServerManager1710LF;
import net.minecraft.world.dimension.Dimension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Dimension.class)
public abstract class DimensionMixin {
    @Inject(method = "getById", at = @At("HEAD"), cancellable = true)
    private static void pockethome$createPocketDim(int id, CallbackInfoReturnable<Dimension> cir) {
        if (PocketHomeServerManager1710LF.isPocketHomeDimId(id) || id >= PocketHomeServerManager1710LF.DIM_ID_BASE) {
            cir.setReturnValue(new PocketHomeDimension1710LF(id));
        }
    }
}
