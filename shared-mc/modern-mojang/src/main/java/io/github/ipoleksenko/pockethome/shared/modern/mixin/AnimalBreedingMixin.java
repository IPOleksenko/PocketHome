package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Allows intentional mob breeding inside PocketHome using pure Sponge Mixin (no MixinExtras dependency).
 */
@Mixin(Animal.class)
public abstract class AnimalBreedingMixin {
    @Redirect(
        method = "spawnChildFromBreeding",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntityWithPassengers(Lnet/minecraft/world/entity/Entity;)V"
        ),
        require = 0
    )
    private void pockethome$allowBreeding(ServerLevel level, Entity baby) {
        PocketHomeGenerationGuard.enterIntentionalSpawn();
        try {
            level.addFreshEntityWithPassengers(baby);
        } finally {
            PocketHomeGenerationGuard.exitIntentionalSpawn();
        }
    }
}
