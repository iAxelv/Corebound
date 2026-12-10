package com.corebound.thecore.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class DynamicPriceMathTest {
    @Test
    void keepsDynamicPricesWithinConfiguredBounds() {
        BigDecimal base = new BigDecimal("100.00");
        BigDecimal floor = DynamicPriceMath.price(base, 0, 1000, 1000, 1000, 0.02, 0.5, 3.0, 0.1);
        BigDecimal ceiling = DynamicPriceMath.price(base, 1000, 0, 1000, 1000, 0.02, 0.5, 3.0, 0.1);
        assertEquals(new BigDecimal("50.00"), floor);
        assertEquals(new BigDecimal("300.00"), ceiling);
    }

    @Test
    void spreadPreventsImmediateResaleProfitAcrossFullPriceRange() {
        BigDecimal base = new BigDecimal("100.00");
        DynamicPriceMath.TradePrices cheapestBuy = DynamicPriceMath.tradePrices(
                base, new BigDecimal("50.00"), 0.5, 3.0, 0.75);
        DynamicPriceMath.TradePrices mostExpensiveSell = DynamicPriceMath.tradePrices(
                base, new BigDecimal("300.00"), 0.5, 3.0, 0.75);

        assertTrue(mostExpensiveSell.sell().compareTo(cheapestBuy.buy()) < 0);
        assertTrue(mostExpensiveSell.sell().compareTo(cheapestBuy.buy().subtract(new BigDecimal("0.01"))) <= 0);
    }

    @Test
    void spreadKeepsMinimumCentQuotesStrictlyOrdered() {
        DynamicPriceMath.TradePrices prices = DynamicPriceMath.tradePrices(
                new BigDecimal("0.01"), new BigDecimal("0.01"), 0.5, 3.0, 0.75);
        assertTrue(prices.sell().compareTo(prices.buy()) < 0);
    }
}
