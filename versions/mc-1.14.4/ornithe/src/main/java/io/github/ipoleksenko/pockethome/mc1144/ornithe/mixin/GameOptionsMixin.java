package io.github.ipoleksenko.pockethome.mc1144.ornithe.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.ipoleksenko.pockethome.mc1144.ornithe.PocketHomeClient;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Arrays;

@Mixin(GameOptions.class)
public abstract class GameOptionsMixin {
    @Mutable @Shadow @Final public KeyBinding[] keyBindings;

    @Inject(method = "load", at = @At("HEAD"))
    private void pockethome$addKey(CallbackInfo ci) {
        if (PocketHomeClient.TOGGLE_KEY == null) {
            PocketHomeClient.TOGGLE_KEY = new KeyBinding("key.pockethome.toggle", InputConstants.Type.KEYSYM, InputConstants.getKey("key.keyboard.h").getValue(), "key.categories.pockethome");
            KeyBinding[] expanded = Arrays.copyOf(this.keyBindings, this.keyBindings.length + 1);
            expanded[expanded.length - 1] = PocketHomeClient.TOGGLE_KEY;
            this.keyBindings = expanded;
        }
    }
}
