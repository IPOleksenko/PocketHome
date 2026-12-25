package io.github.ipoleksenko.pockethome.mc1152.forge.mixin;

import io.github.ipoleksenko.pockethome.mc1152.forge.PocketHomeLevelManager;
import io.github.ipoleksenko.pockethome.mc1152.forge.PocketHomeMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.dimension.DimensionType;
import net.minecraft.world.server.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "getWorld", at = @At("RETURN"), cancellable = true)
    private void pockethome$resolveDynamicLevel(DimensionType dimType, CallbackInfoReturnable<ServerWorld> cir) {
        if (cir.getReturnValue() != null || dimType == null) return;
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr == null) return;
        ServerWorld resolved = mgr.resolveByDimensionType(dimType);
        if (resolved != null) cir.setReturnValue(resolved);
    }

    @Inject(method = "save", at = @At("TAIL"))
    private void pockethome$savePocketHomes(boolean suppressLogs, boolean flush, boolean forced,
                                            CallbackInfoReturnable<Boolean> cir) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null) mgr.saveAll();
    }
}
