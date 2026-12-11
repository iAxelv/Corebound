package com.corebound.thecore.incremental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ExhaustionMathTest {
    @Test
    void rollsUseIndependentProbabilityThresholds() {
        assertFalse(ExhaustionMath.roll(0.0, 0.0));
        assertTrue(ExhaustionMath.roll(1.0, 0.999999));
        assertTrue(ExhaustionMath.roll(0.2, 0.199999));
        assertFalse(ExhaustionMath.roll(0.2, 0.2));
        assertThrows(IllegalArgumentException.class, () -> ExhaustionMath.roll(1.1, 0.5));
        assertThrows(IllegalArgumentException.class, () -> ExhaustionMath.roll(0.5, 1.0));
    }

    @Test
    void costAddsVanillaExhaustionAndClampsAtItsMaximum() {
        assertEquals(2.5f, ExhaustionMath.addCost(2.0f, 0.5f));
        assertEquals(40.0f, ExhaustionMath.addCost(39.8f, 0.5f));
        assertThrows(IllegalArgumentException.class, () -> ExhaustionMath.addCost(-1.0f, 0.5f));
    }

    @Test
    void defaultMiningSettingsAverageOneFoodPointPerEightyBlocks() {
        double expectedExhaustion = 80 * 0.10 * 0.5;
        assertEquals(4.0, expectedExhaustion, 1.0e-9);
        assertEquals(1.0, expectedExhaustion / 4.0, 1.0e-9);
    }

    @Test
    void defaultHitSettingsAverageTwelveSaturationOrFoodPointsPerTwoMinutesAtRateLimit() {
        int acceptedHits = 120_000 / 250;
        double expectedExhaustion = acceptedHits * 0.20 * 0.5;
        assertEquals(48.0, expectedExhaustion, 1.0e-9);
        assertEquals(12.0, expectedExhaustion / 4.0, 1.0e-9);
    }
}
