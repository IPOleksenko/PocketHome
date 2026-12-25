package io.github.ipoleksenko.pockethome.mc1165.fabric.mixin;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.concurrent.Executor;

@Mixin(MinecraftServer.class)
public interface MinecraftServerAccessor {
    @Accessor("levels")
    Map<ResourceKey<Level>, ServerLevel> pockethome$getLevels();

    @Accessor("executor")
    Executor pockethome$getExecutor();

    @Accessor("registryHolder")
    RegistryAccess.RegistryHolder pockethome$getRegistryHolder();
}
