package com.corebound.thecore.economy;

import com.corebound.thecore.config.ConfigFiles;
import com.corebound.thecore.message.Messages;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class EconomyService implements Listener {
    public record ShopItem(String id, String section, Material material, int slot, String displayName,
            List<String> lore, BigDecimal basePrice, int stackSize, long sales) { }
    public record ShopSection(String id, String displayName, List<String> lore, Material material, int slot) { }

    private static final long DECAY_INTERVAL_TICKS = 20L * 60L * 5L;
    private static final double DECAY_HOURS = 5.0 / 60.0;

    private final JavaPlugin plugin;
    private final EconomyRepository repository;
    private final File shopFolder;
    private final File economyFile;
    private final Messages messages;
    private BigDecimal startingBalance;
    private YamlConfiguration economyConfig;
    private YamlConfiguration sections;
    private YamlConfiguration layout;
    private Map<String, ShopItem> items = Map.of();
    private List<ShopSection> shopSections = List.of();
    private BukkitTask decayTask;

    public EconomyService(JavaPlugin plugin, EconomyRepository repository, Messages messages) throws IOException {
        this.plugin = plugin;
        this.repository = repository;
        this.messages = messages;
        shopFolder = new File(plugin.getDataFolder(), "shop");
        economyFile = new File(plugin.getDataFolder(), "economy/config.yml");
        reload();
    }

    public synchronized void reload() throws IOException {
        economyConfig = ConfigFiles.load(economyFile, plugin.getResource("economy/config.yml"));
        startingBalance = money(economyConfig.getString("starting-balance", "1000.00"));
        sections = ConfigFiles.load(new File(shopFolder, "sections.yml"));
        layout = ConfigFiles.load(new File(shopFolder, "layout.yml"));
        messages.localize(sections);
        messages.localize(layout);
        List<ShopSection> loadedSections = new ArrayList<>();
        Map<String, ShopItem> loadedItems = new java.util.LinkedHashMap<>();
        ConfigurationSection sectionData = sections.getConfigurationSection("sections");
        if (sectionData != null) {
            for (String id : sectionData.getKeys(false)) {
                ConfigurationSection config = sectionData.getConfigurationSection(id);
                if (config == null) continue;
                Material icon = material(config.getString("material", "CHEST"));
                loadedSections.add(new ShopSection(id, config.getString("display-name", id),
                        config.getStringList("lore"), icon, config.getInt("slot", 0)));
                File itemFile = new File(shopFolder, "items/" + id + ".yml");
                if (!itemFile.isFile()) continue;
                YamlConfiguration itemConfig = ConfigFiles.load(itemFile);
                messages.localize(itemConfig);
                ConfigurationSection itemSection = itemConfig.getConfigurationSection("items");
                if (itemSection == null) continue;
                for (String itemId : itemSection.getKeys(false)) {
                    ConfigurationSection item = itemSection.getConfigurationSection(itemId);
                    if (item == null || !item.getBoolean("enabled", true)) continue;
                    String key = id + "." + itemId;
                    Material material = material(item.getString("material", "STONE"));
                    loadedItems.put(key, new ShopItem(key, id, material, item.getInt("slot", 0),
                            item.getString("display-name", ""), item.getStringList("lore"),
                            money(item.getString("price", "1.00")),
                            Math.max(1, Math.min(item.getInt("stack-size", 64), material.getMaxStackSize())),
                            Math.max(0, item.getLong("sales", 0))));
                }
            }
        }
        items = Map.copyOf(loadedItems);
        shopSections = List.copyOf(loadedSections);
        Map<String, BigDecimal> prices = new java.util.LinkedHashMap<>();
        for (ShopItem item : items.values()) {
            repository.seedSales(item.id(), item.sales());
            DynamicPriceMath.TradePrices quotes = tradePrices(item);
            prices.put(item.id(), quotes.buyMarket());
        }
        repository.savePrices(prices);
        scheduleDecay();
    }

    public BigDecimal startingBalance() { return startingBalance; }
    public BigDecimal balance(UUID id) throws IOException { return repository.balance(id, startingBalance); }
    public BigDecimal balanceIfPresent(UUID id) { return repository.balanceIfPresent(id); }
    public BigDecimal totalBalance() { return repository.totalBalance(); }
    public EconomyRepository repository() { return repository; }
    public List<ShopSection> sections() { return shopSections; }
    public Map<String, ShopItem> items() { return items; }
    public ShopItem item(String id) { return items.get(id); }
    public YamlConfiguration sectionConfig() { return sections; }
    public YamlConfiguration layoutConfig() { return layout; }

    /** Returns the player-buy market midpoint for compatibility with callers expecting one price. */
    public synchronized BigDecimal price(ShopItem item) {
        return DynamicPriceMath.buyMarketPrice(item.basePrice(), repository.purchases(item.id()),
                economyConfig.getDouble("dynamic.purchase-step", 0.002), minimumMultiplier(), maximumMultiplier());
    }

    public synchronized DynamicPriceMath.TradePrices tradePrices(ShopItem item) {
        return DynamicPriceMath.tradePrices(item.basePrice(), repository.purchases(item.id()),
                repository.sales(item.id()), economyConfig.getDouble("dynamic.purchase-step", 0.002),
                minimumMultiplier(), maximumMultiplier(), tradeSpread());
    }

    public synchronized double minimumMultiplier() {
        return economyConfig.getDouble("dynamic.minimum-multiplier", 0.5);
    }

    public synchronized double maximumMultiplier() {
        return economyConfig.getDouble("dynamic.maximum-multiplier", 3.0);
    }

    public synchronized double tradeSpread() {
        return economyConfig.getDouble("dynamic.trade-spread", 0.75);
    }

    public synchronized BigDecimal totalPrice(ShopItem item, int amount) {
        return totalBuyPrice(item, amount);
    }

    public synchronized BigDecimal totalBuyPrice(ShopItem item, int amount) {
        return tradePrices(item).buy().multiply(BigDecimal.valueOf(amount)).setScale(2, RoundingMode.HALF_UP);
    }

    public synchronized BigDecimal totalSellPrice(ShopItem item, int amount) {
        if (!canSell(item)) throw new IllegalArgumentException("Food items cannot be sold.");
        return tradePrices(item).sell().multiply(BigDecimal.valueOf(amount)).setScale(2, RoundingMode.HALF_UP);
    }

    static boolean canSell(ShopItem item) {
        return !"food".equals(item.section());
    }

    public synchronized boolean purchase(UUID player, ShopItem item, int amount) throws IOException {
        if (amount < 1 || amount > 64 * 9) throw new IllegalArgumentException("Invalid purchase quantity.");
        DynamicPriceMath.TradePrices prices = tradePrices(item);
        BigDecimal total = prices.buy().multiply(BigDecimal.valueOf(amount)).setScale(2, RoundingMode.HALF_UP);
        return repository.purchase(player, total, startingBalance, item.id(), prices.buyMarket(), amount);
    }

    public synchronized boolean sell(UUID player, ShopItem item, int amount) throws IOException {
        if (!canSell(item)) throw new IllegalArgumentException("Food items cannot be sold.");
        if (amount < 1) throw new IllegalArgumentException("Invalid sale quantity.");
        DynamicPriceMath.TradePrices prices = tradePrices(item);
        BigDecimal total = prices.sell().multiply(BigDecimal.valueOf(amount)).setScale(2, RoundingMode.HALF_UP);
        if (total.signum() <= 0) return false;
        return repository.sell(player, total, startingBalance, item.id(), prices.buyMarket(), amount);
    }

    public void flush() throws IOException { repository.flush(); }

    private synchronized void scheduleDecay() {
        if (decayTask != null) {
            decayTask.cancel();
            decayTask = null;
        }
        double perHour = economyConfig.getDouble("dynamic.decay-per-hour", 0.05);
        if (perHour <= 0 || perHour >= 1 || !plugin.isEnabled()) {
            return;
        }
        double factor = Math.pow(1.0 - perHour, DECAY_HOURS);
        decayTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            try {
                repository.decayPurchases(factor);
            } catch (IOException exception) {
                plugin.getLogger().warning("Could not persist shop purchase decay: " + exception.getMessage());
            }
            try {
                repository.decaySales(factor);
            } catch (IOException exception) {
                plugin.getLogger().warning("Could not persist shop sales decay: " + exception.getMessage());
            }
        }, DECAY_INTERVAL_TICKS, DECAY_INTERVAL_TICKS);
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        try {
            balance(player.getUniqueId());
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not initialize balance for " + player.getUniqueId() + ": "
                    + exception.getMessage());
        }
    }

    private static Material material(String name) {
        Material material = Material.matchMaterial(name);
        if (material == null || !material.isItem()) throw new IllegalArgumentException("Invalid shop material: " + name);
        return material;
    }

    private static BigDecimal money(String amount) {
        BigDecimal value = new BigDecimal(amount).setScale(2, RoundingMode.HALF_UP);
        if (value.signum() < 0) throw new IllegalArgumentException("Economy amounts cannot be negative.");
        return value;
    }
}
