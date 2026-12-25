package io.github.ipoleksenko.pockethome.mc1144.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc1144.ornithe.PocketHomeClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Shadow public LocalClientPlayerEntity player;

    @Inject(method = "tick", at = @At("TAIL"))
    private void pockethome$pollKey(CallbackInfo ci) {
        if (this.player != null && PocketHomeClient.TOGGLE_KEY != null) {
            while (PocketHomeClient.TOGGLE_KEY.consumeClick()) {
                this.player.sendChat("/pockethome");
            }
        }
    }
}
