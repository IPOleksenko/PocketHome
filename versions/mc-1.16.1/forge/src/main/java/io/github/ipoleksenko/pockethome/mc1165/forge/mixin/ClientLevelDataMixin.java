package io.github.ipoleksenko.pockethome.mc1165.forge.mixin;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientWorld.ClientWorldInfo.class)
public abstract class ClientLevelDataMixin {
    @Inject(method = "getVoidFogHeight", at = @At("HEAD"), cancellable = true)
    private void pockethome$lowerHorizon(CallbackInfoReturnable<Double> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.world != null && PocketHomeConstants.isPocketHomeDimensionId(mc.world.getDimensionKey().func_240901_a_().toString())) {
            cir.setReturnValue(-64.0D);
        }
    }

    @Inject(method = "getFogDistance", at = @At("HEAD"), cancellable = true)
    private void pockethome$noVoidDarkness(CallbackInfoReturnable<Double> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.world != null && PocketHomeConstants.isPocketHomeDimensionId(mc.world.getDimensionKey().func_240901_a_().toString())) {
            cir.setReturnValue(1.0D);
        }
    }
}
