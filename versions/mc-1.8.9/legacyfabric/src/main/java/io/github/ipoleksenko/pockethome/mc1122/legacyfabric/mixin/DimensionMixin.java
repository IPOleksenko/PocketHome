package io.github.ipoleksenko.pockethome.mc1122.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1122.legacyfabric.PocketHomeDimension1122LF;
import io.github.ipoleksenko.pockethome.mc1122.legacyfabric.PocketHomeServerManager1122LF;
import net.minecraft.world.dimension.Dimension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Dimension.class)
public abstract class DimensionMixin {
    @Inject(method = "getById", at = @At("HEAD"), cancellable = true)
    private static void pockethome$createPocketDim(int id, CallbackInfoReturnable<Dimension> cir) {
        if (PocketHomeServerManager1122LF.isPocketHomeDimId(id)) {
            cir.setReturnValue(new PocketHomeDimension1122LF(id));
        }
    }
}