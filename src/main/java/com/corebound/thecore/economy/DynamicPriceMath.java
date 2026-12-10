package com.corebound.thecore.economy;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class DynamicPriceMath {
    private static final BigDecimal MINIMUM_QUOTE = new BigDecimal("0.01");
    private static final BigDecimal MINIMUM_BUY_QUOTE = new BigDecimal("0.02");
    private static final BigDecimal CENT = new BigDecimal("0.01");

    private DynamicPriceMath() { }

    public record TradePrices(BigDecimal buyMarket, BigDecimal sellMarket, BigDecimal buy, BigDecimal sell) {
        /** Legacy single-market accessor; new pricing code should use each side explicitly. */
        public BigDecimal market() { return buyMarket; }
    }

    /**
     * Calculates isolated market curves: player purchases raise only the buy
     * market price, while player sales lower only the sell market price.
     */
    public static TradePrices tradePrices(BigDecimal basePrice, long purchases, long sales, double purchaseStep,
            double minimumMultiplier, double maximumMultiplier, double spread) {
        BigDecimal buyMarket = buyMarketPrice(basePrice, purchases, purchaseStep, minimumMultiplier,
                maximumMultiplier);
        BigDecimal sellMarket = sellMarketPrice(basePrice, sales, purchaseStep, minimumMultiplier,
                maximumMultiplier);
        return tradePrices(basePrice, buyMarket, sellMarket, minimumMultiplier, maximumMultiplier, spread);
    }

    public static BigDecimal buyMarketPrice(BigDecimal basePrice, long purchases, double purchaseStep,
            double minimumMultiplier, double maximumMultiplier) {
        validateCurve(basePrice, purchaseStep, minimumMultiplier, maximumMultiplier);
        double multiplier = boundedMultiplier(1.0 + Math.min(Math.max(0L, purchases), 1000L) * purchaseStep,
                minimumMultiplier, maximumMultiplier);
        return scaledPrice(basePrice, multiplier);
    }

    public static BigDecimal sellMarketPrice(BigDecimal basePrice, long sales, double purchaseStep,
            double minimumMultiplier, double maximumMultiplier) {
        validateCurve(basePrice, purchaseStep, minimumMultiplier, maximumMultiplier);
        double multiplier = boundedMultiplier(1.0 - Math.min(Math.max(0L, sales), 1000L) * purchaseStep,
                minimumMultiplier, maximumMultiplier);
        return scaledPrice(basePrice, multiplier);
    }

    /** Legacy helper for callers that still supply one shared market midpoint. */
    public static TradePrices tradePrices(BigDecimal basePrice, BigDecimal marketPrice, double minimumMultiplier,
            double maximumMultiplier, double spread) {
        return tradePrices(basePrice, marketPrice, marketPrice, minimumMultiplier, maximumMultiplier, spread);
    }

    /**
     * Applies the configured spread to independent market curves and caps the
     * sell quote below the cheapest possible buy quote over the full bounds.
     */
    public static TradePrices tradePrices(BigDecimal basePrice, BigDecimal buyMarket, BigDecimal sellMarket,
            double minimumMultiplier, double maximumMultiplier, double spread) {
        validateSpread(basePrice, minimumMultiplier, maximumMultiplier, spread);
        if (buyMarket == null || buyMarket.signum() <= 0 || sellMarket == null || sellMarket.signum() <= 0) {
            throw new IllegalArgumentException("Market prices must be positive.");
        }
        BigDecimal buyingFactor = BigDecimal.valueOf(1.0 + spread);
        BigDecimal sellingFactor = BigDecimal.valueOf(1.0 - spread);
        BigDecimal buy = buyMarket.multiply(buyingFactor).setScale(2, RoundingMode.HALF_UP)
                .max(MINIMUM_BUY_QUOTE);
        BigDecimal sell = sellMarket.multiply(sellingFactor).setScale(2, RoundingMode.HALF_UP)
                .max(MINIMUM_QUOTE);
        BigDecimal cheapestBuy = basePrice.multiply(BigDecimal.valueOf(minimumMultiplier))
                .multiply(buyingFactor).setScale(2, RoundingMode.HALF_UP).max(MINIMUM_BUY_QUOTE);
        // Reserve two cents for rounding so even independently fluctuating
        // curves cannot make an immediate buy-then-sell profitable.
        BigDecimal safeSellCeiling = cheapestBuy.subtract(CENT.multiply(BigDecimal.valueOf(2)))
                .max(MINIMUM_QUOTE);
        sell = sell.min(safeSellCeiling).min(buy.subtract(CENT).max(MINIMUM_QUOTE));
        return new TradePrices(buyMarket, sellMarket, buy, sell);
    }

    public static BigDecimal percentageChange(BigDecimal baseline, BigDecimal current) {
        if (baseline == null || baseline.signum() <= 0) {
            throw new IllegalArgumentException("Baseline price must be positive.");
        }
        return current.subtract(baseline).multiply(BigDecimal.valueOf(100))
                .divide(baseline, 2, RoundingMode.HALF_UP);
    }

    private static void validateCurve(BigDecimal basePrice, double purchaseStep, double minimumMultiplier,
            double maximumMultiplier) {
        if (basePrice == null || basePrice.signum() <= 0 || !Double.isFinite(purchaseStep) || purchaseStep < 0
                || !Double.isFinite(minimumMultiplier) || !Double.isFinite(maximumMultiplier)
                || minimumMultiplier <= 0 || minimumMultiplier > 1 || maximumMultiplier < 1
                || maximumMultiplier < minimumMultiplier) {
            throw new IllegalArgumentException("Invalid dynamic price settings.");
        }
    }

    private static void validateSpread(BigDecimal basePrice, double minimumMultiplier, double maximumMultiplier,
            double spread) {
        if (basePrice == null || basePrice.signum() <= 0
                || !Double.isFinite(minimumMultiplier) || !Double.isFinite(maximumMultiplier)
                || minimumMultiplier <= 0 || minimumMultiplier > 1 || maximumMultiplier < 1
                || maximumMultiplier < minimumMultiplier
                || !Double.isFinite(spread) || spread <= 0 || spread >= 1
                || spread <= (maximumMultiplier - minimumMultiplier) / (maximumMultiplier + minimumMultiplier)) {
            throw new IllegalArgumentException("Invalid shop spread settings.");
        }
    }

    private static double boundedMultiplier(double value, double minimumMultiplier, double maximumMultiplier) {
        return Math.max(minimumMultiplier, Math.min(maximumMultiplier, value));
    }

    private static BigDecimal scaledPrice(BigDecimal basePrice, double multiplier) {
        return basePrice.multiply(BigDecimal.valueOf(multiplier)).setScale(2, RoundingMode.HALF_UP)
                .max(MINIMUM_QUOTE);
    }
}
