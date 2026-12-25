package io.github.ipoleksenko.pockethome.mc1122.legacyfabric.mixin;

import io.github.ipoleksenko.pockethome.mc1122.legacyfabric.PocketHomeCommand1122LF;
import io.github.ipoleksenko.pockethome.mc1122.legacyfabric.PocketHomeServerManager1122LF;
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
        PocketHomeServerManager1122LF.start(self);
        if (self.getCommandManager() instanceof CommandRegistry) {
            ((CommandRegistry) self.getCommandManager()).registerCommand(new PocketHomeCommand1122LF());
        }
    }

    @Inject(method = "getWorld(I)Lnet/minecraft/server/world/ServerWorld;", at = @At("HEAD"), cancellable = true)
    private void pockethome$lookupPocketWorld(int id, CallbackInfoReturnable<ServerWorld> cir) {
        PocketHomeServerManager1122LF mgr = PocketHomeServerManager1122LF.get();
        if (mgr != null) {
            ServerWorld w = mgr.getPocketWorld(id);
            if (w != null) cir.setReturnValue(w);
        }
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void pockethome$tickPocketWorlds(CallbackInfo ci) {
        if (PocketHomeServerManager1122LF.get() != null) PocketHomeServerManager1122LF.get().tickWorldsAndPlayers();
    }

    @Inject(method = "saveWorlds", at = @At("RETURN"))
    private void pockethome$savePocketWorlds(boolean silent, CallbackInfo ci) {
        if (PocketHomeServerManager1122LF.get() != null) PocketHomeServerManager1122LF.get().saveAll(true);
    }

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void pockethome$onStop(CallbackInfo ci) { PocketHomeServerManager1122LF.stop(); }
}
