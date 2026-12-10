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
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class PickaxeService implements Listener {
    private static final class Holder implements InventoryHolder {
        private final int hotbarSlot;
        private Inventory inventory;

        private Holder(int hotbarSlot) {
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
    private final File configFile;
    private final NamespacedKey[] levelKeys = new NamespacedKey[PickaxeUpgrade.values().length];
    private final NamespacedKey loreSizeKey;
    private YamlConfiguration config;

    public PickaxeService(JavaPlugin plugin, Messages messages, EssenceService essence, File configFile) {
        this.plugin = plugin;
        this.messages = messages;
        this.essence = essence;
        this.configFile = configFile;
        for (PickaxeUpgrade upgrade : PickaxeUpgrade.values()) {
            levelKeys[upgrade.ordinal()] = new NamespacedKey(plugin, "pickaxe_" + upgrade.path());
        }
        loreSizeKey = new NamespacedKey(plugin, "pickaxe_lore_size");
        reload();
    }

    public void reload() {
        YamlConfiguration loaded = ConfigFiles.load(configFile);
        InputStream defaultsStream = plugin.getResource("core/pickaxes.yml");
        if (defaultsStream == null) {
            throw new IllegalArgumentException("Bundled core/pickaxes.yml is missing.");
        }
        try (InputStreamReader reader = new InputStreamReader(defaultsStream, StandardCharsets.UTF_8)) {
            loaded.setDefaults(YamlConfiguration.loadConfiguration(reader));
            loaded.options().copyDefaults(true);
            loaded.save(configFile);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Could not load core/pickaxes.yml defaults.", exception);
        }
        messages.localize(loaded);
        validate(loaded);
        config = loaded;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRightClick(PlayerInteractEvent event) {
        if (event.getHand() == EquipmentSlot.OFF_HAND
                || event.getAction() != Action.RIGHT_CLICK_AIR
                || !isPickaxe(event.getPlayer().getInventory().getItemInMainHand())) {
            return;
        }
        event.setCancelled(true);
        open(event.getPlayer(), event.getPlayer().getInventory().getHeldItemSlot());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (!isPickaxe(tool)) {
            return;
        }
        int telekinesis = level(tool, PickaxeUpgrade.TELEKINESIS);
        int extraDrop = level(tool, PickaxeUpgrade.EXTRA_DROP);
        if (telekinesis == 0 && extraDrop == 0) {
            return;
        }

        List<ItemStack> drops = event.getItems().stream()
                .map(Item::getItemStack)
                .map(ItemStack::clone)
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        if (extraDrop > 0) {
            double dropChance = chance(extraDrop) / 100.0;
            List<ItemStack> bonusDrops = new ArrayList<>();
            for (ItemStack drop : drops) {
                if (ThreadLocalRandom.current().nextDouble() < dropChance) {
                    bonusDrops.add(drop.clone());
                }
            }
            drops.addAll(bonusDrops);
        }

        Block block = event.getBlock();
        if (telekinesis > 0) {
            event.setCancelled(true);
            for (ItemStack drop : drops) {
                Map<Integer, ItemStack> overflow = player.getInventory().addItem(drop);
                overflow.values().forEach(leftover ->
                        block.getWorld().dropItemNaturally(
                                block.getLocation().add(0.5, 0.5, 0.5), leftover));
            }
        } else {
            int originalCount = event.getItems().size();
            drops.subList(originalCount, drops.size()).forEach(drop -> block.getWorld().dropItemNaturally(
                    block.getLocation().add(0.5, 0.5, 0.5), drop));
        }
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
        if (event.getRawSlot() == config.getInt("menu.back-slot")) {
            player.closeInventory();
            return;
        }
        for (PickaxeUpgrade upgrade : PickaxeUpgrade.values()) {
            if (event.getRawSlot() == itemConfig(upgrade).getInt("slot")) {
                upgrade(player, holder, upgrade);
                open(player, holder.hotbarSlot);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onNetheritePickaxeUpgrade(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getClickedInventory() instanceof PlayerInventory inventory)
                || event.getView().getTopInventory().getType() != InventoryType.CRAFTING
                || (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT)) {
            return;
        }
        ItemStack ingot = event.getCursor();
        ItemStack target = event.getCurrentItem();
        if (ingot == null || ingot.getType() != Material.NETHERITE_INGOT
                || target == null || target.getType() != Material.DIAMOND_PICKAXE) {
            return;
        }

        ItemMeta meta = target.getItemMeta();
        ItemStack upgraded = target.clone();
        upgraded.setType(Material.NETHERITE_PICKAXE);
        if (meta != null) {
            upgraded.setItemMeta(meta);
        }

        event.setCancelled(true);
        inventory.setItem(event.getSlot(), upgraded);
        if (ingot.getAmount() == 1) {
            event.getView().setCursor(null);
        } else {
            ItemStack remaining = ingot.clone();
            remaining.setAmount(ingot.getAmount() - 1);
            event.getView().setCursor(remaining);
        }
        player.playSound(player.getLocation(), Sound.BLOCK_SMITHING_TABLE_USE, 0.8f, 1.0f);
        messages.send(player, "pickaxe-netherite-upgraded");
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Holder) {
            event.setCancelled(true);
        }
    }

    private void open(Player player, int hotbarSlot) {
        ItemStack tool = player.getInventory().getItem(hotbarSlot);
        if (!isPickaxe(tool)) {
            messages.send(player, "pickaxe-not-held");
            return;
        }
        if (hasActiveUpgrades(tool)) {
            updateToolLore(tool);
        }
        Holder holder = new Holder(hotbarSlot);
        holder.inventory = Bukkit.createInventory(
                holder, config.getInt("menu.rows") * 9, messages.parseComponent(config.getString("menu.title")));
        fill(holder.inventory);
        for (PickaxeUpgrade upgrade : PickaxeUpgrade.values()) {
            holder.inventory.setItem(itemConfig(upgrade).getInt("slot"), upgradeItem(tool, upgrade));
        }
        holder.inventory.setItem(config.getInt("menu.back-slot"), backItem());
        player.openInventory(holder.inventory);
    }

    private void upgrade(Player player, Holder holder, PickaxeUpgrade upgrade) {
        ItemStack tool = player.getInventory().getItem(holder.hotbarSlot);
        if (!isPickaxe(tool)) {
            player.closeInventory();
            messages.send(player, "pickaxe-not-held");
            return;
        }
        ConfigurationSection item = itemConfig(upgrade);
        int currentLevel = level(tool, upgrade);
        int maxLevel = item.getInt("max-level");
        if (currentLevel >= maxLevel) {
            messages.send(player, "pickaxe-upgrade-max-level");
            return;
        }
        BigDecimal mineral = cost(
                item.getDouble("base-mineral-cost"), item.getDouble("cost-multiplier"), currentLevel);
        BigDecimal vegetal = cost(
                item.getDouble("base-vegetal-cost"), item.getDouble("cost-multiplier"), currentLevel);
        try {
            if (!essence.spend(player.getUniqueId(), mineral, vegetal)) {
                messages.send(player, "pickaxe-upgrade-insufficient", Map.of(
                        "mineral", essence.format(mineral),
                        "vegetal", essence.format(vegetal)));
                return;
            }
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE,
                    "Could not save pickaxe upgrade purchase for " + player.getUniqueId() + ".", exception);
            messages.send(player, "pickaxe-upgrade-save-failed");
            return;
        }

        int nextLevel = currentLevel + 1;
        ItemMeta meta = tool.getItemMeta();
        PersistentDataContainer data = meta.getPersistentDataContainer();
        data.set(levelKeys[upgrade.ordinal()], PersistentDataType.INTEGER, nextLevel);
        if (upgrade.isEnchantment()) {
            var enchantment = upgrade.enchantment();
            if (enchantment == null) {
                throw new IllegalStateException("Missing enchantment registry entry for " + upgrade + ".");
            }
            meta.addEnchant(enchantment, nextLevel, true);
        }
        tool.setItemMeta(meta);
        updateToolLore(tool);
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.4f);
        messages.send(player, "pickaxe-upgrade-success", Map.of(
                "upgrade", messages.text("pickaxe-ui.upgrade-" + upgrade.path()),
                "level", Integer.toString(nextLevel)));
    }

    private ItemStack upgradeItem(ItemStack tool, PickaxeUpgrade upgrade) {
        ConfigurationSection item = itemConfig(upgrade);
        int level = level(tool, upgrade);
        int maxLevel = item.getInt("max-level");
        boolean maxed = level >= maxLevel;
        BigDecimal mineral = cost(
                item.getDouble("base-mineral-cost"), item.getDouble("cost-multiplier"), level);
        BigDecimal vegetal = cost(
                item.getDouble("base-vegetal-cost"), item.getDouble("cost-multiplier"), level);
        String dropChance = upgrade == PickaxeUpgrade.EXTRA_DROP
                ? formatChance(chance(Math.max(1, level)))
                : "0";
        String title = replace(item.getString("display-name", ""), Map.of(
                "%level%", Integer.toString(level),
                "%max%", Integer.toString(maxLevel),
                "%chance%", dropChance));
        String costLine = replace(config.getString("menu.status.cost"), Map.of(
                "%mineral%", essence.format(mineral),
                "%vegetal%", essence.format(vegetal)));
        String status = config.getString(maxed ? "menu.status.max-level" : "menu.status.available");
        List<Component> lore = item.getStringList("lore").stream()
                .filter(line -> !maxed || !line.contains("%cost%"))
                .map(line -> replace(line, Map.of(
                        "%level%", Integer.toString(level),
                        "%max%", Integer.toString(maxLevel),
                        "%chance%", dropChance,
                        "%cost%", costLine,
                        "%status%", status)))
                .map(messages::parseComponent)
                .toList();
        ItemStack icon = new ItemStack(Material.matchMaterial(item.getString("material")));
        ItemMeta meta = icon.getItemMeta();
        meta.displayName(messages.parseComponent(title));
        meta.lore(lore);
        icon.setItemMeta(meta);
        return icon;
    }

    private ItemStack backItem() {
        ItemStack item = new ItemStack(Material.matchMaterial(config.getString("menu.back-material")));
        ItemMeta meta = item.getItemMeta();
        meta.displayName(messages.parseComponent(config.getString("menu.back-name")));
        item.setItemMeta(meta);
        return item;
    }

    private void updateToolLore(ItemStack tool) {
        ItemMeta meta = tool.getItemMeta();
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
        for (PickaxeUpgrade upgrade : PickaxeUpgrade.values()) {
            int current = level(tool, upgrade);
            if (current == 0) {
                continue;
            }
            ConfigurationSection upgradeConfig = itemConfig(upgrade);
            int max = upgradeConfig.getInt("max-level");
            upgradeLines.add(messages.parseComponent(replace(config.getString("menu.active-line"), Map.of(
                    "%name%", messages.text("pickaxe-ui.upgrade-" + upgrade.path()),
                    "%level%", Integer.toString(current),
                    "%max%", Integer.toString(max)))));
            List<String> descriptions = upgradeConfig.getStringList("active-description");
            if (descriptions.isEmpty() && upgrade == PickaxeUpgrade.EXTRA_DROP) {
                descriptions = List.of(config.getString("menu.active-chance-line"));
            }
            Map<String, String> descriptionValues = Map.of(
                    "%level%", Integer.toString(current),
                    "%max%", Integer.toString(max),
                    "%chance%", upgrade == PickaxeUpgrade.EXTRA_DROP ? formatChance(chance(current)) : "");
            for (String description : descriptions) {
                descriptionLines.add(messages.parseComponent(replace(description, descriptionValues)));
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
        tool.setItemMeta(meta);
    }

    private boolean hasActiveUpgrades(ItemStack tool) {
        for (PickaxeUpgrade upgrade : PickaxeUpgrade.values()) {
            if (level(tool, upgrade) > 0) {
                return true;
            }
        }
        return false;
    }

    private void fill(Inventory inventory) {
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

    private int level(ItemStack tool, PickaxeUpgrade upgrade) {
        ItemMeta meta = tool.getItemMeta();
        Integer stored = meta.getPersistentDataContainer().get(
                levelKeys[upgrade.ordinal()], PersistentDataType.INTEGER);
        int value = stored == null && upgrade.isEnchantment()
                ? meta.getEnchantLevel(upgrade.enchantment())
                : stored == null ? 0 : stored;
        return Math.max(0, Math.min(itemConfig(upgrade).getInt("max-level"), value));
    }

    private boolean isPickaxe(ItemStack item) {
        return item != null && item.getType().name().endsWith("_PICKAXE");
    }

    private ConfigurationSection itemConfig(PickaxeUpgrade upgrade) {
        return config.getConfigurationSection("items." + upgrade.path());
    }

    private BigDecimal cost(double base, double multiplier, int currentLevel) {
        return BigDecimal.valueOf(base).multiply(BigDecimal.valueOf(multiplier).pow(currentLevel));
    }

    private double chance(int level) {
        return itemConfig(PickaxeUpgrade.EXTRA_DROP).getDoubleList("chances").get(level - 1);
    }

    private String formatChance(double chance) {
        return BigDecimal.valueOf(chance).stripTrailingZeros().toPlainString();
    }

    private String replace(String text, Map<String, String> placeholders) {
        String result = text;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            result = result.replace(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private void validate(YamlConfiguration loaded) {
        ConfigurationSection menu = loaded.getConfigurationSection("menu");
        int rows = menu == null ? 0 : menu.getInt("rows");
        Material panel = menu == null ? null : Material.matchMaterial(menu.getString("panel", ""));
        Material backMaterial = menu == null ? null : Material.matchMaterial(menu.getString("back-material", ""));
        int backSlot = menu == null ? -1 : menu.getInt("back-slot", -1);
        if (menu == null || rows < 3 || rows > 6 || panel == null || !panel.isItem()
                || backMaterial == null || !backMaterial.isItem()
                || backSlot < 0 || backSlot >= rows * 9) {
            throw new IllegalArgumentException("core/pickaxes.yml menu settings are invalid.");
        }
        java.util.Set<Integer> slots = new java.util.HashSet<>();
        for (PickaxeUpgrade upgrade : PickaxeUpgrade.values()) {
            if (upgrade.isEnchantment() && upgrade.enchantment() == null) {
                throw new IllegalArgumentException(
                        "A required enchantment is missing from the registry: " + upgrade + ".");
            }
            ConfigurationSection item = loaded.getConfigurationSection("items." + upgrade.path());
            Material material = item == null ? null : Material.matchMaterial(item.getString("material", ""));
            int max = item == null ? 0 : item.getInt("max-level");
            double mineral = item == null ? 0 : item.getDouble("base-mineral-cost", Double.NaN);
            double vegetal = item == null ? 0 : item.getDouble("base-vegetal-cost", Double.NaN);
            double multiplier = item == null ? 0 : item.getDouble("cost-multiplier", Double.NaN);
            int slot = item == null ? -1 : item.getInt("slot", -1);
            boolean correctMax = upgrade == PickaxeUpgrade.TELEKINESIS
                    ? max == 1
                    : upgrade == PickaxeUpgrade.EXTRA_DROP ? max == 3 : max == 10;
            if (item == null || material == null || !material.isItem()
                    || slot < 0 || slot >= rows * 9 || slot == backSlot || !slots.add(slot)
                    || !correctMax || !Double.isFinite(mineral) || mineral <= 0
                    || !Double.isFinite(vegetal) || vegetal <= 0
                    || !Double.isFinite(multiplier) || multiplier < 1
                    || item.getStringList("lore").isEmpty()) {
                throw new IllegalArgumentException(
                        "core/pickaxes.yml items." + upgrade.path() + " contains invalid settings.");
            }
            if (upgrade == PickaxeUpgrade.EXTRA_DROP) {
                List<Double> chances = item.getDoubleList("chances");
                if (chances.size() != max
                        || chances.stream().anyMatch(value -> !Double.isFinite(value) || value <= 0 || value > 100)
                        || !isIncreasing(chances)) {
                    throw new IllegalArgumentException(
                            "core/pickaxes.yml items.extra-drop.chances must increase from 0 to 100.");
                }
            }
        }
        if (menu.getString("title") == null || menu.getString("back-name") == null
                || menu.getString("active-header") == null || menu.getString("active-line") == null
                || menu.getString("active-chance-line") == null || menu.getString("status.cost") == null
                || menu.getString("status.available") == null || menu.getString("status.max-level") == null) {
            throw new IllegalArgumentException("core/pickaxes.yml menu text is incomplete.");
        }
    }

    private boolean isIncreasing(List<Double> values) {
        double previous = 0;
        for (double value : values) {
            if (value <= previous) {
                return false;
            }
            previous = value;
        }
        return true;
    }
}
