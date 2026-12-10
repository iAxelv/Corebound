package com.corebound.thecore.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EconomyRepositoryTest {
    @TempDir Path temp;

    @Test
    void persistsBalancesPurchasesAndSavedPrices() throws Exception {
        Path file = temp.resolve("data/economies.yml");
        UUID player = UUID.randomUUID();
        EconomyRepository repository = new EconomyRepository(file.toFile());
        assertEquals(new BigDecimal("100.00"), repository.balance(player, new BigDecimal("100")));
        assertTrue(repository.purchase(player, new BigDecimal("12.50"), new BigDecimal("100"),
                "blocks.stone", new BigDecimal("2.50"), 5));
        assertFalse(repository.purchase(player, new BigDecimal("1000"), new BigDecimal("100"),
                "blocks.stone", new BigDecimal("2.50"), 5));

        EconomyRepository reloaded = new EconomyRepository(file.toFile());
        assertEquals(new BigDecimal("87.50"), reloaded.balance(player, BigDecimal.ZERO));
        assertEquals(5L, reloaded.purchases("blocks.stone"));
        assertEquals(new BigDecimal("2.50"), reloaded.savedPrice("blocks.stone"));
        assertThrows(IllegalArgumentException.class, () -> reloaded.change(player, new BigDecimal("90"),
                EconomyRepository.Change.TAKE, BigDecimal.ZERO));
        assertEquals(new BigDecimal("87.50"), reloaded.balance(player, BigDecimal.ZERO));
    }

    @Test
    void purchaseAndSalesHistoriesPersistAndDecayIndependently() throws Exception {
        Path file = temp.resolve("data/decay.yml");
        UUID player = UUID.randomUUID();
        EconomyRepository repository = new EconomyRepository(file.toFile());
        assertTrue(repository.purchase(player, new BigDecimal("10.00"), new BigDecimal("100.00"),
                "blocks.stone", new BigDecimal("1.00"), 10));
        assertTrue(repository.sell(player, new BigDecimal("20.00"), new BigDecimal("100.00"),
                "blocks.stone", new BigDecimal("1.00"), 20));

        repository.decayPurchases(0.5);
        assertEquals(5L, repository.purchases("blocks.stone"));
        assertEquals(20L, repository.sales("blocks.stone"));
        repository.decaySales(0.5);
        assertEquals(5L, repository.purchases("blocks.stone"));
        assertEquals(10L, repository.sales("blocks.stone"));

        EconomyRepository reloaded = new EconomyRepository(file.toFile());
        assertEquals(5L, reloaded.purchases("blocks.stone"));
        assertEquals(10L, reloaded.sales("blocks.stone"));
    }

    @Test
    void oneUnitHistoryCanRecoverInsteadOfStickingAtOneForever() throws Exception {
        EconomyRepository repository = new EconomyRepository(temp.resolve("data/low-activity.yml").toFile());
        repository.seedSales("blocks.stone", 1);
        repository.decaySales(0.99);

        assertEquals(0L, repository.sales("blocks.stone"));
    }

    @Test
    void seedsLegacyCatalogSalesOnlyOnceAndSeedDecays() throws Exception {
        Path file = temp.resolve("data/seed.yml");
        EconomyRepository repository = new EconomyRepository(file.toFile());
        repository.seedSales("blocks.stone", 20);
        repository.seedSales("blocks.stone", 50);
        repository.decaySales(0.5);

        assertEquals(10L, repository.sales("blocks.stone"));
        EconomyRepository reloaded = new EconomyRepository(file.toFile());
        reloaded.seedSales("blocks.stone", 20);
        assertEquals(10L, reloaded.sales("blocks.stone"));
    }

    @Test
    void sellingCreditsAndUpdatesSupplyExactlyOnceAtomically() throws Exception {
        Path file = temp.resolve("data/sales.yml");
        UUID player = UUID.randomUUID();
        EconomyRepository repository = new EconomyRepository(file.toFile());
        assertEquals(new BigDecimal("100.00"), repository.balance(player, new BigDecimal("100")));

        assertTrue(repository.sell(player, new BigDecimal("12.50"), new BigDecimal("100"),
                "blocks.stone", new BigDecimal("2.00"), 5));
        assertEquals(5L, repository.sales("blocks.stone"));
        assertEquals(new BigDecimal("112.50"), repository.balance(player, BigDecimal.ZERO));

        EconomyRepository reloaded = new EconomyRepository(file.toFile());
        assertEquals(5L, reloaded.sales("blocks.stone"));
        assertEquals(0L, reloaded.purchases("blocks.stone"));
        assertEquals(new BigDecimal("112.50"), reloaded.balance(player, BigDecimal.ZERO));
        assertEquals(new BigDecimal("2.00"), reloaded.savedPrice("blocks.stone"));
    }
}
