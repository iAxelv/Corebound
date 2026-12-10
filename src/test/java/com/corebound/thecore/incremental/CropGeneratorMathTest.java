package com.corebound.thecore.incremental;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class CropGeneratorMathTest {
    @Test
    void shotsPerCycleUsesOneShotAtLevelsZeroAndOneThenMatchesLevelThroughTen() {
        assertEquals(1, CropGeneratorMath.shotsPerCycle(0));
        assertEquals(1, CropGeneratorMath.shotsPerCycle(1));
        assertEquals(java.util.List.of(2, 3, 4, 5, 6, 7, 8, 9, 10),
                IntStream.rangeClosed(2, 10).map(CropGeneratorMath::shotsPerCycle).boxed().toList());
    }

    @Test
    void shotsPerCycleClampsInvalidLevels() {
        assertEquals(1, CropGeneratorMath.shotsPerCycle(-1));
        assertEquals(10, CropGeneratorMath.shotsPerCycle(11));
    }
}
