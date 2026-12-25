package io.github.ipoleksenko.pockethome.mc1144.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc1144.ornithe.PocketHomeLevelManager;
import io.github.ipoleksenko.pockethome.mc1144.ornithe.PocketHomeMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.dimension.DimensionType;
import net.minecraft.world.gen.WorldGeneratorType;
import com.google.gson.JsonElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.BooleanSupplier;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "loadWorld", at = @At("TAIL"))
    private void pockethome$init(String saveName, String worldName, long seed, WorldGeneratorType type, JsonElement options, CallbackInfo ci) {
        try { PocketHomeMod.CONFIG_STORE.loadFromDisk(); } catch (Exception ignored) {}
        PocketHomeMod.CONFIG_STORE.lockForActiveWorld();
        PocketHomeMod.setActiveLevelManager(new PocketHomeLevelManager((MinecraftServer) (Object) this));
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void pockethome$tick(BooleanSupplier shouldKeepTicking, CallbackInfo ci) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null) mgr.onServerTick();
    }

    @Inject(method = "getWorld", at = @At("RETURN"), cancellable = true)
    private void pockethome$resolve(DimensionType dimType, CallbackInfoReturnable<ServerWorld> cir) {
        if (cir.getReturnValue() != null || dimType == null) return;
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr == null) return;
        ServerWorld resolved = mgr.resolveByDimensionType(dimType);
        if (resolved != null) cir.setReturnValue(resolved);
    }

    @Inject(method = "saveWorlds", at = @At("TAIL"))
    private void pockethome$save(boolean suppressLogs, boolean flush, boolean forced, CallbackInfoReturnable<Boolean> cir) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null) mgr.saveAll();
    }

    @Inject(method = "stop", at = @At("HEAD"))
    private void pockethome$stop(boolean waitForStop, CallbackInfo ci) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null) { mgr.shutdown(); PocketHomeMod.setActiveLevelManager(null); }
        PocketHomeMod.CONFIG_STORE.unlockAfterWorldStopped();
    }
}
