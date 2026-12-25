package io.github.ipoleksenko.pockethome.mc1122.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc1122.ornithe.PocketHomeDimension1122;
import io.github.ipoleksenko.pockethome.mc1122.ornithe.PocketHomeServerManager1122;
import net.minecraft.world.dimension.Dimension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Dimension.class)
public abstract class DimensionMixin {
    @Inject(method = "fromId", at = @At("HEAD"), cancellable = true)
    private static void pockethome$createPocketDim(int id, CallbackInfoReturnable<Dimension> cir) {
        if (PocketHomeServerManager1122.isPocketHomeDimId(id)) {
            cir.setReturnValue(new PocketHomeDimension1122(id));
        }
    }
}