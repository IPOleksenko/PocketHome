package io.github.ipoleksenko.pockethome.mc1710.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc1710.ornithe.PocketHomeDimension1710;
import io.github.ipoleksenko.pockethome.mc1710.ornithe.PocketHomeServerManager1710;
import net.minecraft.world.dimension.Dimension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Dimension.class)
public abstract class DimensionMixin {
    @Inject(method = "fromId", at = @At("HEAD"), cancellable = true)
    private static void pockethome$createPocketDim(int id, CallbackInfoReturnable<Dimension> cir) {
        if (PocketHomeServerManager1710.isPocketHomeDimId(id) || id >= PocketHomeServerManager1710.DIM_ID_BASE) {
            cir.setReturnValue(new PocketHomeDimension1710(id));
        }
    }
}
