package com.corebound.thecore.incremental;

import com.corebound.thecore.config.ConfigFiles;
import com.corebound.thecore.format.DisplayNumberFormat;
import com.corebound.thecore.message.Messages;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public final class EssenceService {
    public enum Type {
        ORES,
        VEGETALS,
        HOSTILES,
        ARBOREAL
    }

    public record ItemQuote(Material material, String name, int amount, BigDecimal essence, Type type) {
    }

    public record SacrificeValue(
            Material material, String name, Type type, BigDecimal basePrice, BigDecimal currentPrice,
            double recentSales) {
    }

    public record Quote(
            List<ItemQuote> items, BigDecimal mineral, BigDecimal vegetal, BigDecimal hostile, BigDecimal arboreal) {
        public Quote {
            items = List.copyOf(items);
        }

        public Quote(List<ItemQuote> items, BigDecimal mineral, BigDecimal vegetal, BigDecimal hostile) {
            this(items, mineral, vegetal, hostile, BigDecimal.ZERO);
        }

        public boolean isEmpty() {
            return items.isEmpty();
        }
    }

    private record Value(String name, Type type, BigDecimal amount) {
    }

    private static final long DECAY_INTERVAL_TICKS = 20L * 60L * 5L;
    private static final double DECAY_HOURS = 5.0 / 60.0;

    private final JavaPlugin plugin;
    private final Messages messages;

    private final EssenceRepository repository;
    private final SacrificePriceRepository sacrificePrices;
    private final File valuesFile;
    private Map<Material, Value> values = Map.of();
    private double priceStep = 0.002;
    private double minimumPriceMultiplier = 0.25;
    private double maximumPriceMultiplier = 2.0;
    private double decayPerHour = 0.05;
    private BukkitTask decayTask;

    public EssenceService(
            JavaPlugin plugin,
            Messages messages,
            EssenceRepository repository,
            SacrificePriceRepository sacrificePrices,
            File valuesFile) {
        this.plugin = plugin;
        this.messages = messages;
        this.repository = repository;
        this.sacrificePrices = sacrificePrices;
        this.valuesFile = valuesFile;
        reload();
    }

    public void reload() {
        YamlConfiguration loaded = ConfigFiles.load(valuesFile);
        InputStream defaultsStream = plugin.getResource("values.yml");
        if (defaultsStream == null) {
            throw new IllegalArgumentException("Bundled values.yml is missing.");
        }
        try (InputStreamReader reader = new InputStreamReader(defaultsStream, StandardCharsets.UTF_8)) {
            loaded.setDefaults(YamlConfiguration.loadConfiguration(reader));
            loaded.options().copyDefaults(true);
            loaded.save(valuesFile);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Could not load values.yml defaults.", exception);
        }
        messages.localize(loaded);
        ConfigurationSection items = loaded.getConfigurationSection("items");
        if (items == null) {
            throw new IllegalArgumentException("values.yml items must be configured.");
        }
        Map<Material, Value> configured = new LinkedHashMap<>();
        for (String key : items.getKeys(false)) {
            ConfigurationSection item = items.getConfigurationSection(key);
            if (item == null) {
                throw new IllegalArgumentException("values.yml items." + key + " must be a section.");
            }
            Material material = Material.matchMaterial(item.getString("material", key));
            if (material == null || !material.isItem()) {
                throw new IllegalArgumentException("values.yml items." + key + ".material must be a valid item.");
            }
            Type type;
            try {
                type = Type.valueOf(item.getString("type", "").toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException(
                        "values.yml items." + key + ".type must be ores, vegetals, hostiles, or arboreal.", exception);
            }
            if (type == Type.ARBOREAL && !isArborealMaterial(material)) {
                throw new IllegalArgumentException(
                        "values.yml items." + key + ".material must be a log, stripped log, plank, or stem.");
            }
            BigDecimal amount;
            try {
                Object configuredAmount = item.get("value");
                amount = new BigDecimal(configuredAmount == null ? "" : configuredAmount.toString());
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("values.yml items." + key + ".value must be positive.", exception);
            }
            if (amount.signum() <= 0) {
                throw new IllegalArgumentException("values.yml items." + key + ".value must be positive.");
            }
            String name = item.getString("name");
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("values.yml items." + key + ".name must not be empty.");
            }
            if (configured.put(material, new Value(name, type, amount)) != null) {
                throw new IllegalArgumentException("values.yml contains duplicate material " + material + ".");
            }
        }
        double configuredPriceStep = loaded.getDouble("dynamic.sacrifice-step", 0.002);
        double configuredMinimumMultiplier = loaded.getDouble("dynamic.minimum-multiplier", 0.25);
        double configuredMaximumMultiplier = loaded.getDouble("dynamic.maximum-multiplier", 2.0);
        double configuredDecayPerHour = loaded.getDouble("dynamic.decay-per-hour", 0.05);
        if (!Double.isFinite(configuredPriceStep) || configuredPriceStep < 0
                || !Double.isFinite(configuredMinimumMultiplier)
                || configuredMinimumMultiplier <= 0 || configuredMinimumMultiplier > 1
                || !Double.isFinite(configuredMaximumMultiplier) || configuredMaximumMultiplier < 1
                || !Double.isFinite(configuredDecayPerHour)
                || configuredDecayPerHour < 0 || configuredDecayPerHour >= 1) {
            throw new IllegalArgumentException("Invalid values.yml dynamic sacrifice price settings.");
        }
        values = Collections.unmodifiableMap(new LinkedHashMap<>(configured));
        priceStep = configuredPriceStep;
        minimumPriceMultiplier = configuredMinimumMultiplier;
        maximumPriceMultiplier = configuredMaximumMultiplier;
        decayPerHour = configuredDecayPerHour;
        scheduleDecay();
    }

    private boolean isArborealMaterial(Material material) {
        String name = material.name();
        return name.endsWith("_LOG") || name.endsWith("_STEM") || name.endsWith("_PLANKS")
                || name.equals("BAMBOO_BLOCK") || name.equals("STRIPPED_BAMBOO_BLOCK");
    }

    public Quote quote(Player player, long islandIndex) {
        Map<Material, Integer> counts = new EnumMap<>(Material.class);
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item != null && !item.getType().isAir() && values.containsKey(item.getType())) {
                counts.merge(item.getType(), item.getAmount(), Integer::sum);
            }
        }
        List<ItemQuote> items = new ArrayList<>();
        BigDecimal mineral = BigDecimal.ZERO;
        BigDecimal vegetal = BigDecimal.ZERO;
        BigDecimal hostile = BigDecimal.ZERO;
        BigDecimal arboreal = BigDecimal.ZERO;
        for (Map.Entry<Material, Value> entry : values.entrySet()) {
            int amount = counts.getOrDefault(entry.getKey(), 0);
            if (amount == 0) {
                continue;
            }
            Value value = entry.getValue();
            BigDecimal currentPrice = currentPrice(islandIndex, entry.getKey(), value);
            BigDecimal essence = currentPrice.multiply(BigDecimal.valueOf(amount));
            items.add(new ItemQuote(entry.getKey(), value.name(), amount, essence, value.type()));
            switch (value.type()) {
                case ORES -> mineral = mineral.add(essence);
                case VEGETALS -> vegetal = vegetal.add(essence);
                case HOSTILES -> hostile = hostile.add(essence);
                case ARBOREAL -> arboreal = arboreal.add(essence);
            }
        }
        return new Quote(items, mineral, vegetal, hostile, arboreal);
    }

    /** Returns configured sacrifice materials with the exact island-specific unit price used by sales. */
    public List<SacrificeValue> sacrificeValues(Type type, long islandIndex) {
        List<SacrificeValue> result = new ArrayList<>();
        for (Map.Entry<Material, Value> entry : values.entrySet()) {
            Value value = entry.getValue();
            if (value.type() == type) {
                result.add(new SacrificeValue(entry.getKey(), value.name(), type, value.amount(),
                        currentPrice(islandIndex, entry.getKey(), value),
                        sacrificePrices.sales(islandIndex, entry.getKey())));
            }
        }
        return List.copyOf(result);
    }

    private BigDecimal currentPrice(long islandIndex, Material material, Value value) {
        long lastSaleMillis = sacrificePrices.lastSaleMillis(islandIndex, material);
        double hoursSinceLastSale = lastSaleMillis == 0 ? 0.0
                : Math.max(0.0, (System.currentTimeMillis() - lastSaleMillis) / 3_600_000.0);
        return SacrificePriceMath.price(
                value.amount(), sacrificePrices.sales(islandIndex, material), priceStep,
                minimumPriceMultiplier, maximumPriceMultiplier, hoursSinceLastSale, lastSaleMillis > 0);
    }

    /** Returns the current island-specific unit price for a configured Vegetal material. */
    public java.util.Optional<BigDecimal> vegetalUnitPrice(Material material, long islandIndex) {
        Value value = values.get(material);
        return value == null || value.type() != Type.VEGETALS
                ? java.util.Optional.empty()
                : java.util.Optional.of(currentPrice(islandIndex, material, value));
    }

    public boolean sell(Player player, long islandIndex) {
        Quote quote = quote(player, islandIndex);
        if (quote.isEmpty()) {
            messages.send(player, "essence-no-items");
            return false;
        }
        try {
            repository.deposit(
                    player.getUniqueId(), quote.mineral(), quote.vegetal(), quote.hostile(), quote.arboreal());
        } catch (IOException exception) {
            plugin.getLogger().log(
                    Level.SEVERE, "Could not save essence sale for " + player.getUniqueId() + ".", exception);
            messages.send(player, "essence-sale-failed");
            return false;
        }
        Map<Material, Integer> soldAmounts = new EnumMap<>(Material.class);
        quote.items().forEach(item -> soldAmounts.put(item.material(), item.amount()));
        try {
            sacrificePrices.recordSale(islandIndex, soldAmounts);
        } catch (IOException | RuntimeException exception) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not persist sacrifice demand for island " + islandIndex + ".", exception);
        }
        int storageSize = player.getInventory().getStorageContents().length;
        for (int slot = 0; slot < storageSize; slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            if (item != null && values.containsKey(item.getType())) {
                player.getInventory().setItem(slot, null);
            }
        }
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.2f);
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.5f);
        List<String> rewards = new ArrayList<>();
        addSaleReward(rewards, quote.mineral(), "essence-sale-mineral-reward", "essence.mineral-name");
        addSaleReward(rewards, quote.vegetal(), "essence-sale-vegetal-reward", "essence.vegetal-name");
        addSaleReward(rewards, quote.hostile(), "essence-sale-hostile-reward", "essence.hostile-name");
        addSaleReward(rewards, quote.arboreal(), "essence-sale-arboreal-reward", "essence.arboreal-name");
        StringBuilder rewardText = new StringBuilder();
        for (int index = 0; index < rewards.size(); index++) {
            if (index > 0) {
                rewardText.append(messages.legacy(index == rewards.size() - 1
                        ? "essence-sale-reward-last-separator"
                        : "essence-sale-reward-separator"));
            }
            rewardText.append(rewards.get(index));
        }
        messages.send(player, "essence-sale-success-dynamic", Map.of("rewards", rewardText.toString()));
        return true;
    }

    private void addSaleReward(List<String> rewards, BigDecimal amount, String messageKey, String nameKey) {
        if (amount.signum() > 0) {
            rewards.add(messages.formatText(messageKey, Map.of(
                    "value", format(amount),
                    "name", messages.legacy(nameKey))));
        }
    }

    private synchronized void scheduleDecay() {
        if (decayTask != null) {
            decayTask.cancel();
            decayTask = null;
        }
        if (decayPerHour <= 0 || !plugin.isEnabled()) {
            return;
        }
        double factor = Math.pow(1.0 - decayPerHour, DECAY_HOURS);
        decayTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            try {
                sacrificePrices.decaySales(factor);
            } catch (IOException exception) {
                plugin.getLogger().warning("Could not persist sacrifice price recovery: " + exception.getMessage());
            }
        }, DECAY_INTERVAL_TICKS, DECAY_INTERVAL_TICKS);
    }

    public EssenceRepository.Balance balance(UUID playerId) {
        return repository.balance(playerId);
    }

    public boolean spend(UUID playerId, BigDecimal mineral, BigDecimal vegetal) throws IOException {
        return repository.withdraw(playerId, mineral, vegetal);
    }

    public boolean spend(
            UUID playerId, BigDecimal mineral, BigDecimal vegetal, BigDecimal hostile) throws IOException {
        return repository.withdraw(playerId, mineral, vegetal, hostile);
    }

    public boolean spend(
            UUID playerId, BigDecimal mineral, BigDecimal vegetal, BigDecimal hostile, BigDecimal arboreal)
            throws IOException {
        return repository.withdraw(playerId, mineral, vegetal, hostile, arboreal);
    }

    public void deposit(UUID playerId, BigDecimal mineral, BigDecimal vegetal) throws IOException {
        repository.deposit(playerId, mineral, vegetal);
    }

    public void deposit(
            UUID playerId, BigDecimal mineral, BigDecimal vegetal, BigDecimal hostile, BigDecimal arboreal)
            throws IOException {
        repository.deposit(playerId, mineral, vegetal, hostile, arboreal);
    }

    public String format(BigDecimal value) {
        return DisplayNumberFormat.format(value);
    }

    public void flush() throws IOException {
        if (decayTask != null) {
            decayTask.cancel();
            decayTask = null;
        }
        repository.flush();
        sacrificePrices.flush();
    }
}
