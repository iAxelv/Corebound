package com.corebound.thecore.incremental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class SacrificePriceMathTest {
    @Test
    void moreUnitsLowerPriceUntilTheConfiguredFloor() {
        BigDecimal base = new BigDecimal("1.00");

        assertEquals(new BigDecimal("1.00"), SacrificePriceMath.price(base, 0, 0.01, 0.25));
        assertEquals(new BigDecimal("0.80"), SacrificePriceMath.price(base, 20, 0.01, 0.25));
        assertEquals(new BigDecimal("0.25"), SacrificePriceMath.price(base, 100, 0.01, 0.25));
    }

    @Test
    void rejectsInvalidPriceSettings() {
        assertThrows(IllegalArgumentException.class,
                () -> SacrificePriceMath.price(new BigDecimal("1.00"), -1, 0.01, 0.25));
        assertThrows(IllegalArgumentException.class,
                () -> SacrificePriceMath.price(new BigDecimal("1.00"), 0, 0.01, 1.01));
    }
}
