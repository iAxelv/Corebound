package com.corebound.thecore.economy;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Integration point for services that own player currency balances.
 *
 * <p>Economy implementations should register this contract with Bukkit's
 * ServicesManager. Returning {@code false} means the transaction was not
 * applied; callers must not show a success message in that case.</p>
 */
public interface CurrencyAccount {
    boolean deposit(UUID playerId, BigDecimal amount, String transactionType) throws IOException;
}
