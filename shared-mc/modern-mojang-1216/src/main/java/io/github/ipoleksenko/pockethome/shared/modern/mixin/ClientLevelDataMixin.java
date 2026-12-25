package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Eliminates void darkness and dark lower horizon band on MC 1.21.6+ where getClearColorScale
 * was replaced by voidDarknessOnsetRange.
 */
@Mixin(ClientLevel.ClientLevelData.class)
public abstract class ClientLevelDataMixin {

    @Inject(method = "getHorizonHeight", at = @At("HEAD"), cancellable = true)
    private void pockethome$lowerHorizon(LevelHeightAccessor level, CallbackInfoReturnable<Double> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && PocketHomeConstants.isPocketHomeDimensionId(mc.level.dimension().location().toString())) {
            cir.setReturnValue(-64.0);
        }
    }

    @Inject(method = "voidDarknessOnsetRange", at = @At("HEAD"), cancellable = true)
    private void pockethome$noVoidDarkness(CallbackInfoReturnable<Float> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && PocketHomeConstants.isPocketHomeDimensionId(mc.level.dimension().location().toString())) {
            cir.setReturnValue(0.0F);
        }
    }
}
