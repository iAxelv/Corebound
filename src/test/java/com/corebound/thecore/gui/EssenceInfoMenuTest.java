package com.corebound.thecore.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.corebound.thecore.incremental.EssenceService;
import java.math.BigDecimal;
import java.util.List;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class EssenceInfoMenuTest {
    @Test
    void sortsSacrificeValuesByDescendingFluctuation() {
        EssenceService.SacrificeValue negative = sacrificeValue(Material.COAL, "100", "98");
        EssenceService.SacrificeValue lowerPositive = sacrificeValue(Material.IRON_INGOT, "100", "104");
        EssenceService.SacrificeValue higherPositive = sacrificeValue(Material.DIAMOND, "100", "105");

        assertEquals(List.of(higherPositive, lowerPositive, negative), EssenceInfoMenu.sortByFluctuation(
                List.of(negative, lowerPositive, higherPositive)));
    }

    private EssenceService.SacrificeValue sacrificeValue(Material material, String basePrice, String currentPrice) {
        return new EssenceService.SacrificeValue(material, material.name(), EssenceService.Type.ORES,
                new BigDecimal(basePrice), new BigDecimal(currentPrice), 0.0);
    }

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
