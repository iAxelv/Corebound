package com.corebound.thecore.economy;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class DynamicPriceMath {
    private DynamicPriceMath() { }

    public record TradePrices(BigDecimal market, BigDecimal buy, BigDecimal sell) { }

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

    /**
     * Applies a symmetric market spread while keeping the sell quote below the
     * cheapest possible buy quote across the full configured market range.
     */
    public static TradePrices tradePrices(BigDecimal basePrice, BigDecimal marketPrice, double minimumMultiplier,
            double maximumMultiplier, double spread) {
        if (basePrice.signum() <= 0 || marketPrice.signum() <= 0
                || !Double.isFinite(minimumMultiplier) || !Double.isFinite(maximumMultiplier)
                || minimumMultiplier <= 0 || maximumMultiplier < minimumMultiplier
                || !Double.isFinite(spread) || spread <= 0 || spread >= 1
                || spread <= (maximumMultiplier - minimumMultiplier) / (maximumMultiplier + minimumMultiplier)) {
            throw new IllegalArgumentException("Invalid shop spread settings.");
        }
        BigDecimal buyingFactor = BigDecimal.valueOf(1.0 + spread);
        BigDecimal sellingFactor = BigDecimal.valueOf(1.0 - spread);
        BigDecimal buy = marketPrice.multiply(buyingFactor).setScale(2, RoundingMode.HALF_UP)
                .max(new BigDecimal("0.02"));
        BigDecimal sell = marketPrice.multiply(sellingFactor).setScale(2, RoundingMode.HALF_UP)
                .max(new BigDecimal("0.01"));
        BigDecimal cheapestBuy = basePrice.multiply(BigDecimal.valueOf(minimumMultiplier))
                .multiply(buyingFactor).setScale(2, RoundingMode.HALF_UP).max(new BigDecimal("0.02"));
        // The dynamic midpoint is rounded to cents before quoting; reserve a
        // second cent so midpoint rounding cannot erase the strict inequality.
        BigDecimal safeSellCeiling = cheapestBuy.subtract(new BigDecimal("0.02")).max(new BigDecimal("0.01"));
        sell = sell.min(safeSellCeiling).min(buy.subtract(new BigDecimal("0.01")).max(new BigDecimal("0.01")));
        return new TradePrices(marketPrice, buy, sell);
    }

    public static BigDecimal percentageChange(BigDecimal baseline, BigDecimal current) {
        if (baseline.signum() <= 0) throw new IllegalArgumentException("Baseline price must be positive.");
        return current.subtract(baseline).multiply(BigDecimal.valueOf(100))
                .divide(baseline, 2, RoundingMode.HALF_UP);
    }
}
