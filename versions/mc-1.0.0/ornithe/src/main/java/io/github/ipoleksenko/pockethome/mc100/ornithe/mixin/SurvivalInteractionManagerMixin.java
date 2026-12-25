package io.github.ipoleksenko.pockethome.mc100.ornithe.mixin;

import io.github.ipoleksenko.pockethome.core.teleport.CancelReason;
import io.github.ipoleksenko.pockethome.mc100.ornithe.PocketHomeWorldManager100;
import net.minecraft.client.SurvivalInteractionManager;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SurvivalInteractionManager.class)
public abstract class SurvivalInteractionManagerMixin {
    @Inject(method = "startMiningBlock", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelWarmupBreak(int x, int y, int z, int face, CallbackInfo ci) {
        PocketHomeWorldManager100 mgr = PocketHomeWorldManager100.get();
        if (mgr != null && mgr.cancelPending(CancelReason.ATTACKED)) {
            ci.cancel();
        }
    }

    @Inject(method = "useBlock", at = @At("HEAD"), cancellable = true)
    private void pockethome$cancelWarmupUseBlock(PlayerEntity player, World world, ItemStack stack, int x, int y, int z, int face, CallbackInfoReturnable<Boolean> cir) {
        PocketHomeWorldManager100 mgr = PocketHomeWorldManager100.get();
        if (mgr != null && mgr.cancelPending(CancelReason.BLOCK_INTERACTION)) {
            cir.setReturnValue(false);
        }
    }
}
