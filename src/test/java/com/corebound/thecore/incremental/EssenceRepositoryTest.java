package com.corebound.thecore.incremental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EssenceRepositoryTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void balancesPersistAndAccumulateExactFractionalValues() throws Exception {
        UUID playerId = UUID.randomUUID();
        Path file = temporaryDirectory.resolve("essences.yml");
        EssenceRepository repository = new EssenceRepository(file.toFile());
        repository.deposit(playerId, new BigDecimal("1.2"), new BigDecimal("0.25"), new BigDecimal("2.5"));
        repository.deposit(playerId, new BigDecimal("0.3"), new BigDecimal("0.7"), new BigDecimal("0.75"));

        EssenceRepository.Balance balance = new EssenceRepository(file.toFile()).balance(playerId);

        assertEquals(new BigDecimal("1.5"), balance.mineral());
        assertEquals(new BigDecimal("0.95"), balance.vegetal());
        assertEquals(new BigDecimal("3.25"), balance.hostile());
    }

    @Test
    void withdrawalIsAtomicAndCannotSpendMoreThanTheBalance() throws Exception {
        UUID playerId = UUID.randomUUID();
        Path file = temporaryDirectory.resolve("withdrawals.yml");
        EssenceRepository repository = new EssenceRepository(file.toFile());
        repository.deposit(playerId, new BigDecimal("2.50"), new BigDecimal("1.25"));

        assertTrue(repository.withdraw(playerId, new BigDecimal("1.5"), new BigDecimal("0.25")));
        assertFalse(repository.withdraw(playerId, new BigDecimal("1.01"), BigDecimal.ZERO));

        EssenceRepository.Balance balance = new EssenceRepository(file.toFile()).balance(playerId);
        assertEquals(new BigDecimal("1.00"), balance.mineral());
        assertEquals(new BigDecimal("1.00"), balance.vegetal());
    }

    @Test
    void arborealEssencePersistsAndCanBeSpentAtomically() throws Exception {
        UUID playerId = UUID.randomUUID();
        Path file = temporaryDirectory.resolve("arboreal.yml");
        EssenceRepository repository = new EssenceRepository(file.toFile());
        repository.deposit(playerId, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("8.5"));

        assertTrue(repository.withdraw(playerId, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("3.25")));
        assertFalse(repository.withdraw(playerId, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("5.26")));
        assertEquals(new BigDecimal("5.25"), new EssenceRepository(file.toFile()).balance(playerId).arboreal());
    }

    @Test
    void hostileEssenceWithdrawalsAreAtomic() throws Exception {
        UUID playerId = UUID.randomUUID();
        EssenceRepository repository = new EssenceRepository(temporaryDirectory.resolve("hostile.yml").toFile());
        repository.deposit(playerId, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("3.5"));

        assertTrue(repository.withdraw(playerId, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1.25")));
        assertFalse(repository.withdraw(playerId, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("2.26")));
        assertEquals(new BigDecimal("2.25"), repository.balance(playerId).hostile());
    }

}
