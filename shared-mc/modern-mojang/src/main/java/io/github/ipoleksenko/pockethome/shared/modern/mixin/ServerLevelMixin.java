package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.core.protection.PocketHomeGenerationGuard;
import io.github.ipoleksenko.pockethome.core.runtime.PocketHomeHooks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Blocks non-player LivingEntities (mobs, animals, ambient, water, flying, modded mobs)
 * from entering or spawning inside PocketHome ServerLevels.
 * Non-living entities (primed TNT for visual/sound tests, items, players) remain allowed.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {

    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void pockethome$blockNonPlayerEntities(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        ServerLevel self = (ServerLevel) (Object) this;
        if (!PocketHomeHooks.isPocketHomeWorld(self)) {
            return;
        }
        if (entity instanceof LivingEntity && !(entity instanceof Player)) {
            // Allow ONLY intentional spawns via commands (/summon), spawn eggs, or breeding.
            // Natural spawns and unsolicited mod spawns remain strictly blocked.
            if (!PocketHomeGenerationGuard.isIntentionalSpawnAllowed()) {
                PocketHomeGenerationGuard.recordBlockedMobSpawn();
                cir.setReturnValue(false);
            }
        }
    }
}
