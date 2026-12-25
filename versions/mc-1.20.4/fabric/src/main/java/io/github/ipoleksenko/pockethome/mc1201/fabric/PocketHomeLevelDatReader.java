package io.github.ipoleksenko.pockethome.mc1201.fabric;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

import java.io.IOException;
import java.nio.file.Path;

/** Direct compile-time level.dat reader for MC 1.20.3-1.20.4 (NbtAccounter overload). */
public final class PocketHomeLevelDatReader {
    private PocketHomeLevelDatReader() {}

    public static CompoundTag readCompressed(Path levelDat) throws IOException {
        return NbtIo.readCompressed(levelDat, NbtAccounter.unlimitedHeap());
    }
}
