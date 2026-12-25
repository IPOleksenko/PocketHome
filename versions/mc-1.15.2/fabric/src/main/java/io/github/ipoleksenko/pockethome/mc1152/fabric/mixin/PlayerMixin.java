package io.github.ipoleksenko.pockethome.mc1152.fabric.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeProtectionPolicy;
import io.github.ipoleksenko.pockethome.mc1152.fabric.PocketHomeLevelManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class PlayerMixin {
    @Inject(method = "setRespawnPosition", at = @At("HEAD"), cancellable = true)
    private void pockethome$blockRespawnChange(BlockPos pos, boolean forced, boolean sendMessage, CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (PocketHomeProtectionPolicy.shouldBlockRespawnPointUpdate(PocketHomeLevelManager.isPocketHomeLevel(self.level))) {
            ci.cancel();
        }
    }
}
