package com.corebound.thecore.economy;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public final class EconomyRepository {
    private final File file;
    private final Map<UUID, BigDecimal> balances = new HashMap<>();
    private final Map<String, Long> purchases = new HashMap<>();
    private final Map<String, Long> sales = new HashMap<>();
    private final Map<String, BigDecimal> savedPrices = new HashMap<>();

    public EconomyRepository(File file) {
        this.file = file;
        load();
    }

    public synchronized BigDecimal balance(UUID playerId, BigDecimal startingBalance) throws IOException {
        BigDecimal value = balances.get(playerId);
        if (value != null) return value;
        BigDecimal initial = money(startingBalance);
        balances.put(playerId, initial);
        try {
            save();
        } catch (IOException exception) {
            balances.remove(playerId);
            throw exception;
        }
        return initial;
    }

    public synchronized BigDecimal balanceIfPresent(UUID playerId) {
        return balances.get(playerId);
    }

    public synchronized BigDecimal totalBalance() {
        return balances.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public synchronized int accountCount() {
        return balances.size();
    }

    public synchronized boolean transfer(UUID from, UUID to, BigDecimal amount, BigDecimal startingBalance)
            throws IOException {
        amount = positiveMoney(amount);
        BigDecimal source = balance(from, startingBalance);
        BigDecimal destination = balance(to, startingBalance);
        if (source.compareTo(amount) < 0) return false;
        balances.put(from, source.subtract(amount));
        balances.put(to, destination.add(amount));
        try {
            save();
        } catch (IOException exception) {
            balances.put(from, source);
            balances.put(to, destination);
            throw exception;
        }
        return true;
    }

    public synchronized void change(UUID playerId, BigDecimal amount, Change change, BigDecimal startingBalance)
            throws IOException {
        BigDecimal previous = balance(playerId, startingBalance);
        BigDecimal value = money(amount);
        if (value.signum() < 0 || (change != Change.SET && value.signum() == 0)) {
            throw new IllegalArgumentException("Amount must be positive (or zero when setting a balance).");
        }
        BigDecimal updated = switch (change) {
            case GIVE -> previous.add(value);
            case TAKE -> previous.subtract(value);
            case REMOVE -> BigDecimal.ZERO;
            case SET -> value;
        };
        if (updated.signum() < 0) throw new IllegalArgumentException("Balance cannot be negative.");
        balances.put(playerId, money(updated));
        try {
            save();
        } catch (IOException exception) {
            balances.put(playerId, previous);
            throw exception;
        }
    }

    public synchronized boolean purchase(UUID playerId, BigDecimal cost, BigDecimal startingBalance,
            String itemId, BigDecimal currentPrice, int quantity) throws IOException {
        BigDecimal current = balance(playerId, startingBalance);
        BigDecimal normalizedCost = positiveMoney(cost);
        if (current.compareTo(normalizedCost) < 0) return false;
        if (quantity < 1) throw new IllegalArgumentException("Purchase quantity must be positive.");
        long previousPurchases = purchases.getOrDefault(itemId, 0L);
        long updatedPurchases = Math.addExact(previousPurchases, quantity);
        BigDecimal previousPrice = savedPrices.get(itemId);
        balances.put(playerId, current.subtract(normalizedCost));
        purchases.put(itemId, updatedPurchases);
        savedPrices.put(itemId, money(currentPrice));
        try {
            save();
        } catch (IOException | RuntimeException exception) {
            balances.put(playerId, current);
            if (previousPurchases == 0) purchases.remove(itemId);
            else purchases.put(itemId, previousPurchases);
            if (previousPrice == null) savedPrices.remove(itemId);
            else savedPrices.put(itemId, previousPrice);
            throw exception;
        }
        return true;
    }

    public synchronized boolean sell(UUID playerId, BigDecimal proceeds, BigDecimal startingBalance,
            String itemId, BigDecimal currentPrice, int quantity) throws IOException {
        BigDecimal current = balance(playerId, startingBalance);
        BigDecimal normalizedProceeds = positiveMoney(proceeds);
        if (quantity < 1) throw new IllegalArgumentException("Sale quantity must be positive.");
        long previousSales = sales.getOrDefault(itemId, 0L);
        long updatedSales = Math.addExact(previousSales, quantity);
        BigDecimal previousPrice = savedPrices.get(itemId);
        balances.put(playerId, current.add(normalizedProceeds));
        sales.put(itemId, updatedSales);
        savedPrices.put(itemId, money(currentPrice));
        try {
            save();
        } catch (IOException | RuntimeException exception) {
            balances.put(playerId, current);
            if (previousSales == 0) sales.remove(itemId);
            else sales.put(itemId, previousSales);
            if (previousPrice == null) savedPrices.remove(itemId);
            else savedPrices.put(itemId, previousPrice);
            throw exception;
        }
        return true;
    }

    public synchronized long purchases(String itemId) { return purchases.getOrDefault(itemId, 0L); }
    public synchronized long sales(String itemId) { return sales.getOrDefault(itemId, 0L); }

    /** Seeds legacy catalog sales once so the imported supply also decays normally. */
    public synchronized void seedSales(String itemId, long initialSales) throws IOException {
        if (initialSales <= 0 || sales.containsKey(itemId)) return;
        sales.put(itemId, initialSales);
        try {
            save();
        } catch (IOException | RuntimeException exception) {
            sales.remove(itemId);
            throw exception;
        }
    }

    /** Persists all dynamic prices in a single write. */
    public synchronized void savePrices(Map<String, BigDecimal> prices) throws IOException {
        Map<String, BigDecimal> previous = new HashMap<>(savedPrices);
        prices.forEach((id, price) -> savedPrices.put(id, money(price)));
        try {
            save();
        } catch (IOException exception) {
            savedPrices.clear();
            savedPrices.putAll(previous);
            throw exception;
        }
    }

    /** Reduces accumulated demand so the player-buy quote can recover over time. */
    public synchronized void decayPurchases(double factor) throws IOException {
        decay(purchases, factor);
    }

    /** Reduces accumulated supply so the player-sell quote can recover over time. */
    public synchronized void decaySales(double factor) throws IOException {
        decay(sales, factor);
    }

    private void decay(Map<String, Long> history, double factor) throws IOException {
        if (!Double.isFinite(factor) || factor <= 0 || factor >= 1 || history.isEmpty()) return;
        Map<String, Long> previous = new HashMap<>(history);
        history.replaceAll((id, amount) -> Math.max(0L, (long) Math.floor(amount * factor)));
        try {
            save();
        } catch (IOException | RuntimeException exception) {
            history.clear();
            history.putAll(previous);
            throw exception;
        }
    }

    public synchronized void savePrice(String itemId, BigDecimal price) throws IOException {
        BigDecimal previous = savedPrices.put(itemId, money(price));
        try {
            save();
        } catch (IOException exception) {
            if (previous == null) savedPrices.remove(itemId);
            else savedPrices.put(itemId, previous);
            throw exception;
        }
    }

    public synchronized BigDecimal savedPrice(String itemId) { return savedPrices.get(itemId); }

    public synchronized void flush() throws IOException { save(); }

    private static BigDecimal money(BigDecimal amount) {
        if (amount == null) throw new IllegalArgumentException("Amount is required.");
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal positiveMoney(BigDecimal amount) {
        BigDecimal value = money(amount);
        if (value.signum() <= 0) throw new IllegalArgumentException("Amount must be positive.");
        return value;
    }

    private void save() throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, BigDecimal> entry : balances.entrySet()) {
            yaml.set("balances." + entry.getKey(), entry.getValue().toPlainString());
        }
        for (String id : purchases.keySet()) {
            String path = "shop-items." + encode(id);
            yaml.set(path + ".id", id);
            yaml.set(path + ".purchases", purchases.get(id));
            yaml.set(path + ".last-price", savedPrices.getOrDefault(id, BigDecimal.ZERO).toPlainString());
        }
        for (String id : sales.keySet()) {
            String path = "shop-items." + encode(id);
            yaml.set(path + ".id", id);
            yaml.set(path + ".sales", sales.get(id));
        }
        for (String id : savedPrices.keySet()) {
            String path = "shop-items." + encode(id);
            yaml.set(path + ".id", id);
            yaml.set(path + ".last-price", savedPrices.get(id).toPlainString());
        }
        Path target = file.toPath();
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "economies-", ".yml.tmp");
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
        if (!file.isFile()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection balanceSection = yaml.getConfigurationSection("balances");
        if (balanceSection != null) {
            for (String id : balanceSection.getKeys(false)) {
                try {
                    BigDecimal balance = money(new BigDecimal(balanceSection.getString(id, "0")));
                    if (balance.signum() >= 0) balances.put(UUID.fromString(id), balance);
                } catch (IllegalArgumentException ignored) { }
            }
        }
        ConfigurationSection shopSection = yaml.getConfigurationSection("shop-items");
        if (shopSection != null) {
            for (String encoded : shopSection.getKeys(false)) {
                ConfigurationSection item = shopSection.getConfigurationSection(encoded);
                if (item == null) continue;
                String id = item.getString("id");
                if (id == null) continue;
                purchases.put(id, Math.max(0, item.getLong("purchases", 0)));
                if (item.contains("sales")) sales.put(id, Math.max(0, item.getLong("sales", 0)));
                try { savedPrices.put(id, money(new BigDecimal(item.getString("last-price", "0")))); }
                catch (IllegalArgumentException ignored) { }
            }
        }
    }

    private static String encode(String id) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(id.getBytes(StandardCharsets.UTF_8));
    }

    public enum Change { GIVE, TAKE, SET, REMOVE }
}
