package io.github.ipoleksenko.pockethome.mc1132.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1132.legacyfabric.PocketHomeClient;
import net.minecraft.class_4107;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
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
    @Mutable @Shadow @Final public KeyBinding[] allKeys;

    @Inject(method = "load", at = @At("HEAD"))
    private void pockethome$addKey(CallbackInfo ci) {
        if (PocketHomeClient.TOGGLE_KEY == null) {
            PocketHomeClient.TOGGLE_KEY = new KeyBinding("key.pockethome.toggle", class_4107.class_4109.KEYSYM, class_4107.method_18156("key.keyboard.h").method_18159(), "key.categories.pockethome");
            KeyBinding[] expanded = Arrays.copyOf(this.allKeys, this.allKeys.length + 1);
            expanded[expanded.length - 1] = PocketHomeClient.TOGGLE_KEY;
            this.allKeys = expanded;
        }
    }
}
