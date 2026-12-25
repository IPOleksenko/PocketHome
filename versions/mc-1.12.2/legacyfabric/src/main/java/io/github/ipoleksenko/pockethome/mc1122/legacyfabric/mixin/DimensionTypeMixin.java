package io.github.ipoleksenko.pockethome.mc1122.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1122.legacyfabric.PocketHomeDimension1122LF;
import io.github.ipoleksenko.pockethome.mc1122.legacyfabric.PocketHomeServerManager1122LF;
import net.minecraft.world.dimension.Dimension;
import net.minecraft.world.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DimensionType.class)
public abstract class DimensionTypeMixin {
    @Inject(method = "fromId", at = @At("HEAD"), cancellable = true)
    private static void pockethome$interceptFromId(int id, CallbackInfoReturnable<DimensionType> cir) {
        if (PocketHomeServerManager1122LF.isPocketHomeDimId(id)) {
            PocketHomeServerManager1122LF.markPendingDimCreate(id);
            cir.setReturnValue(DimensionType.OVERWORLD);
        }
    }

    @Inject(method = "create", at = @At("HEAD"), cancellable = true)
    private void pockethome$createPocketDim(CallbackInfoReturnable<Dimension> cir) {
        Integer pending = PocketHomeServerManager1122LF.consumePendingDimCreate();
        if (pending != null) cir.setReturnValue(new PocketHomeDimension1122LF(pending));
    }
}
