package io.github.ipoleksenko.pockethome.mc1132.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1132.legacyfabric.PocketHomeClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Shadow public ClientPlayerEntity player;

    @Inject(method = "tick", at = @At("TAIL"))
    private void pockethome$pollKey(CallbackInfo ci) {
        if (this.player != null && PocketHomeClient.TOGGLE_KEY != null) {
            while (PocketHomeClient.TOGGLE_KEY.wasPressed()) {
                this.player.sendChatMessage("/pockethome");
            }
        }
    }
}
