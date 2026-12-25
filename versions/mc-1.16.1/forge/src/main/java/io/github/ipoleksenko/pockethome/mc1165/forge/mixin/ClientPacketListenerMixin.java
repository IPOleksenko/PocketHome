package io.github.ipoleksenko.pockethome.mc1165.forge.mixin;

import net.minecraft.client.network.play.ClientPlayNetHandler;
import net.minecraft.util.RegistryKey;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;

@Mixin(ClientPlayNetHandler.class)
public interface ClientPacketListenerMixin {
    @Accessor("field_239162_s_")
    Set<RegistryKey<World>> pockethome$getLevels();
}
