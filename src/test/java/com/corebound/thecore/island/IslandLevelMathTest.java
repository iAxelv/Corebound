package com.corebound.thecore.island;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class IslandLevelMathTest {
    @Test
    void weightedPlacedBlocksIncreaseLevelAndRemovingBlocksReducesIt() {
        Map<IslandLevelBlock, Long> counts = new EnumMap<>(IslandLevelBlock.class);
        counts.put(IslandLevelBlock.COAL, 2L);
        counts.put(IslandLevelBlock.IRON, 3L);
        counts.put(IslandLevelBlock.NETHERITE, 1L);

        assertEquals(18, IslandLevelMath.level(counts, defaultWeights()));

        counts.put(IslandLevelBlock.IRON, 1L);
        assertEquals(14, IslandLevelMath.level(counts, defaultWeights()));
    }

    @Test
    void rawMetalBlocksAndBuddingAmethystBelongToTheirFamilies() {
        assertEquals(IslandLevelBlock.IRON, IslandLevelBlock.fromMaterial("RAW_IRON_BLOCK").orElseThrow());
        assertEquals(IslandLevelBlock.COPPER, IslandLevelBlock.fromMaterial("RAW_COPPER_BLOCK").orElseThrow());
        assertEquals(IslandLevelBlock.GOLD, IslandLevelBlock.fromMaterial("RAW_GOLD_BLOCK").orElseThrow());
        assertEquals(IslandLevelBlock.AMETHYST, IslandLevelBlock.fromMaterial("BUDDING_AMETHYST").orElseThrow());
        assertTrue(IslandLevelBlock.fromMaterial("STONE").isEmpty());
    }

    @Test
    void negativeCountsAndWeightsNeverCreateNegativeLevel() {
        Map<IslandLevelBlock, Long> counts = Map.of(IslandLevelBlock.DIAMOND, -8L);
        Map<IslandLevelBlock, Long> weights = Map.of(IslandLevelBlock.DIAMOND, -4L);
        assertEquals(0, IslandLevelMath.level(counts, weights));
    }

    private Map<IslandLevelBlock, Long> defaultWeights() {
        Map<IslandLevelBlock, Long> weights = new EnumMap<>(IslandLevelBlock.class);
        for (IslandLevelBlock block : IslandLevelBlock.values()) {
            weights.put(block, block.defaultWeight());
        }
        return weights;
    }
}
