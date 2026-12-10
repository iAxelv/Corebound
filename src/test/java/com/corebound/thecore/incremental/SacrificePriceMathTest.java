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
    void inactivityRaisesOnlyPreviouslyMarketedMaterialsAndRespectsTheCap() {
        BigDecimal base = new BigDecimal("10.00");

        assertEquals(new BigDecimal("10.00"),
                SacrificePriceMath.price(base, 0, 0.01, 0.25, 2.0, 48, false));
        assertEquals(new BigDecimal("15.00"),
                SacrificePriceMath.price(base, 0, 0.01, 0.25, 2.0, 12, true));
        assertEquals(new BigDecimal("20.00"),
                SacrificePriceMath.price(base, 0, 0.01, 0.25, 2.0, 48, true));
        assertEquals(new BigDecimal("19.00"),
                SacrificePriceMath.price(base, 10, 0.01, 0.25, 2.0, 24, true));
    }

    @Test
    void percentageChangeUsesTheRoundedCurrentPriceAgainstTheConfiguredBase() {
        assertEquals(new BigDecimal("25.0"), SacrificePriceMath.percentageChange(
                new BigDecimal("4.00"), new BigDecimal("5.00")));
        assertEquals(new BigDecimal("-75.0"), SacrificePriceMath.percentageChange(
                new BigDecimal("4.00"), new BigDecimal("1.00")));
        assertEquals(new BigDecimal("0.0"), SacrificePriceMath.percentageChange(
                new BigDecimal("0.20"), new BigDecimal("0.20")));
        assertThrows(IllegalArgumentException.class,
                () -> SacrificePriceMath.percentageChange(BigDecimal.ZERO, BigDecimal.ONE));
    }

    @Test
    void rejectsInvalidPriceSettings() {
        assertThrows(IllegalArgumentException.class,
                () -> SacrificePriceMath.price(new BigDecimal("1.00"), -1, 0.01, 0.25));
        assertThrows(IllegalArgumentException.class,
                () -> SacrificePriceMath.price(new BigDecimal("1.00"), 0, 0.01, 1.01));
        assertThrows(IllegalArgumentException.class,
                () -> SacrificePriceMath.price(new BigDecimal("1.00"), 0, 0.01, 0.25, 0.99, 0, true));
        assertThrows(IllegalArgumentException.class,
                () -> SacrificePriceMath.price(new BigDecimal("1.00"), 0, 0.01, 0.25, 2.0, -1, true));
    }
}
