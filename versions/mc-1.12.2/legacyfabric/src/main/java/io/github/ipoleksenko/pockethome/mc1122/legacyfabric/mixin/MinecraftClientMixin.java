package io.github.ipoleksenko.pockethome.mc1122.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1122.legacyfabric.PocketHomeClient1122LF;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Inject(method = "tick", at = @At("RETURN"))
    private void pockethome$clientTick(CallbackInfo ci) {
        PocketHomeClient1122LF.onClientTick((MinecraftClient) (Object) this);
    }
}
