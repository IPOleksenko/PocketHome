package io.github.ipoleksenko.pockethome.shared.unobf.mixin;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "getLevel", at = @At("RETURN"), cancellable = true)
    private void pockethome$resolveDynamicLevel(ResourceKey<Level> key, CallbackInfoReturnable<ServerLevel> cir) {
        if (cir.getReturnValue() != null || key == null) return;
        String id = key.identifier().toString();
        if (!PocketHomeConstants.isPocketHomeDimensionId(id)) return;
        Object resolved = PocketHomeHooks.resolveDynamicWorld(id);
        if (resolved instanceof ServerLevel sl) {
            cir.setReturnValue(sl);
        }
    }

    @Inject(method = "saveAllChunks", at = @At("TAIL"))
    private void pockethome$savePocketHomes(boolean suppressLogs, boolean flush, boolean forced,
                                            CallbackInfoReturnable<Boolean> cir) {
        PocketHomeHooks.saveAll();
    }
}
