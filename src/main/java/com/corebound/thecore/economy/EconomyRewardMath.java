package com.corebound.thecore.economy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.concurrent.ThreadLocalRandom;

/** Pure reward probability and amount calculations shared by the reward service and tests. */
public final class EconomyRewardMath {
    public static final BigDecimal MAX_REWARD = new BigDecimal("10.00");

    private EconomyRewardMath() {
    }

    public record RewardRange(double chancePercent, BigDecimal minimum, BigDecimal maximum) {
        public RewardRange {
            if (!Double.isFinite(chancePercent) || chancePercent < 0 || chancePercent > 100) {
                throw new IllegalArgumentException("Reward chance must be between 0 and 100 percent.");
            }
            minimum = normalized(minimum, "minimum");
            maximum = normalized(maximum, "maximum");
            if (minimum.signum() <= 0 || maximum.compareTo(minimum) < 0
                    || maximum.compareTo(MAX_REWARD) > 0) {
                throw new IllegalArgumentException("Reward amounts must be positive, ordered, and no greater than 10.");
            }
        }

        private static BigDecimal normalized(BigDecimal amount, String name) {
            if (amount == null) {
                throw new IllegalArgumentException("Reward " + name + " amount is required.");
            }
            try {
                return amount.setScale(2, RoundingMode.UNNECESSARY);
            } catch (ArithmeticException exception) {
                throw new IllegalArgumentException("Reward amounts may have at most two decimal places.", exception);
            }
        }
    }

    public static boolean shouldReward(double roll, double chancePercent) {
        if (!Double.isFinite(roll) || roll < 0 || roll >= 100
                || !Double.isFinite(chancePercent) || chancePercent < 0 || chancePercent > 100) {
            throw new IllegalArgumentException("Reward roll and chance must be within their valid ranges.");
        }
        return roll < chancePercent;
    }

    /** Returns a uniformly selected amount in cents, including both configured endpoints. */
    public static BigDecimal randomAmount(RewardRange range) {
        long minimumCents = range.minimum().movePointRight(2).longValueExact();
        long maximumCents = range.maximum().movePointRight(2).longValueExact();
        long cents = ThreadLocalRandom.current().nextLong(minimumCents, maximumCents + 1);
        return BigDecimal.valueOf(cents, 2);
    }

    public static boolean isRewardEligibleMiningBlock(org.bukkit.Material material, boolean playerPlaced) {
        return !playerPlaced && isOreBlock(material);
    }

    public static boolean isOreBlock(org.bukkit.Material material) {
        if (material == null || !material.isBlock()) {
            return false;
        }
        return isOreBlockName(material.name());
    }

    /** Pure material-name check, kept free of Bukkit registry access so it is unit-testable. */
    public static boolean isOreBlockName(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        return name.endsWith("_ORE")
                || name.equals("NETHER_QUARTZ_ORE")
                || name.equals("NETHER_GOLD_ORE")
                || name.equals("ANCIENT_DEBRIS");
    }
}
