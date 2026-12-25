package io.github.ipoleksenko.pockethome.mc1122.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc1122.ornithe.PocketHomeDimension1122;
import io.github.ipoleksenko.pockethome.mc1122.ornithe.PocketHomeServerManager1122;
import net.minecraft.world.dimension.Dimension;
import net.minecraft.world.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DimensionType.class)
public abstract class DimensionTypeMixin {
    @Inject(method = "byId", at = @At("HEAD"), cancellable = true)
    private static void pockethome$interceptById(int id, CallbackInfoReturnable<DimensionType> cir) {
        if (PocketHomeServerManager1122.isPocketHomeDimId(id)) {
            PocketHomeServerManager1122.markPendingDimCreate(id);
            cir.setReturnValue(DimensionType.OVERWORLD);
        }
    }

    @Inject(method = "create", at = @At("HEAD"), cancellable = true)
    private void pockethome$createPocketDimension(CallbackInfoReturnable<Dimension> cir) {
        Integer pending = PocketHomeServerManager1122.consumePendingDimCreate();
        if (pending != null) {
            cir.setReturnValue(new PocketHomeDimension1122(pending));
        }
    }
}
