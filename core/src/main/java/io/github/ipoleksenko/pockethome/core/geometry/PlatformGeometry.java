package io.github.ipoleksenko.pockethome.core.geometry;

import io.github.ipoleksenko.pockethome.core.PocketHomeConstants;

import java.util.ArrayList;
import java.util.List;

/**
 * Computes exact square platform bounds centered at (0, 0) on Y = 0 for both odd and even sizes,
 * plus world border compatibility math.
 */
public final class PlatformGeometry {
    private final int size;
    private final int minX;
    private final int maxX;
    private final int minZ;
    private final int maxZ;

    public PlatformGeometry(int size) {
        if (size < PocketHomeConstants.MIN_PLATFORM_SIZE || size > PocketHomeConstants.MAX_PLATFORM_SIZE) {
            throw new IllegalArgumentException(
                "Platform size must be between " + PocketHomeConstants.MIN_PLATFORM_SIZE
                    + " and " + PocketHomeConstants.MAX_PLATFORM_SIZE + ", got: " + size
            );
        }
        this.size = size;
        // For odd size s=2k+1: min=-k, max=k  (count = 2k+1 = s, centered exactly at 0)
        // For even size s=2k:  min=-k, max=k-1 (count = 2k = s, symmetric around origin 0.0)
        this.minX = -(size / 2);
        this.maxX = this.minX + size - 1;
        this.minZ = this.minX;
        this.maxZ = this.maxX;
    }

    public int getSize() {
        return size;
    }

    public int getMinX() {
        return minX;
    }

    public int getMaxX() {
        return maxX;
    }

    public int getMinZ() {
        return minZ;
    }

    public int getMaxZ() {
        return maxZ;
    }

    public int getPlatformY() {
        return PocketHomeConstants.PLATFORM_Y;
    }

    /**
     * Exact center X coordinate for entity spawning (0.5 for odd sizes, 0.0 for even sizes).
     */
    public double getCenterEntityX() {
        return (minX + maxX + 1) / 2.0;
    }

    /**
     * Exact center Z coordinate for entity spawning (0.5 for odd sizes, 0.0 for even sizes).
     */
    public double getCenterEntityZ() {
        return (minZ + maxZ + 1) / 2.0;
    }

    public boolean isPlatformBlock(int x, int y, int z) {
        return y == PocketHomeConstants.PLATFORM_Y
            && x >= minX && x <= maxX
            && z >= minZ && z <= maxZ;
    }

    /**
     * Returns true if the given (x, z) column lies inside the platform footprint.
     */
    public boolean isWithinFootprint(int x, int z) {
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    /**
     * Returns the minimum world border radius (in chunks from 0,0) required so the entire
     * square platform [minX, maxX+1) x [minZ, maxZ+1) fits inside [-R*16, +R*16].
     */
    public int minimumBorderRadiusChunks() {
        int absMin = Math.abs(minX);
        int absMaxEdge = Math.abs(maxX + 1);
        int requiredBlocks = Math.max(absMin, absMaxEdge);
        return Math.max(PocketHomeConstants.MIN_BORDER_RADIUS_CHUNKS, (requiredBlocks + 15) / 16);
    }

    /**
     * Returns true if a world border centered at (0, 0) with radius R chunks encloses the platform.
     */
    public boolean fitsInsideBorder(int borderRadiusChunks) {
        if (borderRadiusChunks < PocketHomeConstants.MIN_BORDER_RADIUS_CHUNKS) {
            return false;
        }
        return borderRadiusChunks >= minimumBorderRadiusChunks();
    }

    /**
     * WorldBorder diameter in blocks for a given chunk radius centered at (0, 0).
     */
    public static double borderDiameterBlocks(int borderRadiusChunks) {
        return borderRadiusChunks * 32.0;
    }

    /**
     * Checks whether an entity position lies inside the allowed border [-R*16, +R*16].
     */
    public static boolean isInsideBorder(double x, double z, int borderRadiusChunks) {
        double half = borderRadiusChunks * 16.0;
        return x >= -half && x <= half && z >= -half && z <= half;
    }

    /**
     * Enumerates every bedrock block position belonging to this platform.
     */
    public List<BlockCoordinate> allPlatformBlocks() {
        List<BlockCoordinate> blocks = new ArrayList<BlockCoordinate>(size * size);
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                blocks.add(new BlockCoordinate(x, PocketHomeConstants.PLATFORM_Y, z));
            }
        }
        return blocks;
    }
}
