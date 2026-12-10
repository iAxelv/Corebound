package com.corebound.thecore.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class EconomyFormatTest {
    @Test
    void formatsIsoMoneyAndCompactsAmounts() {
        assertEquals("1.000,00", EconomyFormat.format(new BigDecimal("1000")));
        assertEquals("1k", EconomyFormat.compact(new BigDecimal("1000")));
        assertEquals("1M", EconomyFormat.compact(new BigDecimal("1000000")));
        assertEquals("999,5", EconomyFormat.compact(new BigDecimal("999.50")));
    }
}
