package io.github.ipoleksenko.pockethome.mc100.ornithe.mixin;

import io.github.ipoleksenko.pockethome.mc100.ornithe.PocketHomeWorldManager100;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.entity.mob.player.HungerManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMixin {
    @Redirect(
        method = "mobTick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/mob/player/HungerManager;getFoodLevel()I")
    )
    private int pockethome$allowSprintAtZeroFood(HungerManager hunger) {
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        if (PocketHomeWorldManager100.isPocketHomeWorld(self.world)) {
            return 20;
        }
        return hunger.getFoodLevel();
    }
}
