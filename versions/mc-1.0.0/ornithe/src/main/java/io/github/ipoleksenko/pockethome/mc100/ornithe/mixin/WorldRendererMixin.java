package io.github.ipoleksenko.pockethome.mc100.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc100.ornithe.PocketHomeWorldManager100;
import net.minecraft.client.render.world.WorldRenderer;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {
    @Shadow private World world;

    @Inject(method = "hasThiccFog", at = @At("HEAD"), cancellable = true)
    private void pockethome$noVoidFog(double x, double y, double z, float tickDelta, CallbackInfoReturnable<Boolean> cir) {
        if (PocketHomeWorldManager100.isPocketHomeWorld(this.world)) {
            cir.setReturnValue(false);
        }
    }
}
