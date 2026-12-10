package com.corebound.thecore.incremental;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/** Persists sacrifice demand independently for every island and material. */
public final class SacrificePriceRepository {
    private static final double MIN_RECORDED_SALES = 0.000001;

    private final File file;
    private final Map<Long, Map<Material, Double>> salesByIsland = new HashMap<>();
    private final Map<Long, Map<Material, Long>> lastSalesByIsland = new HashMap<>();

    public SacrificePriceRepository(File file) {
        this.file = file;
        load();
    }

    public synchronized double sales(long islandIndex, Material material) {
        return salesByIsland.getOrDefault(islandIndex, Map.of()).getOrDefault(material, 0.0);
    }

    public synchronized long lastSaleMillis(long islandIndex, Material material) {
        return lastSalesByIsland.getOrDefault(islandIndex, Map.of()).getOrDefault(material, 0L);
    }

    public synchronized void recordSale(long islandIndex, Map<Material, Integer> amounts) throws IOException {
        if (islandIndex < 0 || amounts.isEmpty()) {
            if (islandIndex < 0) {
                throw new IllegalArgumentException("Island index must not be negative.");
            }
            return;
        }
        Map<Material, Double> previous = new HashMap<>(salesByIsland.getOrDefault(islandIndex, Map.of()));
        Map<Material, Long> previousLastSales = new HashMap<>(lastSalesByIsland.getOrDefault(islandIndex, Map.of()));
        Map<Material, Double> updated = new HashMap<>(previous);
        Map<Material, Long> updatedLastSales = new HashMap<>(previousLastSales);
        long saleTime = System.currentTimeMillis();
        amounts.forEach((material, amount) -> {
            if (material == null || amount == null || amount <= 0) {
                throw new IllegalArgumentException("Sacrifice sale amounts must be positive.");
            }
            updated.merge(material, amount.doubleValue(), Double::sum);
            updatedLastSales.put(material, saleTime);
        });
        salesByIsland.put(islandIndex, updated);
        lastSalesByIsland.put(islandIndex, updatedLastSales);
        try {
            save();
        } catch (IOException | RuntimeException exception) {
            if (previous.isEmpty()) {
                salesByIsland.remove(islandIndex);
            } else {
                salesByIsland.put(islandIndex, previous);
            }
            if (previousLastSales.isEmpty()) {
                lastSalesByIsland.remove(islandIndex);
            } else {
                lastSalesByIsland.put(islandIndex, previousLastSales);
            }
            throw exception;
        }
    }

    /** Lets island prices recover by reducing recent demand over time. */
    public synchronized void decaySales(double factor) throws IOException {
        if (!Double.isFinite(factor) || factor <= 0 || factor >= 1 || salesByIsland.isEmpty()) {
            return;
        }
        Map<Long, Map<Material, Double>> previous = copySales();
        salesByIsland.values().forEach(sales -> sales.replaceAll((material, amount) -> {
            double decayed = amount * factor;
            return decayed < MIN_RECORDED_SALES ? 0.0 : decayed;
        }));
        salesByIsland.values().forEach(sales -> sales.entrySet().removeIf(entry -> entry.getValue() == 0.0));
        salesByIsland.entrySet().removeIf(entry -> entry.getValue().isEmpty());
        try {
            save();
        } catch (IOException exception) {
            salesByIsland.clear();
            salesByIsland.putAll(previous);
            throw exception;
        }
    }

    public synchronized void flush() throws IOException {
        save();
    }

    private Map<Long, Map<Material, Double>> copySales() {
        Map<Long, Map<Material, Double>> copy = new HashMap<>();
        salesByIsland.forEach((index, sales) -> copy.put(index, new HashMap<>(sales)));
        return copy;
    }

    private void save() throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        salesByIsland.forEach((island, sales) -> sales.forEach((material, amount) ->
                yaml.set("islands." + island + ".items." + material.name(), amount)));
        lastSalesByIsland.forEach((island, lastSales) -> lastSales.forEach((material, timestamp) ->
                yaml.set("islands." + island + ".last-sales." + material.name(), timestamp)));
        Path target = file.toPath();
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "sacrifice-prices-", ".yml.tmp");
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
        ConfigurationSection islands = yaml.getConfigurationSection("islands");
        if (islands == null) {
            return;
        }
        for (String islandKey : islands.getKeys(false)) {
            long islandIndex;
            try {
                islandIndex = Long.parseLong(islandKey);
            } catch (NumberFormatException ignored) {
                continue;
            }
            if (islandIndex < 0) {
                continue;
            }
            ConfigurationSection items = islands.getConfigurationSection(islandKey + ".items");
            if (items != null) {
                Map<Material, Double> sales = new HashMap<>();
                for (String materialName : items.getKeys(false)) {
                    Material material = Material.matchMaterial(materialName);
                    double amount = items.getDouble(materialName, 0);
                    if (material != null && Double.isFinite(amount) && amount > 0) {
                        sales.put(material, amount);
                    }
                }
                if (!sales.isEmpty()) {
                    salesByIsland.put(islandIndex, sales);
                }
            }
            ConfigurationSection lastSales = islands.getConfigurationSection(islandKey + ".last-sales");
            if (lastSales != null) {
                Map<Material, Long> timestamps = new HashMap<>();
                for (String materialName : lastSales.getKeys(false)) {
                    Material material = Material.matchMaterial(materialName);
                    long timestamp = lastSales.getLong(materialName, 0);
                    if (material != null && timestamp > 0) {
                        timestamps.put(material, timestamp);
                    }
                }
                if (!timestamps.isEmpty()) {
                    lastSalesByIsland.put(islandIndex, timestamps);
                }
            }
        }
    }
}
