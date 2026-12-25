package io.github.ipoleksenko.pockethome.mc100.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc100.ornithe.PocketHomeClient100;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;
import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;
import java.util.Arrays;

@Mixin(GameOptions.class)
public abstract class GameOptionsMixin {
    @Shadow public KeyBinding[] keyBindings;

    @Inject(method = "<init>(Lnet/minecraft/client/Minecraft;Ljava/io/File;)V", at = @At("RETURN"))
    private void pockethome$registerToggleKey(Minecraft mc, File dir, CallbackInfo ci) {
        KeyBinding toggle = new KeyBinding("Enter / Return PocketHome", Keyboard.KEY_H);
        PocketHomeClient100.TOGGLE_KEY = toggle;
        KeyBinding[] expanded = Arrays.copyOf(this.keyBindings, this.keyBindings.length + 1);
        expanded[expanded.length - 1] = toggle;
        this.keyBindings = expanded;
        KeyBinding.resetMapping();
    }
}
