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
    void sortsSacrificeValuesByDescendingCurrentPrice() {
        EssenceService.SacrificeValue negativeWithHighestPrice = sacrificeValue(Material.EMERALD, "200", "160");
        EssenceService.SacrificeValue higherFluctuation = sacrificeValue(Material.DIAMOND, "100", "105");
        EssenceService.SacrificeValue lowestPrice = sacrificeValue(Material.COAL, "100", "98");

        assertEquals(List.of(negativeWithHighestPrice, higherFluctuation, lowestPrice),
                EssenceInfoMenu.sortByCurrentPrice(List.of(lowestPrice, higherFluctuation, negativeWithHighestPrice)));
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
