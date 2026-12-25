package io.github.ipoleksenko.pockethome.shared.modern.mixin;

import io.github.ipoleksenko.pockethome.shared.modern.PocketHomeStorageMarker;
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

import java.nio.file.Path;

/**
 * Redirects getDimensionPath() so each player's PocketHome stores region/, data/, entities/,
 * poi/, and level.dat directly inside saves/PocketHome/<UUID>/ rather than nesting under
 * saves/<currentWorld>/dimensions/...
 */
@Mixin(LevelStorageSource.LevelStorageAccess.class)
public abstract class LevelStorageAccessMixin implements PocketHomeStorageMarker {
    @Shadow @Final public LevelStorageSource.LevelDirectory levelDirectory;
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
    private void pockethome$directPath(ResourceKey<Level> dimension, CallbackInfoReturnable<Path> cir) {
        if (this.pockethome$isPocketHomeRoot) {
            cir.setReturnValue(this.levelDirectory.path());
        }
    }
}
