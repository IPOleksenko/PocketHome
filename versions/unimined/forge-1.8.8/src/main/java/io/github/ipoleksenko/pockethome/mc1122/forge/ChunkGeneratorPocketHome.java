package io.github.ipoleksenko.pockethome.mc1122.forge;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.geometry.PlatformGeometry;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Blocks;
import net.minecraft.util.BlockPos;
import net.minecraft.util.IProgressUpdate;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.chunk.IChunkProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class ChunkGeneratorPocketHome implements IChunkProvider {
    private final World world;
    private final int biomeId;

    public ChunkGeneratorPocketHome(World world, int biomeId) {
        this.world = world;
        this.biomeId = biomeId;
    }

    @Override public boolean chunkExists(int x, int z) { return true; }

    @Override
    public Chunk provideChunk(int x, int z) {
        ChunkPrimer primer = new ChunkPrimer();
        if (PocketHomeMod.CONFIG_STORE != null) {
            PlatformGeometry geom = PocketHomeMod.CONFIG_STORE.getActiveConfig().getPlatformGeometry();
            int baseX = x * 16;
            int baseZ = z * 16;
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    if (geom.isPlatformBlock(baseX + lx, PocketHomeConstants.PLATFORM_Y, baseZ + lz)) {
                        primer.setBlockState(lx, PocketHomeConstants.PLATFORM_Y, lz, Blocks.bedrock.getDefaultState());
                    }
                }
            }
        }
        Chunk chunk = new Chunk(this.world, primer, x, z);
        Arrays.fill(chunk.getBiomeArray(), (byte) this.biomeId);
        chunk.generateSkylightMap();
        chunk.setTerrainPopulated(true);
        chunk.setLightPopulated(true);
        return chunk;
    }

    @Override public Chunk provideChunk(BlockPos pos) { return provideChunk(pos.getX() >> 4, pos.getZ() >> 4); }
    @Override public void populate(IChunkProvider provider, int x, int z) {}
    @Override public boolean func_177460_a(IChunkProvider provider, Chunk chunk, int x, int z) { return false; }
    @Override public boolean saveChunks(boolean saveAll, IProgressUpdate progress) { return true; }
    @Override public boolean unloadQueuedChunks() { return false; }
    @Override public boolean canSave() { return true; }
    @Override public String makeString() { return "PocketHomeVoidProvider"; }
    @Override public List<BiomeGenBase.SpawnListEntry> getPossibleCreatures(EnumCreatureType type, BlockPos pos) { return Collections.emptyList(); }
    @Override public BlockPos getStrongholdGen(World worldIn, String structureName, BlockPos position) { return null; }
    @Override public int getLoadedChunkCount() { return 0; }
    @Override public void recreateStructures(Chunk chunkIn, int x, int z) {}
    @Override public void saveExtraData() {}
}
