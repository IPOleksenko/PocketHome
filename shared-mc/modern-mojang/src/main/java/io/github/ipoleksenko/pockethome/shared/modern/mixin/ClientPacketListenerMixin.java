package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;

@Mixin(ClientPacketListener.class)
public interface ClientPacketListenerMixin {
    @Accessor("levels")
    Set<ResourceKey<Level>> pockethome$getLevels();
}
