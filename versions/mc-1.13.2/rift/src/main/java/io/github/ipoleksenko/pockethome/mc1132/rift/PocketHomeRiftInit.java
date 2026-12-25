package io.github.ipoleksenko.pockethome.mc1132.rift;

import io.github.ipoleksenko.pockethome.mc1144.ornithe.PocketHomeMod;
import org.dimdev.rift.listener.BiomeAdder;
import org.dimdev.riftloader.RiftLoader;
import org.dimdev.riftloader.listener.InitializationListener;
import org.spongepowered.asm.mixin.Mixins;

import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;

/**
 * Native Rift 1.13.2 entrypoint: registers PocketHome mixins early during loader init,
 * then initializes PocketHomeConfigStore and registers pockethome:pockethome once MC
 * bootstrap finishes inside BiomeAdder.registerBiomes().
 */
public final class PocketHomeRiftInit implements InitializationListener, BiomeAdder {
    public static Path getConfigDir() {
        return RiftLoader.instance.configDir.toPath();
    }

    @Override
    public void onInitialization() {
        Mixins.addConfiguration("mixins.pockethome.json");
    }

    @Override
    public void registerBiomes() {
        new PocketHomeMod().onInitialize();
    }

    @Override
    public Collection getOverworldBiomes() {
        return Collections.emptyList();
    }
}