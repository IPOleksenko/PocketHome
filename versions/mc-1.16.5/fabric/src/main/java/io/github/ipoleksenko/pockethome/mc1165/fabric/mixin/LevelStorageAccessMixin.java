package io.github.ipoleksenko.pockethome.mc1165.fabric.mixin;

import io.github.ipoleksenko.pockethome.mc1165.fabric.PocketHomeStorageMarker;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;
import java.nio.file.Path;

@Mixin(LevelStorageSource.LevelStorageAccess.class)
public abstract class LevelStorageAccessMixin implements PocketHomeStorageMarker {
    @Shadow @Final private Path levelPath;
    @Unique private boolean pockethome$isPocketHomeRoot = false;

    @Override
    public void pockethome$markAsPocketHomeRoot() {
        this.pockethome$isPocketHomeRoot = true;
    }

    @Override
    public boolean pockethome$isPocketHomeRoot() {
        return this.pockethome$isPocketHomeRoot;
    }

    @Inject(method = "getDimensionPath", at = @At("HEAD"), cancellable = true)
    private void pockethome$directPath(ResourceKey<Level> dimension, CallbackInfoReturnable<File> cir) {
        if (this.pockethome$isPocketHomeRoot) {
            cir.setReturnValue(this.levelPath.toFile());
        }
    }
}
