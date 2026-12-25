package io.github.ipoleksenko.pockethome.mc1122.forge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.geometry.PlatformGeometry;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.chunk.IChunkGenerator;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class ChunkGeneratorPocketHome implements IChunkGenerator {
    private final World world;
    private final BiomeGenBase pocketBiome;

    public ChunkGeneratorPocketHome(World world, BiomeGenBase pocketBiome) {
        this.world = world;
        this.pocketBiome = pocketBiome;
    }

    @Override
    public Chunk provideChunk(int x, int z) {
        ChunkPrimer primer = new ChunkPrimer();
        if (PocketHomeMod.CONFIG_STORE != null) {
            PlatformGeometry geom = PocketHomeMod.CONFIG_STORE.getActiveConfig().getPlatformGeometry();
            int bx = x * 16, bz = z * 16;
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    if (geom.isPlatformBlock(bx + lx, PocketHomeConstants.PLATFORM_Y, bz + lz)) {
                        primer.setBlockState(lx, PocketHomeConstants.PLATFORM_Y, lz, Blocks.BEDROCK.getDefaultState());
                    }
                }
            }
        }
        Chunk chunk = new Chunk(this.world, primer, x, z);
        Arrays.fill(chunk.getBiomeArray(), (byte) BiomeGenBase.getIdForBiome(this.pocketBiome));
        chunk.generateSkylightMap();
        return chunk;
    }

    @Override public void populate(int x, int z) {}
    @Override public boolean generateStructures(Chunk chunkIn, int x, int z) { return false; }
    @Override public List<BiomeGenBase.SpawnListEntry> getPossibleCreatures(EnumCreatureType creatureType, BlockPos pos) { return Collections.emptyList(); }
    @Override public BlockPos getStrongholdGen(World worldIn, String structureName, BlockPos position) { return null; }
    @Override public void recreateStructures(Chunk chunkIn, int x, int z) {}
}
