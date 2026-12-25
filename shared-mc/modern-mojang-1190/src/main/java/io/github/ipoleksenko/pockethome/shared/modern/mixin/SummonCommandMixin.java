package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import net.minecraft.server.commands.SummonCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 1.18.2-1.19.2 SummonCommand uses spawnEntity(...) instead of createEntity(...).
 */
@Mixin(SummonCommand.class)
public abstract class SummonCommandMixin {
    @Redirect(
        method = "spawnEntity",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;tryAddFreshEntityWithPassengers(Lnet/minecraft/world/entity/Entity;)Z"
        ),
        require = 0
    )
    private static boolean pockethome$allowCommandSummon(ServerLevel level, Entity entity) {
        PocketHomeGenerationGuard.enterIntentionalSpawn();
        try {
            return level.tryAddFreshEntityWithPassengers(entity);
        } finally {
            PocketHomeGenerationGuard.exitIntentionalSpawn();
        }
    }
}
