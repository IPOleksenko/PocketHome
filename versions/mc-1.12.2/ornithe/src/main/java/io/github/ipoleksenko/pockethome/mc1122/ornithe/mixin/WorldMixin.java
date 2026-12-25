package io.github.ipoleksenko.pockethome.mc1122.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc1122.ornithe.PocketHomeServerManager1122;
import net.minecraft.block.Blocks;
import net.minecraft.block.state.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class WorldMixin {
    @Inject(method = "setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/BlockState;I)Z", at = @At("HEAD"), cancellable = true)
    private void pockethome$guardSetBlock(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<Boolean> cir) {
        PocketHomeServerManager1122 mgr = PocketHomeServerManager1122.get();
        World self = (World) (Object) this;
        if (mgr != null && (mgr.shouldProtectBlockWrite(self, pos.getX(), pos.getY(), pos.getZ())
            || (state.getBlock() != Blocks.AIR && mgr.isAboveMaxBuild(self, pos.getY())))) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "tickWeather", at = @At("HEAD"), cancellable = true)
    private void pockethome$noWeather(CallbackInfo ci) {
        if (PocketHomeServerManager1122.isPocketHomeWorld((World) (Object) this)) ci.cancel();
    }
}
