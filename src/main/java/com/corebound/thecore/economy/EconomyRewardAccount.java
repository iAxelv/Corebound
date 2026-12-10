package com.corebound.thecore.economy;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.UUID;

/** Adapts the current economy repository to the reward deposit contract. */
public final class EconomyRewardAccount implements CurrencyAccount {
    private final EconomyService economy;

    public EconomyRewardAccount(EconomyService economy) {
        this.economy = economy;
    }

    @Override
    public boolean deposit(UUID playerId, BigDecimal amount, String transactionType) throws IOException {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Reward deposits must be positive.");
        }
        economy.repository().change(
                playerId, amount, EconomyRepository.Change.GIVE, economy.startingBalance());
        return true;
    }
}
