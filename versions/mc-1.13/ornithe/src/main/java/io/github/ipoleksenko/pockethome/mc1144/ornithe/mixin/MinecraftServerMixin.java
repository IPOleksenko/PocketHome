package io.github.ipoleksenko.pockethome.mc1144.ornithe.mixin;

import com.google.gson.JsonElement;
import io.github.ipoleksenko.pockethome.mc1144.ornithe.PocketHomeLevelManager;
import io.github.ipoleksenko.pockethome.mc1144.ornithe.PocketHomeMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.gen.WorldGeneratorType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "loadWorld", at = @At("TAIL"))
    private void pockethome$init(String saveName, String worldName, long seed, WorldGeneratorType type, JsonElement options, CallbackInfo ci) {
        try { PocketHomeMod.CONFIG_STORE.loadFromDisk(); } catch (Exception ignored) {}
        PocketHomeMod.CONFIG_STORE.lockForActiveWorld();
        PocketHomeMod.setActiveLevelManager(new PocketHomeLevelManager((MinecraftServer) (Object) this));
    }

    @Inject(method = "tickWorlds", at = @At("TAIL"))
    private void pockethome$tick(CallbackInfo ci) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null) mgr.onServerTick();
    }

    @Inject(method = "getWorld(I)Lnet/minecraft/server/world/ServerWorld;", at = @At("RETURN"), cancellable = true)
    private void pockethome$resolve(int dimId, CallbackInfoReturnable<ServerWorld> cir) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr == null) return;
        ServerWorld resolved = mgr.resolveByDimId(dimId);
        if (resolved != null) cir.setReturnValue(resolved);
    }

    @Inject(method = "saveWorlds", at = @At("TAIL"))
    private void pockethome$save(boolean suppressLogs, CallbackInfo ci) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null) mgr.saveAll();
    }

    @Inject(method = "stop", at = @At("HEAD"))
    private void pockethome$stop(CallbackInfo ci) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null) { mgr.shutdown(); PocketHomeMod.setActiveLevelManager(null); }
        PocketHomeMod.CONFIG_STORE.unlockAfterWorldStopped();
    }
}
