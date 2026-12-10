package com.corebound.thecore.incremental;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class SacrificePriceMath {
    private SacrificePriceMath() { }

    private static final double SCARCITY_RAMP_HOURS = 24.0;

    /** Percentage change of the final rounded unit price from its configured base value. */
    public static BigDecimal percentageChange(BigDecimal basePrice, BigDecimal currentPrice) {
        if (basePrice == null || basePrice.signum() <= 0 || currentPrice == null || currentPrice.signum() <= 0) {
            throw new IllegalArgumentException("Sacrifice prices must be positive.");
        }
        return currentPrice.subtract(basePrice).multiply(BigDecimal.valueOf(100))
                .divide(basePrice, 1, RoundingMode.HALF_UP);
    }

    public static BigDecimal price(BigDecimal basePrice, double sales, double priceStep, double minimumMultiplier) {
        return price(basePrice, sales, priceStep, minimumMultiplier, 1.0, 0.0, false);
    }

    public static BigDecimal price(
            BigDecimal basePrice,
            double sales,
            double priceStep,
            double minimumMultiplier,
            double maximumMultiplier,
            double hoursSinceLastSale,
            boolean hasMarketHistory) {
        if (basePrice == null || basePrice.signum() <= 0 || !Double.isFinite(sales) || sales < 0
                || !Double.isFinite(priceStep) || priceStep < 0
                || !Double.isFinite(minimumMultiplier) || minimumMultiplier <= 0 || minimumMultiplier > 1
                || !Double.isFinite(maximumMultiplier) || maximumMultiplier < 1
                || !Double.isFinite(hoursSinceLastSale) || hoursSinceLastSale < 0) {
            throw new IllegalArgumentException("Invalid sacrifice price settings.");
        }
        double scarcityPremium = hasMarketHistory
                ? Math.min(maximumMultiplier - 1.0,
                        hoursSinceLastSale * (maximumMultiplier - 1.0) / SCARCITY_RAMP_HOURS)
                : 0.0;
        double multiplier = Math.max(minimumMultiplier,
                Math.min(maximumMultiplier, 1.0 + scarcityPremium - sales * priceStep));
        return basePrice.multiply(BigDecimal.valueOf(multiplier))
                .setScale(2, RoundingMode.HALF_UP)
                .max(new BigDecimal("0.01"));
    }
}
