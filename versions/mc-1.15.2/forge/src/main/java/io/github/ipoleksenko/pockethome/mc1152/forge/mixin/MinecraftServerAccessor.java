package io.github.ipoleksenko.pockethome.mc1152.forge.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.dimension.DimensionType;
import net.minecraft.world.server.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.concurrent.Executor;

@Mixin(MinecraftServer.class)
public interface MinecraftServerAccessor {
    @Accessor("worlds")
    Map<DimensionType, ServerWorld> pockethome$getLevels();

    @Accessor("backgroundExecutor")
    Executor pockethome$getExecutor();
}
