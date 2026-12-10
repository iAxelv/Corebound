package com.corebound.thecore.island;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.corebound.thecore.economy.EconomyFormat;
import java.math.BigDecimal;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IslandBankRepositoryTest {
    @TempDir
    Path directory;

    @Test
    void accruesCompoundedInterestAndPersistsTheNextWindow() throws Exception {
        var file = directory.resolve("banks.yml").toFile();
        IslandBankRepository repository = new IslandBankRepository(file);
        long island = 42L;
        repository.deposit(island, new BigDecimal("100"), 1_000L);

        IslandBankRepository.InterestResult first = repository.accrueInterest(
                island, new BigDecimal("10"), 60_000L, 61_000L);
        assertEquals(1, first.cycles());
        assertEquals(new BigDecimal("10.00"), first.accrued());
        assertEquals(new BigDecimal("110.00"), first.bank().balance());
        assertEquals(61_000L, first.bank().interestWindowStart());
        assertEquals(61_000L, first.bank().lastInterestAt());

        IslandBankRepository.InterestResult afterRestart = new IslandBankRepository(file).accrueInterest(
                island, new BigDecimal("10"), 60_000L, 181_000L);
        assertEquals(2, afterRestart.cycles());
        assertEquals(new BigDecimal("23.10"), afterRestart.accrued());
        assertEquals(new BigDecimal("133.10"), afterRestart.bank().balance());
        assertEquals(181_000L, afterRestart.bank().lastInterestAt());
    }

    @Test
    void supportsSharedBalanceDepositsAndSafeWithdrawals() throws Exception {
        IslandBankRepository repository = new IslandBankRepository(directory.resolve("banks.yml").toFile());
        long island = 7L;
        repository.deposit(island, new BigDecimal("12.50"), 50L);
        repository.deposit(island, new BigDecimal("7.25"), 100L);

        assertFalse(repository.withdraw(island, new BigDecimal("20"), 100L));
        assertTrue(repository.withdraw(island, new BigDecimal("5.25"), 100L));
        assertEquals(new BigDecimal("14.50"), repository.bank(island, 100L).balance());
    }

    @Test
    void splitsAmountsAndFormatsPointsWithoutTrailingZeroes() {
        assertEquals(new BigDecimal("12.34"), IslandBankMath.half(new BigDecimal("24.69")));
        assertEquals(BigDecimal.ZERO, IslandBankMath.half(new BigDecimal("0.01")));
        assertEquals("1250", IslandBankMath.format(new BigDecimal("1250.000")));
        assertEquals("0.125", IslandBankMath.format(new BigDecimal("0.12500")));
        assertEquals("1.250,00", EconomyFormat.format(new BigDecimal("1250")));
        assertEquals("0m 59s", IslandBankMath.remaining(1_000L, 60_999L));
    }
}
