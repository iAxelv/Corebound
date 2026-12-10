package com.corebound.thecore.incremental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SacrificePriceRepositoryTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void demandPersistsPerIslandAndPerMaterial() throws Exception {
        Path file = temporaryDirectory.resolve("sacrifice_prices.yml");
        SacrificePriceRepository repository = new SacrificePriceRepository(file.toFile());
        repository.recordSale(3, Map.of(Material.WHEAT, 12, Material.CARROT, 4));
        repository.recordSale(3, Map.of(Material.WHEAT, 2));
        repository.recordSale(8, Map.of(Material.WHEAT, 5));

        SacrificePriceRepository loaded = new SacrificePriceRepository(file.toFile());
        assertEquals(14.0, loaded.sales(3, Material.WHEAT), 1.0e-9);
        assertEquals(4.0, loaded.sales(3, Material.CARROT), 1.0e-9);
        assertEquals(5.0, loaded.sales(8, Material.WHEAT), 1.0e-9);
        assertEquals(0.0, loaded.sales(8, Material.CARROT), 1.0e-9);
        assertEquals(0L, loaded.lastSaleMillis(8, Material.CARROT));
        assertTrue(loaded.lastSaleMillis(3, Material.WHEAT) > 0);
        assertTrue(loaded.lastSaleMillis(3, Material.CARROT) > 0);
        assertTrue(loaded.lastSaleMillis(8, Material.WHEAT) > 0);
        assertEquals(repository.lastSaleMillis(3, Material.WHEAT), loaded.lastSaleMillis(3, Material.WHEAT));
        assertEquals(repository.lastSaleMillis(3, Material.CARROT), loaded.lastSaleMillis(3, Material.CARROT));
    }

    @Test
    void loadsExistingDemandWithoutInventingMarketHistory() throws Exception {
        Path file = temporaryDirectory.resolve("legacy-sacrifice-prices.yml");
        Files.writeString(file, "islands:\n  4:\n    items:\n      WHEAT: 12.0\n");

        SacrificePriceRepository repository = new SacrificePriceRepository(file.toFile());

        assertEquals(12.0, repository.sales(4, Material.WHEAT), 1.0e-9);
        assertEquals(0L, repository.lastSaleMillis(4, Material.WHEAT));
    }

    @Test
    void demandDecayAllowsPricesToRecover() throws Exception {
        SacrificePriceRepository repository = new SacrificePriceRepository(
                temporaryDirectory.resolve("decay.yml").toFile());
        repository.recordSale(2, Map.of(Material.SUGAR_CANE, 100, Material.WHEAT, 1));
        long lastSugarCaneSale = repository.lastSaleMillis(2, Material.SUGAR_CANE);

        repository.decaySales(0.5);

        assertEquals(50.0, repository.sales(2, Material.SUGAR_CANE), 1.0e-9);
        assertEquals(0.5, repository.sales(2, Material.WHEAT), 1.0e-9);
        assertEquals(lastSugarCaneSale, repository.lastSaleMillis(2, Material.SUGAR_CANE));
        SacrificePriceRepository loaded = new SacrificePriceRepository(
                temporaryDirectory.resolve("decay.yml").toFile());
        assertEquals(50.0, loaded.sales(2, Material.SUGAR_CANE), 1.0e-9);
        assertEquals(0.5, loaded.sales(2, Material.WHEAT), 1.0e-9);
        assertEquals(lastSugarCaneSale, loaded.lastSaleMillis(2, Material.SUGAR_CANE));
    }
}
