package io.github.ipoleksenko.pockethome.mc1710.forge;

import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Blocks;
import net.minecraft.util.IProgressUpdate;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;
import io.github.ipoleksenko.pockethome.core.geometry.PlatformGeometry;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Pure empty void IChunkProvider for Minecraft 1.7.10 Forge.
 * Generates empty air chunks assigned exclusively to the PocketHome biome ID.
 */
public final class ChunkProviderPocketHome implements IChunkProvider {
    private final World world;
    private final int biomeId;

    public ChunkProviderPocketHome(World world, int biomeId) {
        this.world = world;
        this.biomeId = biomeId;
    }

    @Override
    public boolean chunkExists(int x, int z) {
        return true;
    }

    @Override
    public Chunk provideChunk(int x, int z) {
        net.minecraft.block.Block[] blocks = new net.minecraft.block.Block[32768];
        byte[] metas = new byte[32768];
        if (PocketHomeMod.CONFIG_STORE != null) {
            PlatformGeometry geom = PocketHomeMod.CONFIG_STORE.getActiveConfig().getPlatformGeometry();
            int baseX = x * 16;
            int baseZ = z * 16;
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    if (geom.isPlatformBlock(baseX + lx, PocketHomeConstants.PLATFORM_Y, baseZ + lz)) {
                        // k = 32768 / 256 = 128; index = (lx * 128 * 16) | (lz * 128) | 0
                        blocks[(lx << 11) | (lz << 7)] = Blocks.bedrock;
                    }
                }
            }
        }
        Chunk chunk = new Chunk(this.world, blocks, metas, x, z);
        Arrays.fill(chunk.getBiomeArray(), (byte) this.biomeId);
        chunk.generateSkylightMap();
        chunk.isTerrainPopulated = true;
        chunk.isLightPopulated = true;
        return chunk;
    }

    @Override
    public Chunk loadChunk(int x, int z) {
        return provideChunk(x, z);
    }

    @Override
    public void populate(IChunkProvider provider, int x, int z) {
        // Intentionally empty: zero ores, trees, caves, structures, or decorations.
    }

    @Override
    public boolean saveChunks(boolean saveAll, IProgressUpdate progress) {
        return true;
    }

    @Override
    public boolean unloadQueuedChunks() {
        return false;
    }

    @Override
    public boolean canSave() {
        return true;
    }

    @Override
    public String makeString() {
        return "PocketHomeVoidProvider";
    }

    @Override
    public List getPossibleCreatures(EnumCreatureType type, int x, int y, int z) {
        return Collections.emptyList();
    }

    @Override
    public ChunkPosition func_147416_a(World world, String name, int x, int y, int z) {
        return null;
    }

    @Override
    public int getLoadedChunkCount() {
        return 0;
    }

    @Override
    public void recreateStructures(int x, int z) {
    }

    @Override
    public void saveExtraData() {
    }
}
