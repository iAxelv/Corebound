package com.corebound.thecore.incremental;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class SacrificePriceMath {
    private SacrificePriceMath() { }

    public static BigDecimal price(BigDecimal basePrice, double sales, double priceStep, double minimumMultiplier) {
        if (basePrice == null || basePrice.signum() <= 0 || !Double.isFinite(sales) || sales < 0
                || !Double.isFinite(priceStep) || priceStep < 0
                || !Double.isFinite(minimumMultiplier) || minimumMultiplier <= 0 || minimumMultiplier > 1) {
            throw new IllegalArgumentException("Invalid sacrifice price settings.");
        }
        double multiplier = Math.max(minimumMultiplier, 1.0 - sales * priceStep);
        return basePrice.multiply(BigDecimal.valueOf(multiplier))
                .setScale(2, RoundingMode.HALF_UP)
                .max(new BigDecimal("0.01"));
    }
}
