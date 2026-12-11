package com.corebound.thecore.incremental;

import com.corebound.thecore.config.ConfigFiles;
import com.corebound.thecore.message.Messages;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Armor mastery UI and vanilla-enchantment handling for helmet, chestplate, leggings and boots. */
public final class ArmorMasteryService implements Listener {
    private enum ArmorPiece {
        HELMET("helmet", "_HELMET"),
        CHESTPLATE("chestplate", "_CHESTPLATE"),
        LEGGINGS("leggings", "_LEGGINGS"),
        BOOTS("boots", "_BOOTS");

        private final String fileName;
        private final String materialSuffix;

        ArmorPiece(String fileName, String materialSuffix) {
            this.fileName = fileName;
            this.materialSuffix = materialSuffix;
        }

        private static ArmorPiece of(ItemStack armor) {
            if (armor == null) {
                return null;
            }
            String material = armor.getType().name();
            for (ArmorPiece piece : values()) {
                if (material.endsWith(piece.materialSuffix)) {
                    return piece;
                }
            }
            return null;
        }
    }

    private static final class Holder implements InventoryHolder {
        private final ArmorPiece piece;
        private final int hotbarSlot;
        private Inventory inventory;

        private Holder(ArmorPiece piece, int hotbarSlot) {
            this.piece = piece;
            this.hotbarSlot = hotbarSlot;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final JavaPlugin plugin;
    private final Messages messages;
    private final EssenceService essence;
    private final File configDirectory;
    private final Map<ArmorPiece, YamlConfiguration> configs = new java.util.EnumMap<>(ArmorPiece.class);
    private final NamespacedKey[] levelKeys = new NamespacedKey[ArmorUpgrade.values().length];
    private final NamespacedKey loreSizeKey;

    public ArmorMasteryService(JavaPlugin plugin, Messages messages, EssenceService essence, File configDirectory) {
        this.plugin = plugin;
        this.messages = messages;
        this.essence = essence;
        this.configDirectory = configDirectory;
        for (ArmorUpgrade upgrade : ArmorUpgrade.values()) {
            levelKeys[upgrade.ordinal()] = new NamespacedKey(plugin, "armor_" + upgrade.path().replace('-', '_'));
        }
        loreSizeKey = new NamespacedKey(plugin, "armor_lore_size");
        reload();
    }

    public void reload() {
        Map<ArmorPiece, YamlConfiguration> loadedConfigs = new java.util.EnumMap<>(ArmorPiece.class);
        for (ArmorPiece piece : ArmorPiece.values()) {
            File configFile = new File(configDirectory, piece.fileName + ".yml");
            YamlConfiguration loaded = ConfigFiles.load(configFile);
            String resource = "mastery/armor/" + piece.fileName + ".yml";
            InputStream defaultsStream = plugin.getResource(resource);
            if (defaultsStream == null) {
                throw new IllegalArgumentException("Bundled " + resource + " is missing.");
            }
            try (InputStreamReader reader = new InputStreamReader(defaultsStream, StandardCharsets.UTF_8)) {
                YamlConfiguration defaults = YamlConfiguration.loadConfiguration(reader);
                loaded.setDefaults(defaults);
                loaded.options().copyDefaults(true);
                String costText = loaded.getString("menu.status.cost", "");
                if (costText.contains("%vegetal%") || costText.contains("%arboreal%")) {
                    loaded.set("menu.status.cost", defaults.getString("menu.status.cost"));
                }
                ConfigurationSection items = loaded.getConfigurationSection("items");
                if (items != null) {
                    for (String key : items.getKeys(false)) {
                        ConfigurationSection item = items.getConfigurationSection(key);
                        if (item != null) {
                            item.set("base-vegetal-cost", null);
                            item.set("base-arboreal-cost", null);
                        }
                    }
                }
                loaded.save(configFile);
            } catch (IOException exception) {
                throw new IllegalArgumentException("Could not load " + resource + " defaults.", exception);
            }
            messages.localize(loaded);
            validate(loaded, piece);
            loadedConfigs.put(piece, loaded);
        }
        configs.clear();
        configs.putAll(loadedConfigs);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRightClick(PlayerInteractEvent event) {
        if (event.getHand() == EquipmentSlot.OFF_HAND
                || event.getAction() != Action.RIGHT_CLICK_AIR
                || !isArmor(event.getPlayer().getInventory().getItemInMainHand())) {
            return;
        }
        denyVanillaInteraction(event);
        Player player = event.getPlayer();
        int hotbarSlot = player.getInventory().getHeldItemSlot();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                open(player, hotbarSlot);
            }
        });
    }

    static void denyVanillaInteraction(PlayerInteractEvent event) {
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getView().getTopInventory().getHolder(false) instanceof Holder holder)) {
            return;
        }
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) {
            return;
        }
        YamlConfiguration config = configs.get(holder.piece);
        if (event.getRawSlot() == config.getInt("menu.back-slot")) {
            player.closeInventory();
            return;
        }
        ItemStack armor = player.getInventory().getItem(holder.hotbarSlot);
        if (!isArmor(armor)) {
            player.closeInventory();
            return;
        }
        for (ArmorUpgrade upgrade : ArmorUpgrade.values()) {
            ConfigurationSection item = itemConfig(armor, upgrade);
            if (item != null && ArmorMasteryMath.supports(armor.getType().name(), upgrade)
                    && event.getRawSlot() == item.getInt("slot")) {
                upgrade(player, holder, upgrade);
                open(player, holder.hotbarSlot);
                return;
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Holder) {
            event.setCancelled(true);
        }
    }

    private void open(Player player, int hotbarSlot) {
        ItemStack armor = player.getInventory().getItem(hotbarSlot);
        if (!isArmor(armor)) {
            messages.send(player, "armor-not-held");
            return;
        }
        ArmorPiece piece = ArmorPiece.of(armor);
        YamlConfiguration config = configs.get(piece);
        if (hasActiveUpgrades(armor)) {
            updateArmorLore(armor);
        }
        Holder holder = new Holder(piece, hotbarSlot);
        holder.inventory = Bukkit.createInventory(
                holder, config.getInt("menu.rows") * 9, messages.parseComponent(config.getString("menu.title")));
        fill(holder.inventory, config);
        for (ArmorUpgrade upgrade : ArmorUpgrade.values()) {
            if (ArmorMasteryMath.supports(armor.getType().name(), upgrade)) {
                holder.inventory.setItem(itemConfig(armor, upgrade).getInt("slot"), upgradeItem(armor, upgrade));
            }
        }
        holder.inventory.setItem(config.getInt("menu.back-slot"), backItem(config));
        player.openInventory(holder.inventory);
    }

    private void upgrade(Player player, Holder holder, ArmorUpgrade upgrade) {
        ItemStack armor = player.getInventory().getItem(holder.hotbarSlot);
        if (!isArmor(armor) || !ArmorMasteryMath.supports(armor.getType().name(), upgrade)) {
            player.closeInventory();
            messages.send(player, "armor-not-held");
            return;
        }
        YamlConfiguration config = configuration(armor);
        ConfigurationSection item = itemConfig(armor, upgrade);
        int currentLevel = level(armor, upgrade);
        int maxLevel = ArmorMasteryMath.maxLevel(upgrade);
        if (currentLevel >= maxLevel) {
            messages.send(player, "armor-upgrade-max-level");
            return;
        }
        BigDecimal mineral = cost(item.getDouble("base-mineral-cost"), item.getDouble("cost-multiplier"), currentLevel);
        BigDecimal hostile = cost(item.getDouble("base-hostile-cost"), item.getDouble("cost-multiplier"), currentLevel);
        try {
            if (!essence.spend(player.getUniqueId(), mineral, BigDecimal.ZERO, hostile)) {
                messages.send(player, "armor-upgrade-insufficient-mineral-hostile", Map.of(
                        "mineral", essence.format(mineral), "hostile", essence.format(hostile)));
                return;
            }
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE,
                    "Could not save armor upgrade purchase for " + player.getUniqueId() + ".", exception);
            messages.send(player, "armor-upgrade-save-failed");
            return;
        }

        int nextLevel = currentLevel + 1;
        ItemMeta meta = armor.getItemMeta();
        meta.getPersistentDataContainer().set(levelKeys[upgrade.ordinal()], PersistentDataType.INTEGER, nextLevel);
        meta.addEnchant(upgrade.enchantment(), nextLevel, true);
        armor.setItemMeta(meta);
        updateArmorLore(armor);
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.4f);
        messages.send(player, "armor-upgrade-success", Map.of(
                "upgrade", messages.text("armor-ui.upgrade-" + upgrade.path()),
                "level", Integer.toString(nextLevel)));
    }

    private ItemStack upgradeItem(ItemStack armor, ArmorUpgrade upgrade) {
        YamlConfiguration config = configuration(armor);
        ConfigurationSection item = itemConfig(armor, upgrade);
        int level = level(armor, upgrade);
        int maxLevel = ArmorMasteryMath.maxLevel(upgrade);
        boolean maxed = level >= maxLevel;
        BigDecimal mineral = cost(item.getDouble("base-mineral-cost"), item.getDouble("cost-multiplier"), level);
        BigDecimal hostile = cost(item.getDouble("base-hostile-cost"), item.getDouble("cost-multiplier"), level);
        String title = replace(item.getString("display-name", ""), Map.of(
                "%level%", Integer.toString(level), "%max%", Integer.toString(maxLevel)));
        String costLine = replace(config.getString("menu.status.cost", ""), Map.of(
                "%mineral%", essence.format(mineral), "%hostile%", essence.format(hostile)));
        String status = config.getString(maxed ? "menu.status.max-level" : "menu.status.available", "");
        List<Component> lore = item.getStringList("lore").stream()
                .filter(line -> !maxed || !line.contains("%cost%"))
                .map(line -> replace(line, Map.of(
                        "%level%", Integer.toString(level), "%max%", Integer.toString(maxLevel),
                        "%cost%", costLine, "%status%", status)))
                .map(messages::parseComponent)
                .toList();
        ItemStack icon = new ItemStack(Material.matchMaterial(item.getString("material")));
        ItemMeta meta = icon.getItemMeta();
        meta.displayName(messages.parseComponent(title));
        meta.lore(lore);
        icon.setItemMeta(meta);
        return icon;
    }

    private ItemStack backItem(YamlConfiguration config) {
        ItemStack item = new ItemStack(Material.matchMaterial(config.getString("menu.back-material")));
        ItemMeta meta = item.getItemMeta();
        meta.displayName(messages.parseComponent(config.getString("menu.back-name")));
        item.setItemMeta(meta);
        return item;
    }

    private void updateArmorLore(ItemStack armor) {
        YamlConfiguration config = configuration(armor);
        ItemMeta meta = armor.getItemMeta();
        PersistentDataContainer data = meta.getPersistentDataContainer();
        List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
        Integer baseSize = data.get(loreSizeKey, PersistentDataType.INTEGER);
        if (baseSize == null) {
            baseSize = lore.size();
            data.set(loreSizeKey, PersistentDataType.INTEGER, baseSize);
        } else {
            while (lore.size() > baseSize) {
                lore.remove(lore.size() - 1);
            }
        }
        List<Component> upgradeLines = new ArrayList<>();
        List<Component> descriptionLines = new ArrayList<>();
        for (ArmorUpgrade upgrade : ArmorUpgrade.values()) {
            if (!ArmorMasteryMath.supports(armor.getType().name(), upgrade)) {
                continue;
            }
            int current = level(armor, upgrade);
            if (current == 0) {
                continue;
            }
            ConfigurationSection upgradeConfig = itemConfig(armor, upgrade);
            int max = ArmorMasteryMath.maxLevel(upgrade);
            upgradeLines.add(messages.parseComponent(replace(config.getString("menu.active-line"), Map.of(
                    "%name%", messages.text("armor-ui.upgrade-" + upgrade.path()),
                    "%level%", Integer.toString(current), "%max%", Integer.toString(max)))));
            for (String description : upgradeConfig.getStringList("active-description")) {
                descriptionLines.add(messages.parseComponent(replace(description, Map.of(
                        "%level%", Integer.toString(current), "%max%", Integer.toString(max)))));
            }
        }
        Component separator = messages.parseComponent(config.getString("menu.active-header"));
        lore.add(separator);
        lore.addAll(upgradeLines);
        if (!descriptionLines.isEmpty()) {
            lore.add(separator);
            lore.addAll(descriptionLines);
        }
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        armor.setItemMeta(meta);
    }

    private boolean hasActiveUpgrades(ItemStack armor) {
        for (ArmorUpgrade upgrade : ArmorUpgrade.values()) {
            if (ArmorMasteryMath.supports(armor.getType().name(), upgrade) && level(armor, upgrade) > 0) {
                return true;
            }
        }
        return false;
    }

    private void fill(Inventory inventory, YamlConfiguration config) {
        ItemStack panel = new ItemStack(Material.matchMaterial(config.getString("menu.panel")));
        ItemMeta meta = panel.getItemMeta();
        meta.displayName(Component.empty());
        panel.setItemMeta(meta);
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (slot < 9 || slot >= inventory.getSize() - 9 || slot % 9 == 0 || slot % 9 == 8) {
                inventory.setItem(slot, panel);
            }
        }
    }

    private int level(ItemStack armor, ArmorUpgrade upgrade) {
        ItemMeta meta = armor.getItemMeta();
        Integer stored = meta.getPersistentDataContainer().get(levelKeys[upgrade.ordinal()], PersistentDataType.INTEGER);
        int value = stored == null && meta.getEnchantLevel(upgrade.enchantment()) >= 0
                ? meta.getEnchantLevel(upgrade.enchantment()) : stored == null ? 0 : stored;
        return Math.max(0, Math.min(ArmorMasteryMath.maxLevel(upgrade), value));
    }

    private boolean isArmor(ItemStack item) {
        if (item == null) {
            return false;
        }
        String name = item.getType().name();
        return name.endsWith("_HELMET") || name.endsWith("_CHESTPLATE")
                || name.endsWith("_LEGGINGS") || name.endsWith("_BOOTS");
    }

    private YamlConfiguration configuration(ItemStack armor) {
        ArmorPiece piece = ArmorPiece.of(armor);
        return piece == null ? null : configs.get(piece);
    }

    private ConfigurationSection itemConfig(ItemStack armor, ArmorUpgrade upgrade) {
        YamlConfiguration config = configuration(armor);
        return config == null ? null : config.getConfigurationSection("items." + upgrade.path());
    }

    private BigDecimal cost(double base, double multiplier, int currentLevel) {
        return BigDecimal.valueOf(base).multiply(BigDecimal.valueOf(multiplier).pow(currentLevel));
    }

    private String replace(String text, Map<String, String> placeholders) {
        String result = text;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            result = result.replace(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private void validate(YamlConfiguration loaded, ArmorPiece piece) {
        String resource = "mastery/armor/" + piece.fileName + ".yml";
        String sampleMaterial = switch (piece) {
            case HELMET -> "DIAMOND_HELMET";
            case CHESTPLATE -> "DIAMOND_CHESTPLATE";
            case LEGGINGS -> "DIAMOND_LEGGINGS";
            case BOOTS -> "DIAMOND_BOOTS";
        };
        ConfigurationSection menu = loaded.getConfigurationSection("menu");
        int rows = menu == null ? 0 : menu.getInt("rows");
        Material panel = menu == null ? null : Material.matchMaterial(menu.getString("panel", ""));
        Material backMaterial = menu == null ? null : Material.matchMaterial(menu.getString("back-material", ""));
        int backSlot = menu == null ? -1 : menu.getInt("back-slot", -1);
        if (menu == null || rows != 6 || panel == null || !panel.isItem()
                || backMaterial == null || !backMaterial.isItem() || backSlot != 49) {
            throw new IllegalArgumentException(resource + " menu settings are invalid.");
        }
        Set<Integer> slots = new HashSet<>();
        for (ArmorUpgrade upgrade : ArmorUpgrade.values()) {
            if (upgrade.enchantment() == null) {
                throw new IllegalArgumentException("A required enchantment is missing from the registry: " + upgrade + ".");
            }
            String itemPath = "items." + upgrade.path();
            boolean supported = ArmorMasteryMath.supports(sampleMaterial, upgrade);
            ConfigurationSection item = loaded.getConfigurationSection(itemPath);
            if (!supported) {
                if (item != null) {
                    throw new IllegalArgumentException(resource + " must not configure unsupported upgrade " + upgrade.path() + ".");
                }
                continue;
            }
            Material material = item == null ? null : Material.matchMaterial(item.getString("material", ""));
            int slot = item == null ? -1 : item.getInt("slot", -1);
            int max = item == null ? 0 : item.getInt("max-level", 0);
            if (item == null || material == null || !material.isItem() || slot < 0 || slot >= rows * 9
                    || slot == backSlot || !slots.add(slot) || max != ArmorMasteryMath.maxLevel(upgrade)
                    || item.getStringList("lore").isEmpty() || item.getStringList("active-description").isEmpty()) {
                throw new IllegalArgumentException(resource + " items." + upgrade.path() + " contains invalid settings.");
            }
            for (String key : List.of("base-mineral-cost", "base-hostile-cost", "cost-multiplier")) {
                double value = item.getDouble(key, Double.NaN);
                if (!Double.isFinite(value) || value <= 0 || (key.equals("cost-multiplier") && value < 1)) {
                    throw new IllegalArgumentException(resource + " items." + upgrade.path() + " contains invalid " + key + ".");
                }
            }
        }
        if (menu.getString("title") == null || menu.getString("back-name") == null
                || menu.getString("active-header") == null || menu.getString("active-line") == null
                || menu.getString("status.cost") == null || menu.getString("status.available") == null
                || menu.getString("status.max-level") == null) {
            throw new IllegalArgumentException(resource + " menu text is incomplete.");
        }
    }
}
