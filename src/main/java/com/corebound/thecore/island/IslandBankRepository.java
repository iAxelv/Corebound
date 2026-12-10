package com.corebound.thecore.island;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public final class IslandBankRepository {
    public record Bank(BigDecimal balance, long interestWindowStart, long lastInterestAt) {
        public Bank {
            balance = balance == null ? BigDecimal.ZERO : balance.max(BigDecimal.ZERO);
            interestWindowStart = Math.max(0, interestWindowStart);
            lastInterestAt = Math.max(0, lastInterestAt);
        }
    }

    public record InterestResult(Bank bank, BigDecimal accrued, long cycles) {
    }

    private final File file;
    private final Map<Long, Bank> banks = new LinkedHashMap<>();

    public IslandBankRepository(File file) {
        this.file = file;
        load();
    }

    public synchronized Bank bank(long islandIndex, long now) {
        return banks.computeIfAbsent(islandIndex, ignored -> new Bank(BigDecimal.ZERO, now, now));
    }

    public synchronized Map<Long, Bank> all() {
        return Map.copyOf(banks);
    }

    public synchronized void deposit(long islandIndex, BigDecimal amount, long now) throws IOException {
        requirePositive(amount);
        Bank previous = bank(islandIndex, now);
        long windowStart = previous.balance().signum() == 0 ? now : previous.interestWindowStart();
        long lastInterestAt = previous.balance().signum() == 0 ? now : previous.lastInterestAt();
        saveUpdated(islandIndex, previous,
                new Bank(previous.balance().add(amount), windowStart, lastInterestAt));
    }

    public synchronized boolean withdraw(long islandIndex, BigDecimal amount, long now) throws IOException {
        requirePositive(amount);
        Bank previous = bank(islandIndex, now);
        if (previous.balance().compareTo(amount) < 0) {
            return false;
        }
        saveUpdated(islandIndex, previous,
                new Bank(previous.balance().subtract(amount), previous.interestWindowStart(), previous.lastInterestAt()));
        return true;
    }

    public synchronized InterestResult accrueInterest(
            long islandIndex, BigDecimal percent, long cycleMillis, long now) throws IOException {
        if (cycleMillis <= 0) {
            throw new IllegalArgumentException("Interest cycle must be greater than zero.");
        }
        Bank previous = bank(islandIndex, now);
        long elapsed = Math.max(0, now - previous.interestWindowStart());
        long cycles = elapsed / cycleMillis;
        if (cycles == 0) {
            return new InterestResult(previous, BigDecimal.ZERO, 0);
        }

        BigDecimal updatedBalance = previous.balance();
        BigDecimal accrued = BigDecimal.ZERO;
        for (long cycle = 0; cycle < cycles; cycle++) {
            BigDecimal earned = IslandBankMath.interest(updatedBalance, percent);
            updatedBalance = updatedBalance.add(earned);
            accrued = accrued.add(earned);
        }
        long lastInterestAt = previous.interestWindowStart() + cycles * cycleMillis;
        Bank updated = new Bank(updatedBalance, lastInterestAt, lastInterestAt);
        saveUpdated(islandIndex, previous, updated);
        return new InterestResult(updated, accrued, cycles);
    }

    public synchronized void flush() throws IOException {
        save();
    }

    private void saveUpdated(long islandIndex, Bank previous, Bank updated) throws IOException {
        banks.put(islandIndex, updated);
        try {
            save();
        } catch (IOException exception) {
            banks.put(islandIndex, previous);
            throw exception;
        }
    }

    private void save() throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<Long, Bank> entry : banks.entrySet()) {
            String path = "banks." + entry.getKey();
            Bank bank = entry.getValue();
            yaml.set(path + ".balance", bank.balance().toPlainString());
            yaml.set(path + ".interest-window-start", bank.interestWindowStart());
            yaml.set(path + ".last-interest-at", bank.lastInterestAt());
        }
        Path target = file.toPath();
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "banks-", ".yml.tmp");
        try {
            Files.writeString(temporary, yaml.saveToString());
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private void load() {
        if (!file.isFile()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = yaml.getConfigurationSection("banks");
        if (section == null) {
            return;
        }
        for (String indexKey : section.getKeys(false)) {
            ConfigurationSection bank = section.getConfigurationSection(indexKey);
            if (bank == null) {
                continue;
            }
            try {
                long index = Long.parseLong(indexKey);
                long legacyInterestAt = bank.getLong("last-interest-at", bank.getLong("interest-window-start", 0));
                banks.put(index, new Bank(
                        new BigDecimal(bank.getString("balance", "0")),
                        bank.getLong("interest-window-start", legacyInterestAt),
                        legacyInterestAt));
            } catch (IllegalArgumentException ignored) {
                // Ignore obsolete owner-keyed or malformed entries instead of failing plugin startup.
            }
        }
    }

    private void requirePositive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Bank transfers must be greater than zero.");
        }
    }
}
