package io.github.ipoleksenko.pockethome.mc100.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc100.ornithe.PocketHomeWorldManager100;
import net.minecraft.client.Minecraft;
import net.minecraft.world.WorldSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "startGame", at = @At("HEAD"))
    private void pockethome$onStartGame(String dirName, String name, WorldSettings settings, CallbackInfo ci) {
        PocketHomeWorldManager100.getOrCreate((Minecraft) (Object) this).onStartGame(dirName);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void pockethome$onClientTick(CallbackInfo ci) {
        PocketHomeWorldManager100.getOrCreate((Minecraft) (Object) this).onClientTick();
    }

    @Inject(method = "shutdown", at = @At("HEAD"))
    private void pockethome$onShutdown(CallbackInfo ci) {
        PocketHomeWorldManager100 mgr = PocketHomeWorldManager100.get();
        if (mgr != null) mgr.onShutdown();
    }
}
