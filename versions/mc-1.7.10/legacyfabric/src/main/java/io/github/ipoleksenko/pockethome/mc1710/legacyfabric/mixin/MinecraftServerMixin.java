package io.github.ipoleksenko.pockethome.mc1710.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1710.legacyfabric.PocketHomeCommand1710LF;
import io.github.ipoleksenko.pockethome.mc1710.legacyfabric.PocketHomeServerManager1710LF;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandRegistry;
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
        PocketHomeServerManager1710LF.start(self);
        if (self.getCommandManager() instanceof CommandRegistry) {
            ((CommandRegistry) self.getCommandManager()).registerCommand(new PocketHomeCommand1710LF());
        }
    }

    @Inject(method = "getWorld(I)Lnet/minecraft/server/world/ServerWorld;", at = @At("HEAD"), cancellable = true)
    private void pockethome$lookupPocketWorld(int id, CallbackInfoReturnable<ServerWorld> cir) {
        PocketHomeServerManager1710LF mgr = PocketHomeServerManager1710LF.get();
        if (mgr != null) {
            ServerWorld w = mgr.getPocketWorld(id);
            if (w != null) cir.setReturnValue(w);
        }
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void pockethome$tickPocketWorlds(CallbackInfo ci) {
        PocketHomeServerManager1710LF mgr = PocketHomeServerManager1710LF.get();
        if (mgr != null) mgr.tickWorldsAndPlayers();
    }

    @Inject(method = "saveWorlds", at = @At("RETURN"))
    private void pockethome$savePocketWorlds(boolean silent, CallbackInfo ci) {
        PocketHomeServerManager1710LF mgr = PocketHomeServerManager1710LF.get();
        if (mgr != null) mgr.saveAll(true);
    }

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void pockethome$onStop(CallbackInfo ci) {
        PocketHomeServerManager1710LF.stop();
    }
}
