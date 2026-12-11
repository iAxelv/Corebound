package com.corebound.thecore.format;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class DisplayNumberFormatTest {
    @Test
    void roundsToAtMostTwoDecimalPlacesAndRemovesTrailingZeros() {
        assertEquals("449.21", DisplayNumberFormat.format(new BigDecimal("449.2125")));
        assertEquals("224.61", DisplayNumberFormat.format(new BigDecimal("224.60625")));
        assertEquals("1.2", DisplayNumberFormat.format(new BigDecimal("1.2")));
        assertEquals("4", DisplayNumberFormat.format(new BigDecimal("4.000")));
    }

    @Test
    void roundsDoubleValuesToTwoDecimalPlaces() {
        assertEquals("12.35", DisplayNumberFormat.format(12.345));
    }
}
