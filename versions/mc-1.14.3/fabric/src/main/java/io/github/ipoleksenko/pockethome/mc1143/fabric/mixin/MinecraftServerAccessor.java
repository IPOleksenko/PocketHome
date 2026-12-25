package io.github.ipoleksenko.pockethome.mc1143.fabric.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.concurrent.Executor;

@Mixin(MinecraftServer.class)
public interface MinecraftServerAccessor {
    @Accessor("worlds")
    Map<DimensionType, ServerWorld> pockethome$getWorlds();

    @Accessor("workerExecutor")
    Executor pockethome$getWorkerExecutor();
}
