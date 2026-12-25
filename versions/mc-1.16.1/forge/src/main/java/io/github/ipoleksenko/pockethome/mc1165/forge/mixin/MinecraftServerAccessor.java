package io.github.ipoleksenko.pockethome.mc1165.forge.mixin;

import net.minecraft.server.IDynamicRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RegistryKey;
import net.minecraft.world.World;
import net.minecraft.world.server.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.concurrent.Executor;

@Mixin(MinecraftServer.class)
public interface MinecraftServerAccessor {
    @Accessor("worlds")
    Map<RegistryKey<World>, ServerWorld> pockethome$getLevels();

    @Accessor("backgroundExecutor")
    Executor pockethome$getExecutor();

    @Accessor("field_240767_f_")
    IDynamicRegistries.Impl pockethome$getRegistryHolder();
}
