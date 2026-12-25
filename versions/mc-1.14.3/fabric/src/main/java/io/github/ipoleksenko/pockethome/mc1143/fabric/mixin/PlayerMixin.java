package io.github.ipoleksenko.pockethome.mc1143.fabric.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.mc1143.fabric.PocketHomeLevelManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntity.class)
public abstract class PlayerMixin {
    @Inject(method = "setPlayerSpawn", at = @At("HEAD"), cancellable = true)
    private void pockethome$blockRespawnChange(BlockPos pos, boolean forced, CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (PocketHomeProtectionPolicy.shouldBlockRespawnPointUpdate(PocketHomeLevelManager.isPocketHomeLevel(self.world))) {
            ci.cancel();
        }
    }
}
