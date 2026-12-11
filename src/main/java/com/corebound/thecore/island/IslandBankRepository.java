package com.corebound.thecore.island;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public final class IslandBankRepository {
    public enum TransactionType {
        INTEREST,
        DEPOSIT,
        WITHDRAWAL
    }

    public record Bank(BigDecimal balance, long interestWindowStart, long lastInterestAt) {
        public Bank {
            balance = balance == null ? BigDecimal.ZERO : balance.max(BigDecimal.ZERO);
            interestWindowStart = Math.max(0, interestWindowStart);
            lastInterestAt = Math.max(0, lastInterestAt);
        }
    }

    public record Transaction(
            TransactionType type,
            BigDecimal amount,
            BigDecimal balanceBefore,
            BigDecimal interestPercent,
            String actor,
            long timestamp) {
        public Transaction {
            amount = amount == null ? BigDecimal.ZERO : amount;
            balanceBefore = balanceBefore == null ? BigDecimal.ZERO : balanceBefore;
            interestPercent = interestPercent == null ? BigDecimal.ZERO : interestPercent;
            actor = actor == null ? "" : actor;
            timestamp = Math.max(0, timestamp);
        }
    }

    public record InterestResult(Bank bank, BigDecimal accrued, long cycles) {
    }

    private final File file;
    private final Map<Long, Bank> banks = new LinkedHashMap<>();
    private final Map<Long, List<Transaction>> transactions = new LinkedHashMap<>();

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

    public synchronized List<Transaction> transactions(long islandIndex) {
        List<Transaction> history = transactions.getOrDefault(islandIndex, List.of());
        List<Transaction> newestFirst = new ArrayList<>(history);
        java.util.Collections.reverse(newestFirst);
        newestFirst.sort(Comparator.comparingLong(Transaction::timestamp).reversed());
        return List.copyOf(newestFirst);
    }

    public synchronized void deposit(long islandIndex, BigDecimal amount, long now) throws IOException {
        deposit(islandIndex, amount, now, "");
    }

    public synchronized void deposit(long islandIndex, BigDecimal amount, long now, String actor) throws IOException {
        requirePositive(amount);
        Bank previous = bank(islandIndex, now);
        long windowStart = previous.balance().signum() == 0 ? now : previous.interestWindowStart();
        long lastInterestAt = previous.balance().signum() == 0 ? now : previous.lastInterestAt();
        saveUpdated(islandIndex, previous,
                new Bank(previous.balance().add(amount), windowStart, lastInterestAt),
                new Transaction(TransactionType.DEPOSIT, amount, previous.balance(), BigDecimal.ZERO, actor, now));
    }

    public synchronized boolean withdraw(long islandIndex, BigDecimal amount, long now) throws IOException {
        return withdraw(islandIndex, amount, now, "");
    }

    public synchronized boolean withdraw(long islandIndex, BigDecimal amount, long now, String actor) throws IOException {
        requirePositive(amount);
        Bank previous = bank(islandIndex, now);
        if (previous.balance().compareTo(amount) < 0) {
            return false;
        }
        saveUpdated(islandIndex, previous,
                new Bank(previous.balance().subtract(amount), previous.interestWindowStart(), previous.lastInterestAt()),
                new Transaction(TransactionType.WITHDRAWAL, amount, previous.balance(), BigDecimal.ZERO, actor, now));
        return true;
    }

    /** Restores a withdrawal if the wallet credit failed and removes its history entry. */
    public synchronized void rollbackWithdrawal(
            long islandIndex, BigDecimal amount, long transactionTimestamp, String actor) throws IOException {
        Bank previous = bank(islandIndex, System.currentTimeMillis());
        List<Transaction> oldHistory = transactions.get(islandIndex);
        List<Transaction> updatedHistory = new ArrayList<>(oldHistory == null ? List.of() : oldHistory);
        for (int index = updatedHistory.size() - 1; index >= 0; index--) {
            Transaction transaction = updatedHistory.get(index);
            if (transaction.type() == TransactionType.WITHDRAWAL
                    && transaction.amount().compareTo(amount) == 0
                    && transaction.timestamp() == transactionTimestamp
                    && transaction.actor().equals(actor)) {
                updatedHistory.remove(index);
                break;
            }
        }
        banks.put(islandIndex, new Bank(
                previous.balance().add(amount), previous.interestWindowStart(), previous.lastInterestAt()));
        if (updatedHistory.isEmpty()) {
            transactions.remove(islandIndex);
        } else {
            transactions.put(islandIndex, updatedHistory);
        }
        try {
            save();
        } catch (IOException exception) {
            banks.put(islandIndex, previous);
            if (oldHistory == null) {
                transactions.remove(islandIndex);
            } else {
                transactions.put(islandIndex, oldHistory);
            }
            throw exception;
        }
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
        List<Transaction> earnedTransactions = new ArrayList<>();
        for (long cycle = 0; cycle < cycles; cycle++) {
            BigDecimal earned = IslandBankMath.interest(updatedBalance, percent);
            if (earned.signum() > 0) {
                long timestamp = previous.interestWindowStart() + (cycle + 1) * cycleMillis;
                earnedTransactions.add(new Transaction(
                        TransactionType.INTEREST, earned, updatedBalance, percent, "", timestamp));
            }
            updatedBalance = updatedBalance.add(earned);
            accrued = accrued.add(earned);
        }
        long lastInterestAt = previous.interestWindowStart() + cycles * cycleMillis;
        Bank updated = new Bank(updatedBalance, lastInterestAt, lastInterestAt);
        saveUpdated(islandIndex, previous, updated, earnedTransactions);
        return new InterestResult(updated, accrued, cycles);
    }

    public synchronized void flush() throws IOException {
        save();
    }

    private void saveUpdated(long islandIndex, Bank previous, Bank updated, Transaction transaction) throws IOException {
        saveUpdated(islandIndex, previous, updated, transaction == null ? List.of() : List.of(transaction));
    }

    private void saveUpdated(
            long islandIndex, Bank previous, Bank updated, List<Transaction> addedTransactions) throws IOException {
        List<Transaction> oldHistory = transactions.get(islandIndex);
        banks.put(islandIndex, updated);
        if (!addedTransactions.isEmpty()) {
            List<Transaction> updatedHistory = new ArrayList<>(oldHistory == null ? List.of() : oldHistory);
            updatedHistory.addAll(addedTransactions);
            transactions.put(islandIndex, updatedHistory);
        }
        try {
            save();
        } catch (IOException exception) {
            banks.put(islandIndex, previous);
            if (oldHistory == null) {
                transactions.remove(islandIndex);
            } else {
                transactions.put(islandIndex, oldHistory);
            }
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
            List<Map<String, Object>> savedTransactions = transactions.getOrDefault(entry.getKey(), List.of()).stream()
                    .map(transaction -> {
                        Map<String, Object> values = new LinkedHashMap<>();
                        values.put("type", transaction.type().name());
                        values.put("amount", transaction.amount().toPlainString());
                        values.put("balance-before", transaction.balanceBefore().toPlainString());
                        values.put("interest-percent", transaction.interestPercent().toPlainString());
                        values.put("actor", transaction.actor());
                        values.put("timestamp", transaction.timestamp());
                        return values;
                    })
                    .toList();
            yaml.set(path + ".transactions", savedTransactions);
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
                List<Transaction> history = new ArrayList<>();
                for (Map<?, ?> saved : bank.getMapList("transactions")) {
                    Transaction transaction = transaction(saved);
                    if (transaction != null) {
                        history.add(transaction);
                    }
                }
                if (!history.isEmpty()) {
                    transactions.put(index, history);
                }
            } catch (IllegalArgumentException ignored) {
                // Ignore obsolete owner-keyed or malformed entries instead of failing plugin startup.
            }
        }
    }

    private Transaction transaction(Map<?, ?> saved) {
        try {
            TransactionType type = TransactionType.valueOf(String.valueOf(saved.get("type")));
            Object rawInterest = saved.containsKey("interest-percent") ? saved.get("interest-percent") : "0";
            Object rawActor = saved.containsKey("actor") ? saved.get("actor") : "";
            return new Transaction(
                    type,
                    new BigDecimal(String.valueOf(saved.get("amount"))),
                    new BigDecimal(String.valueOf(saved.get("balance-before"))),
                    new BigDecimal(String.valueOf(rawInterest)),
                    String.valueOf(rawActor),
                    Long.parseLong(String.valueOf(saved.get("timestamp"))));
        } catch (IllegalArgumentException | NullPointerException exception) {
            return null;
        }
    }

    private void requirePositive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Bank transfers must be greater than zero.");
        }
    }
}
