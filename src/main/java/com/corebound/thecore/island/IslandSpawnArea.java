package com.corebound.thecore.island;

public final class IslandSpawnArea {
    private IslandSpawnArea() {
    }

    public static boolean containsBlock(int blockX, int blockZ, long centerX, long centerZ, double radius) {
        return Math.abs(blockX - centerX) <= radius && Math.abs(blockZ - centerZ) <= radius;
    }

    public static boolean intersectsChunk(int chunkX, int chunkZ, long centerX, long centerZ, double radius) {
        int minimumX = chunkX << 4;
        int minimumZ = chunkZ << 4;
        int maximumX = minimumX + 15;
        int maximumZ = minimumZ + 15;
        return maximumX >= Math.ceil(centerX - radius)
                && minimumX <= Math.floor(centerX + radius)
                && maximumZ >= Math.ceil(centerZ - radius)
                && minimumZ <= Math.floor(centerZ + radius);
    }
}
