package io.github.ipoleksenko.pockethome.mc1152.fabric.mixin;

import io.github.ipoleksenko.pockethome.mc1152.fabric.PocketHomeLevelManager;
import io.github.ipoleksenko.pockethome.mc1152.fabric.PocketHomeMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "getLevel", at = @At("RETURN"), cancellable = true)
    private void pockethome$resolveDynamicLevel(DimensionType dimType, CallbackInfoReturnable<ServerLevel> cir) {
        if (cir.getReturnValue() != null || dimType == null) return;
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr == null) return;
        ServerLevel resolved = mgr.resolveByDimensionType(dimType);
        if (resolved != null) cir.setReturnValue(resolved);
    }

    @Inject(method = "saveAllChunks", at = @At("TAIL"))
    private void pockethome$savePocketHomes(boolean suppressLogs, boolean flush, boolean forced,
                                            CallbackInfoReturnable<Boolean> cir) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null) mgr.saveAll();
    }
}
