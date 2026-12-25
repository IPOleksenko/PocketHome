package io.github.ipoleksenko.pockethome.mc1122.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc1122.ornithe.PocketHomeClient1122;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;
import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Arrays;

@Mixin(GameOptions.class)
public abstract class GameOptionsMixin {
    @Shadow public KeyBinding[] keyBindings;

    @Inject(method = "load", at = @At("HEAD"))
    private void pockethome$addKeybind(CallbackInfo ci) {
        if (PocketHomeClient1122.TOGGLE_KEY == null) {
            PocketHomeClient1122.TOGGLE_KEY = new KeyBinding("key.pockethome.toggle", Keyboard.KEY_H, "key.categories.pockethome");
            KeyBinding[] expanded = Arrays.copyOf(this.keyBindings, this.keyBindings.length + 1);
            expanded[expanded.length - 1] = PocketHomeClient1122.TOGGLE_KEY;
            this.keyBindings = expanded;
        }
    }
}
