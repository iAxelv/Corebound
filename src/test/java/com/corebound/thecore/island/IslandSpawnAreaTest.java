package com.corebound.thecore.island;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IslandSpawnAreaTest {
    @Test
    void blockContainmentMatchesTheSquareIslandBorder() {
        assertTrue(IslandSpawnArea.containsBlock(35, -35, 0, 0, 35));
        assertFalse(IslandSpawnArea.containsBlock(36, 0, 0, 0, 35));
        assertFalse(IslandSpawnArea.containsBlock(0, -36, 0, 0, 35));
    }

    @Test
    void edgeChunksIntersectTheIslandButDoNotExpandItsBuildableArea() {
        assertTrue(IslandSpawnArea.intersectsChunk(2, 0, 0, 0, 35));
        assertFalse(IslandSpawnArea.containsBlock(40, 0, 0, 0, 35));
        assertFalse(IslandSpawnArea.intersectsChunk(3, 0, 0, 0, 35));
    }
}
