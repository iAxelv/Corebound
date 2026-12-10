package com.corebound.thecore.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class EssenceInfoMenuTest {
    @Test
    void marketStatusMatchesTheDirectionOfThePriceChange() {
        assertEquals("essence-market-offer", EssenceInfoMenu.marketMessageKey(new BigDecimal("-4.0")));
        assertEquals("essence-market-demand", EssenceInfoMenu.marketMessageKey(new BigDecimal("4.0")));
        assertEquals("essence-market-balanced", EssenceInfoMenu.marketMessageKey(BigDecimal.ZERO));
    }
}
