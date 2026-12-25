package io.github.ipoleksenko.pockethome.mc1144.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc1144.ornithe.PocketHomeDimension;
import io.github.ipoleksenko.pockethome.mc1144.ornithe.PocketHomeLevelManager;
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
        if (PocketHomeLevelManager.isPocketHomeDimId(id)) {
            PocketHomeLevelManager.markPendingDimCreate(id);
            cir.setReturnValue(DimensionType.OVERWORLD);
        }
    }

    @Inject(method = "create", at = @At("HEAD"), cancellable = true)
    private void pockethome$createPocketDimension(CallbackInfoReturnable<Dimension> cir) {
        Integer pending = PocketHomeLevelManager.consumePendingDimCreate();
        if (pending != null) {
            cir.setReturnValue(new PocketHomeDimension(pending));
        }
    }
}
