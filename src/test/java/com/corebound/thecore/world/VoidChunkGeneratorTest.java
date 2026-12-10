package com.corebound.thecore.world;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VoidChunkGeneratorTest {
    @Test
    void enablesNormalMobSpawningOnTheVoidTerrain() {
        assertTrue(new VoidChunkGenerator().shouldGenerateMobs());
    }
}
