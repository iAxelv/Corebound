package com.corebound.thecore.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class EconomyRewardMathTest {
    @Test
    void chanceRollUsesPercentBoundaries() {
        assertFalse(EconomyRewardMath.shouldReward(0, 0));
        assertTrue(EconomyRewardMath.shouldReward(0, 0.01));
        assertTrue(EconomyRewardMath.shouldReward(99.999, 100));
        assertFalse(EconomyRewardMath.shouldReward(25, 25));
        assertThrows(IllegalArgumentException.class, () -> EconomyRewardMath.shouldReward(100, 50));
    }

    @Test
    void validatesChanceAndAmountRangeLimits() {
        assertThrows(IllegalArgumentException.class, () -> range(-0.1, "0.01", "0.05"));
        assertThrows(IllegalArgumentException.class, () -> range(100.1, "0.01", "0.05"));
        assertThrows(IllegalArgumentException.class, () -> range(10, "0.05", "0.01"));
        assertThrows(IllegalArgumentException.class, () -> range(10, "0.01", "10.01"));
        assertThrows(IllegalArgumentException.class, () -> range(10, "0.001", "0.05"));
    }

    @Test
    void randomRewardIsWithinInclusiveConfiguredRangeAndRoundedToCents() {
        EconomyRewardMath.RewardRange range = range(20, "0.03", "0.07");
        for (int attempt = 0; attempt < 100; attempt++) {
            BigDecimal amount = EconomyRewardMath.randomAmount(range);
            assertTrue(amount.compareTo(range.minimum()) >= 0);
            assertTrue(amount.compareTo(range.maximum()) <= 0);
            assertEquals(2, amount.scale());
        }
    }

    @Test
    void miningPlacementProtectionOnlyAllowsNaturalOreBlocks() {
        assertTrue(EconomyRewardMath.isOreBlockName("DIAMOND_ORE"));
        assertTrue(EconomyRewardMath.isOreBlockName("DEEPSLATE_IRON_ORE"));
        assertTrue(EconomyRewardMath.isOreBlockName("ANCIENT_DEBRIS"));
        assertFalse(EconomyRewardMath.isOreBlockName("DIAMOND"));
        assertFalse(EconomyRewardMath.isOreBlockName("STONE"));
        assertFalse(EconomyRewardMath.isOreBlockName(null));
    }

    private EconomyRewardMath.RewardRange range(double chance, String minimum, String maximum) {
        return new EconomyRewardMath.RewardRange(
                chance, new BigDecimal(minimum), new BigDecimal(maximum));
    }
}
