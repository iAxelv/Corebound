package com.corebound.thecore.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class EssenceInfoMenuTest {
    @Test
    void normalizesLegacyMarketPrefixAndAddsCurrentPriceFluctuation() {
        assertEquals("<gray>Precio actual: %current% <dark_gray>(%fluctuation%)",
                EssenceInfoMenu.normalizeLegacyLoreLine("<gray>Mercado: Precio actual: %current%"));
    }

    @Test
    void removesLegacyMarketStatusAndFluctuationLines() {
        assertNull(EssenceInfoMenu.normalizeLegacyLoreLine("<red>Demanda: escasez, precio al alza"));
        assertNull(EssenceInfoMenu.normalizeLegacyLoreLine("<red>Offer: scarcity, price up"));
        assertNull(EssenceInfoMenu.normalizeLegacyLoreLine("%market%"));
        assertNull(EssenceInfoMenu.normalizeLegacyLoreLine("Fluctuation: +5%"));
    }
}
