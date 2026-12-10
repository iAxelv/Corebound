package com.corebound.thecore.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class DynamicPriceMathTest {
    private static final BigDecimal BASE = new BigDecimal("100.00");
    private static final double STEP = 0.002;
    private static final double MINIMUM = 0.5;
    private static final double MAXIMUM = 3.0;
    private static final double SPREAD = 0.75;

    @Test
    void purchaseCountChangesOnlyPlayerBuyQuote() {
        DynamicPriceMath.TradePrices quiet = prices(0, 0);
        DynamicPriceMath.TradePrices morePurchases = prices(10, 0);

        assertTrue(morePurchases.buy().compareTo(quiet.buy()) > 0);
        assertEquals(quiet.sell(), morePurchases.sell());
        assertEquals(quiet.sellMarket(), morePurchases.sellMarket());
    }

    @Test
    void salesCountChangesOnlyPlayerSellQuote() {
        DynamicPriceMath.TradePrices quiet = prices(0, 0);
        DynamicPriceMath.TradePrices moreSales = prices(0, 10);

        assertTrue(moreSales.sell().compareTo(quiet.sell()) < 0);
        assertEquals(quiet.buy(), moreSales.buy());
        assertEquals(quiet.buyMarket(), moreSales.buyMarket());
    }

    @Test
    void independentCurvesStayWithinConfiguredBounds() {
        DynamicPriceMath.TradePrices prices = prices(1000, 1000);

        assertEquals(new BigDecimal("300.00"), prices.buyMarket());
        assertEquals(new BigDecimal("50.00"), prices.sellMarket());
    }

    @Test
    void spreadPreventsImmediateResaleProfitAcrossIndependentExtremes() {
        BigDecimal cheapestBuy = DynamicPriceMath.tradePrices(BASE,
                new BigDecimal("50.00"), new BigDecimal("300.00"), MINIMUM, MAXIMUM, SPREAD).buy();
        BigDecimal mostExpensiveSell = DynamicPriceMath.tradePrices(BASE,
                new BigDecimal("300.00"), new BigDecimal("300.00"), MINIMUM, MAXIMUM, SPREAD).sell();

        assertTrue(mostExpensiveSell.compareTo(cheapestBuy) < 0);
        assertTrue(mostExpensiveSell.compareTo(cheapestBuy.subtract(new BigDecimal("0.01"))) <= 0);
    }

    @Test
    void spreadKeepsMinimumCentQuotesStrictlyOrdered() {
        DynamicPriceMath.TradePrices prices = DynamicPriceMath.tradePrices(
                new BigDecimal("0.01"), new BigDecimal("0.01"), MINIMUM, MAXIMUM, SPREAD);
        assertTrue(prices.sell().compareTo(prices.buy()) < 0);
    }

    private DynamicPriceMath.TradePrices prices(long purchases, long sales) {
        return DynamicPriceMath.tradePrices(BASE, purchases, sales, STEP, MINIMUM, MAXIMUM, SPREAD);
    }
}
