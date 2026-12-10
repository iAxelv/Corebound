package com.corebound.thecore.economy;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class DynamicPriceMath {
    private DynamicPriceMath() { }

    public static BigDecimal price(BigDecimal basePrice, long purchases, long sales, double averageBalance,
            double targetAverageBalance, double purchaseStep, double minimumMultiplier,
            double maximumMultiplier, double balanceHealthWeight) {
        if (basePrice.signum() <= 0 || !Double.isFinite(averageBalance) || !Double.isFinite(targetAverageBalance)
                || targetAverageBalance <= 0 || !Double.isFinite(purchaseStep) || purchaseStep < 0
                || !Double.isFinite(minimumMultiplier) || !Double.isFinite(maximumMultiplier)
                || minimumMultiplier <= 0 || maximumMultiplier < minimumMultiplier
                || !Double.isFinite(balanceHealthWeight) || balanceHealthWeight < 0) {
            throw new IllegalArgumentException("Invalid dynamic price settings.");
        }
        long netDemand = Math.max(-1000, Math.min(1000, purchases - sales));
        double demand = 1.0 + netDemand * purchaseStep;
        double health = 1.0 + Math.max(-0.5,
                Math.min(0.5, (targetAverageBalance - averageBalance) / targetAverageBalance * balanceHealthWeight));
        double multiplier = Math.max(minimumMultiplier, Math.min(maximumMultiplier, demand * health));
        return basePrice.multiply(BigDecimal.valueOf(multiplier)).setScale(2, RoundingMode.HALF_UP)
                .max(new BigDecimal("0.01"));
    }
}
