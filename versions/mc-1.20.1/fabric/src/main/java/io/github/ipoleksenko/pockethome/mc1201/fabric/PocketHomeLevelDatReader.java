package io.github.ipoleksenko.pockethome.mc1201.fabric;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;

import java.io.IOException;
import java.nio.file.Path;

/** Direct compile-time level.dat reader for MC 1.20.0-1.20.2 (avoids reflection in Intermediary prod). */
public final class PocketHomeLevelDatReader {
    private PocketHomeLevelDatReader() {}

    public static CompoundTag readCompressed(Path levelDat) throws IOException {
        return NbtIo.readCompressed(levelDat.toFile());
    }
}
