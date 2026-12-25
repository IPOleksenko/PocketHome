package io.github.ipoleksenko.pockethome.mc1165.forge.mixin;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.mc1165.forge.PocketHomeLevelManager;
import io.github.ipoleksenko.pockethome.mc1165.forge.PocketHomeMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RegistryKey;
import net.minecraft.world.World;
import net.minecraft.world.server.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "getLevel", at = @At("RETURN"), cancellable = true)
    private void pockethome$resolveDynamicLevel(RegistryKey<World> key, CallbackInfoReturnable<ServerWorld> cir) {
        if (cir.getReturnValue() != null || key == null) return;
        String id = key.location().toString();
        if (!PocketHomeConstants.isPocketHomeDimensionId(id)) return;
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr == null) return;
        String compact = PocketHomeConstants.extractCompactUuidFromDimensionId(id);
        if (compact == null) return;
        try {
            UUID ownerUuid = PocketHomeLevelManager.parseCompactUuid(compact);
            PocketHomeLevelManager.LoadedPocketWorld world = mgr.getOrCreateWorld(ownerUuid);
            cir.setReturnValue(world == null ? null : world.serverLevel);
        } catch (Exception e) {
            PocketHomeMod.LOGGER.error("[PocketHome] Failed lazy-resolving dynamic level {}", id, e);
        }
    }

    @Inject(method = "saveAllChunks", at = @At("TAIL"))
    private void pockethome$savePocketHomes(boolean suppressLogs, boolean flush, boolean forced,
                                            CallbackInfoReturnable<Boolean> cir) {
        PocketHomeLevelManager mgr = PocketHomeMod.getActiveLevelManager();
        if (mgr != null) mgr.saveAll();
    }
}
