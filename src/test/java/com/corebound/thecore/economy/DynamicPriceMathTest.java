package com.corebound.thecore.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
