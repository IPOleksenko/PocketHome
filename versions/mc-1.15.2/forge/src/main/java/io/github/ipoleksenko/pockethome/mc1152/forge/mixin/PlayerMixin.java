package io.github.ipoleksenko.pockethome.mc1152.forge.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.mc1152.forge.PocketHomeLevelManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntity.class)
public abstract class PlayerMixin {
    @Inject(method = "setSpawnPoint", at = @At("HEAD"), cancellable = true, remap = false)
    private void pockethome$blockForgeSpawnChange(BlockPos pos, boolean forced, boolean sendMessage, DimensionType dim, CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (PocketHomeProtectionPolicy.shouldBlockRespawnPointUpdate(PocketHomeLevelManager.isPocketHomeLevel(self.world))) {
            ci.cancel();
        }
    }

    @Inject(method = "setRespawnPosition", at = @At("HEAD"), cancellable = true)
    private void pockethome$blockVanillaRespawnChange(BlockPos pos, boolean forced, boolean sendMessage, CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (PocketHomeProtectionPolicy.shouldBlockRespawnPointUpdate(PocketHomeLevelManager.isPocketHomeLevel(self.world))) {
            ci.cancel();
        }
    }
}
