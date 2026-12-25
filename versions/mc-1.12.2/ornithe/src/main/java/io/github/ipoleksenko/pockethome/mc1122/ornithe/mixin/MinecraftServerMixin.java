package io.github.ipoleksenko.pockethome.mc1122.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc1122.ornithe.PocketHomeCommand1122;
import io.github.ipoleksenko.pockethome.mc1122.ornithe.PocketHomeServerManager1122;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.handler.CommandRegistry;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "prepareWorlds", at = @At("HEAD"))
    private void pockethome$onStart(CallbackInfo ci) {
        MinecraftServer self = (MinecraftServer) (Object) this;
        PocketHomeServerManager1122.start(self);
        if (self.getCommandHandler() instanceof CommandRegistry) {
            ((CommandRegistry) self.getCommandHandler()).register(new PocketHomeCommand1122());
        }
    }

    @Inject(method = "getWorld(I)Lnet/minecraft/server/world/ServerWorld;", at = @At("HEAD"), cancellable = true)
    private void pockethome$lookupPocketWorld(int id, CallbackInfoReturnable<ServerWorld> cir) {
        PocketHomeServerManager1122 mgr = PocketHomeServerManager1122.get();
        if (mgr != null) {
            ServerWorld w = mgr.getPocketWorld(id);
            if (w != null) cir.setReturnValue(w);
        }
    }

    @Inject(method = "tickWorlds", at = @At("RETURN"))
    private void pockethome$tickPocketWorlds(CallbackInfo ci) {
        if (PocketHomeServerManager1122.get() != null) PocketHomeServerManager1122.get().tickWorldsAndPlayers();
    }

    @Inject(method = "saveWorlds", at = @At("RETURN"))
    private void pockethome$savePocketWorlds(boolean silent, CallbackInfo ci) {
        if (PocketHomeServerManager1122.get() != null) PocketHomeServerManager1122.get().saveAll(true);
    }

    @Inject(method = "stop", at = @At("HEAD"))
    private void pockethome$onStop(CallbackInfo ci) {
        PocketHomeServerManager1122.stop();
    }
}
