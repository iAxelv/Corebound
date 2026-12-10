package com.corebound.thecore.incremental;

import com.corebound.thecore.config.ConfigFiles;
import com.corebound.thecore.economy.EconomyRewardService;
import com.corebound.thecore.message.Messages;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Shared mastery UI and enchantment handling for the axe and shovel. */
public final class ToolMasteryService implements Listener {
    public enum ToolType {
        AXE("axe", "axes.yml", "_AXE", "axe"),
        SHOVEL("shovel", "shovels.yml", "_SHOVEL", "shovel");

        private final String key;
        private final String resource;
        private final String suffix;
        private final String messagePrefix;

        ToolType(String key, String resource, String suffix, String messagePrefix) {
            this.key = key;
            this.resource = resource;
            this.suffix = suffix;
            this.messagePrefix = messagePrefix;
        }
    }

    private static final class Holder implements InventoryHolder {
        private final ToolType type;
        private final int hotbarSlot;
        private Inventory inventory;

        private Holder(ToolType type, int hotbarSlot) {
            this.type = type;
            this.hotbarSlot = hotbarSlot;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final int[][] CUBE_OFFSETS = {
            {-1, -1, -1}, {-1, -1, 0}, {-1, -1, 1}, {-1, 0, -1}, {-1, 0, 0}, {-1, 0, 1},
            {-1, 1, -1}, {-1, 1, 0}, {-1, 1, 1}, {0, -1, -1}, {0, -1, 0}, {0, -1, 1},
            {0, 0, -1}, {0, 0, 1}, {0, 1, -1}, {0, 1, 0}, {0, 1, 1}, {1, -1, -1},
            {1, -1, 0}, {1, -1, 1}, {1, 0, -1}, {1, 0, 0}, {1, 0, 1}, {1, 1, -1},
            {1, 1, 0}, {1, 1, 1}
    };
    private static final int MAX_TREE_LOGS = 256;
    private static final int MAX_TREE_LEAVES = 512;
    private static final int MAX_LEAF_DISTANCE = 6;

    private final JavaPlugin plugin;
    private final Messages messages;
    private final EssenceService essence;
    private final File configFile;
    private final ToolType type;
    private final NamespacedKey[] levelKeys = new NamespacedKey[ToolUpgrade.values().length];
    private final NamespacedKey loreSizeKey;
    private final NamespacedKey lumberjackEnabledKey;
    private final ThreadLocal<Boolean> dispatchingTree = ThreadLocal.withInitial(() -> false);
    private EconomyRewardService economyRewards;
    private VegetalHarvestService vegetalHarvests;
    private YamlConfiguration config;
    private List<ToolUpgrade> upgrades = List.of();

    public ToolMasteryService(
            JavaPlugin plugin, Messages messages, EssenceService essence, File configFile, ToolType type) {
        this.plugin = plugin;
        this.messages = messages;
        this.essence = essence;
        this.configFile = configFile;
        this.type = type;
        for (ToolUpgrade upgrade : ToolUpgrade.values()) {
            levelKeys[upgrade.ordinal()] = new NamespacedKey(plugin, type.key + "_" + upgrade.path());
        }
        loreSizeKey = new NamespacedKey(plugin, type.key + "_lore_size");
        lumberjackEnabledKey = new NamespacedKey(plugin, "axe_lumberjack_enabled");
        reload();
    }

    public void attachEconomyRewards(EconomyRewardService economyRewards) {
        if (type == ToolType.AXE) {
            this.economyRewards = economyRewards;
        }
    }

    public void attachVegetalHarvests(VegetalHarvestService vegetalHarvests) {
        if (type == ToolType.AXE) {
            this.vegetalHarvests = vegetalHarvests;
        }
    }

    public void reload() {
        YamlConfiguration loaded = ConfigFiles.load(configFile);
        InputStream defaultsStream = plugin.getResource("core/" + type.resource);
        if (defaultsStream == null) {
            throw new IllegalArgumentException("Bundled core/" + type.resource + " is missing.");
        }
        try (InputStreamReader reader = new InputStreamReader(defaultsStream, StandardCharsets.UTF_8)) {
            loaded.setDefaults(YamlConfiguration.loadConfiguration(reader));
            loaded.options().copyDefaults(true);
            loaded.save(configFile);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Could not load core/" + type.resource + " defaults.", exception);
        }
        messages.localize(loaded);
        validate(loaded);
        config = loaded;
        upgrades = loaded.getConfigurationSection("items").getKeys(false).stream()
                .map(path -> ToolUpgrade.valueOf(path.toUpperCase(java.util.Locale.ROOT).replace('-', '_')))
                .toList();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRightClick(PlayerInteractEvent event) {
        if (event.getHand() == EquipmentSlot.OFF_HAND) {
            return;
        }
        ItemStack tool = event.getPlayer().getInventory().getItemInMainHand();
        if (!isTool(tool)) {
            return;
        }
        if (type == ToolType.AXE && event.getPlayer().isSneaking()
                && (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK)
                && level(tool, ToolUpgrade.LUMBERJACK) > 0) {
            event.setCancelled(true);
            boolean enabled = !lumberjackEnabled(tool);
            ItemMeta meta = tool.getItemMeta();
            meta.getPersistentDataContainer().set(
                    lumberjackEnabledKey, PersistentDataType.BYTE, (byte) (enabled ? 1 : 0));
            tool.setItemMeta(meta);
            updateToolLore(tool);
            messages.send(event.getPlayer(), enabled ? "axe-lumberjack-enabled" : "axe-lumberjack-disabled");
            return;
        }
        if (event.getAction() == Action.RIGHT_CLICK_AIR) {
            event.setCancelled(true);
            open(event.getPlayer(), event.getPlayer().getInventory().getHeldItemSlot());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (type != ToolType.AXE || dispatchingTree.get()) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (!isTool(tool) || level(tool, ToolUpgrade.LUMBERJACK) == 0 || !lumberjackEnabled(tool)
                || !isTreeLog(event.getBlock().getType())) {
            return;
        }
        fellTree(event, player, tool);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (!isTool(tool)) {
            return;
        }
        int telekinesis = level(tool, ToolUpgrade.TELEKINESIS);
        int extraDrop = level(tool, ToolUpgrade.EXTRA_DROP);
        if (telekinesis == 0 && extraDrop == 0) {
            return;
        }
        List<ItemStack> drops = event.getItems().stream().map(Item::getItemStack)
                .map(ItemStack::clone).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        if (extraDrop > 0 && isWoodBlock(event.getBlock().getType())) {
            List<ItemStack> bonus = new ArrayList<>();
            double chance = chance(extraDrop) / 100.0;
            for (ItemStack drop : drops) {
                if (isWoodItem(drop.getType()) && ThreadLocalRandom.current().nextDouble() < chance) {
                    bonus.add(drop.clone());
                }
            }
            drops.addAll(bonus);
        }
        if (telekinesis > 0) {
            event.setCancelled(true);
            drops.forEach(drop -> giveOrDrop(player, event.getBlock(), drop));
        } else {
            int originals = event.getItems().size();
            drops.subList(originals, drops.size()).forEach(drop ->
                    event.getBlock().getWorld().dropItemNaturally(center(event.getBlock()), drop));
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getView().getTopInventory().getHolder(false) instanceof Holder holder)
                || holder.type != type) {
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
        for (ToolUpgrade upgrade : upgrades) {
            if (event.getRawSlot() == itemConfig(upgrade).getInt("slot")) {
                upgrade(player, holder, upgrade);
                open(player, holder.hotbarSlot);
                return;
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Holder holder && holder.type == type) {
            event.setCancelled(true);
        }
    }

    private void fellTree(BlockBreakEvent originEvent, Player player, ItemStack tool) {
        Block origin = originEvent.getBlock();
        boolean originDrops = originEvent.isDropItems();
        List<Block> logs = findLogs(origin);
        Set<Block> logSet = new HashSet<>(logs);
        List<Block> leaves = findLeaves(logs, logSet);
        originEvent.setDropItems(false);
        originEvent.setCancelled(true);
        dispatchingTree.set(true);
        try {
            for (Block log : logs) {
                if (log.getType().isAir()) {
                    continue;
                }
                boolean allowDrops = originDrops;
                if (!log.equals(origin)) {
                    BlockBreakEvent check = new BlockBreakEvent(log, player);
                    Bukkit.getPluginManager().callEvent(check);
                    if (check.isCancelled()) {
                        continue;
                    }
                    allowDrops = check.isDropItems();
                }
                List<ItemStack> drops = new ArrayList<>();
                if (allowDrops) {
                    log.getDrops(tool, player).forEach(drop -> drops.add(drop.clone()));
                }
                addExtraWood(drops, tool);
                if (log.equals(origin) && economyRewards != null) {
                    economyRewards.onTreeLogBreak(log, player);
                }
                log.setType(Material.AIR, false);
                deliverDrops(player, log, tool, drops);
                damageTool(player, tool);
            }
            for (Block leaf : leaves) {
                if (leaf.getType().isAir()) {
                    continue;
                }
                BlockBreakEvent check = new BlockBreakEvent(leaf, player);
                Bukkit.getPluginManager().callEvent(check);
                if (check.isCancelled()) {
                    continue;
                }
                List<ItemStack> drops = new ArrayList<>();
                if (check.isDropItems()) {
                    leaf.getDrops(tool, player).forEach(drop -> drops.add(drop.clone()));
                }
                if (vegetalHarvests != null) {
                    vegetalHarvests.awardCustomBlockBreak(player, leaf, drops, tool);
                }
                leaf.setType(Material.AIR, false);
                deliverDrops(player, leaf, tool, drops);
                damageTool(player, tool);
            }
        } finally {
            dispatchingTree.remove();
        }
    }

    private List<Block> findLogs(Block origin) {
        List<Block> found = new ArrayList<>();
        Set<Block> visited = new HashSet<>();
        ArrayDeque<Block> queue = new ArrayDeque<>();
        queue.add(origin);
        visited.add(origin);
        while (!queue.isEmpty() && found.size() < MAX_TREE_LOGS) {
            Block current = queue.removeFirst();
            if (!isTreeLog(current.getType())) {
                continue;
            }
            found.add(current);
            for (int[] offset : CUBE_OFFSETS) {
                Block relative = current.getRelative(offset[0], offset[1], offset[2]);
                if (visited.add(relative) && isTreeLog(relative.getType())) {
                    queue.addLast(relative);
                }
            }
        }
        return found;
    }

    private List<Block> findLeaves(List<Block> logs, Set<Block> logSet) {
        List<Block> found = new ArrayList<>();
        Set<Block> visited = new HashSet<>(logSet);
        ArrayDeque<Block> queue = new ArrayDeque<>();
        for (Block log : logs) {
            for (int[] offset : CUBE_OFFSETS) {
                Block relative = log.getRelative(offset[0], offset[1], offset[2]);
                if (isLeaf(relative) && visited.add(relative)) {
                    queue.addLast(relative);
                }
            }
        }
        while (!queue.isEmpty() && found.size() < MAX_TREE_LEAVES) {
            Block current = queue.removeFirst();
            found.add(current);
            for (int[] offset : CUBE_OFFSETS) {
                Block relative = current.getRelative(offset[0], offset[1], offset[2]);
                if (visited.add(relative) && isLeaf(relative)
                        && nearestLogDistance(relative, logs) <= MAX_LEAF_DISTANCE) {
                    queue.addLast(relative);
                }
            }
        }
        return found;
    }

    private int nearestLogDistance(Block leaf, List<Block> logs) {
        int nearest = Integer.MAX_VALUE;
        for (Block log : logs) {
            if (log.getWorld() == leaf.getWorld()) {
                int distance = Math.max(Math.max(Math.abs(leaf.getX() - log.getX()),
                                Math.abs(leaf.getY() - log.getY())), Math.abs(leaf.getZ() - log.getZ()));
                nearest = Math.min(nearest, distance);
            }
        }
        return nearest;
    }

    private boolean isLeaf(Block block) {
        return block.getBlockData() instanceof Leaves;
    }

    private void addExtraWood(List<ItemStack> drops, ItemStack tool) {
        int level = level(tool, ToolUpgrade.EXTRA_DROP);
        if (level == 0) {
            return;
        }
        List<ItemStack> bonus = new ArrayList<>();
        for (ItemStack drop : drops) {
            if (isWoodItem(drop.getType()) && ThreadLocalRandom.current().nextDouble() < chance(level) / 100.0) {
                bonus.add(drop.clone());
            }
        }
        drops.addAll(bonus);
    }

    private void deliverDrops(Player player, Block block, ItemStack tool, List<ItemStack> drops) {
        for (ItemStack drop : drops) {
            if (level(tool, ToolUpgrade.TELEKINESIS) > 0) {
                giveOrDrop(player, block, drop);
            } else {
                block.getWorld().dropItemNaturally(center(block), drop);
            }
        }
    }

    private void giveOrDrop(Player player, Block block, ItemStack drop) {
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(drop);
        overflow.values().forEach(leftover -> block.getWorld().dropItemNaturally(center(block), leftover));
    }

    private org.bukkit.Location center(Block block) {
        return block.getLocation().add(0.5, 0.5, 0.5);
    }

    private void damageTool(Player player, ItemStack tool) {
        ItemMeta meta = tool.getItemMeta();
        if (!(meta instanceof org.bukkit.inventory.meta.Damageable damageable)) {
            return;
        }
        int unbreaking = level(tool, ToolUpgrade.DURABILITY);
        if (unbreaking > 0 && ThreadLocalRandom.current().nextInt(unbreaking + 1) != 0) {
            return;
        }
        int damage = damageable.getDamage() + 1;
        int maxDamage = damageable.hasMaxDamage() ? damageable.getMaxDamage() : tool.getType().getMaxDurability();
        if (damage >= maxDamage) {
            player.getInventory().removeItem(tool);
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 1.0f);
            return;
        }
        damageable.setDamage(damage);
        tool.setItemMeta(meta);
    }

    private void open(Player player, int hotbarSlot) {
        ItemStack tool = player.getInventory().getItem(hotbarSlot);
        if (!isTool(tool)) {
            messages.send(player, type.messagePrefix + "-not-held");
            return;
        }
        if (hasActiveUpgrades(tool)) {
            updateToolLore(tool);
        }
        Holder holder = new Holder(type, hotbarSlot);
        holder.inventory = Bukkit.createInventory(holder, 54, messages.parseComponent(config.getString("menu.title")));
        fill(holder.inventory);
        for (ToolUpgrade upgrade : upgrades) {
            holder.inventory.setItem(itemConfig(upgrade).getInt("slot"), upgradeItem(tool, upgrade));
        }
        holder.inventory.setItem(config.getInt("menu.back-slot"), backItem());
        player.openInventory(holder.inventory);
    }

    private void upgrade(Player player, Holder holder, ToolUpgrade upgrade) {
        ItemStack tool = player.getInventory().getItem(holder.hotbarSlot);
        if (!isTool(tool)) {
            player.closeInventory();
            messages.send(player, type.messagePrefix + "-not-held");
            return;
        }
        ConfigurationSection item = itemConfig(upgrade);
        int current = level(tool, upgrade);
        int max = item.getInt("max-level");
        if (current >= max) {
            messages.send(player, type.messagePrefix + "-upgrade-max-level");
            return;
        }
        BigDecimal mineral = cost(item.getDouble("base-mineral-cost"), item.getDouble("cost-multiplier"), current);
        BigDecimal vegetal = cost(item.getDouble("base-vegetal-cost"), item.getDouble("cost-multiplier"), current);
        BigDecimal arboreal = cost(item.getDouble("base-arboreal-cost"), item.getDouble("cost-multiplier"), current);
        try {
            if (!essence.spend(player.getUniqueId(), mineral, vegetal, BigDecimal.ZERO, arboreal)) {
                messages.send(player, type.messagePrefix + "-upgrade-insufficient", Map.of(
                        "mineral", essence.format(mineral), "vegetal", essence.format(vegetal),
                        "arboreal", essence.format(arboreal)));
                return;
            }
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE,
                    "Could not save " + type.key + " upgrade purchase for " + player.getUniqueId() + ".", exception);
            messages.send(player, type.messagePrefix + "-upgrade-save-failed");
            return;
        }
        int next = current + 1;
        ItemMeta meta = tool.getItemMeta();
        meta.getPersistentDataContainer().set(levelKeys[upgrade.ordinal()], PersistentDataType.INTEGER, next);
        if (upgrade.isEnchantment()) {
            var enchantment = upgrade.enchantment();
            if (enchantment == null) {
                throw new IllegalStateException("Missing enchantment registry entry for " + upgrade + ".");
            }
            meta.addEnchant(enchantment, next, true);
        }
        if (upgrade == ToolUpgrade.LUMBERJACK) {
            meta.getPersistentDataContainer().set(lumberjackEnabledKey, PersistentDataType.BYTE, (byte) 1);
        }
        tool.setItemMeta(meta);
        updateToolLore(tool);
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.4f);
        messages.send(player, type.messagePrefix + "-upgrade-success", Map.of(
                "upgrade", messages.text(type.key + "-ui.upgrade-" + upgrade.path()), "level", Integer.toString(next)));
    }

    private ItemStack upgradeItem(ItemStack tool, ToolUpgrade upgrade) {
        ConfigurationSection item = itemConfig(upgrade);
        int current = level(tool, upgrade);
        int max = item.getInt("max-level");
        boolean maxed = current >= max;
        BigDecimal mineral = cost(item.getDouble("base-mineral-cost"), item.getDouble("cost-multiplier"), current);
        BigDecimal vegetal = cost(item.getDouble("base-vegetal-cost"), item.getDouble("cost-multiplier"), current);
        BigDecimal arboreal = cost(item.getDouble("base-arboreal-cost"), item.getDouble("cost-multiplier"), current);
        String chance = upgrade == ToolUpgrade.EXTRA_DROP ? formatChance(chance(Math.max(1, current))) : "0";
        String title = replace(item.getString("display-name", ""), Map.of(
                "%level%", Integer.toString(current), "%max%", Integer.toString(max), "%chance%", chance,
                "%mode%", lumberjackEnabled(tool) ? messages.text("axe-lumberjack-mode-on")
                        : messages.text("axe-lumberjack-mode-off")));
        String costLine = replace(config.getString("menu.status.cost"), Map.of(
                "%mineral%", essence.format(mineral), "%vegetal%", essence.format(vegetal),
                "%arboreal%", essence.format(arboreal)));
        String status = config.getString(maxed ? "menu.status.max-level" : "menu.status.available");
        List<Component> lore = item.getStringList("lore").stream()
                .filter(line -> !maxed || !line.contains("%cost%"))
                .map(line -> replace(line, Map.of(
                        "%level%", Integer.toString(current), "%max%", Integer.toString(max), "%chance%", chance,
                        "%cost%", costLine, "%status%", status,
                        "%mode%", lumberjackEnabled(tool) ? messages.text("axe-lumberjack-mode-on")
                                : messages.text("axe-lumberjack-mode-off"))))
                .map(messages::parseComponent).toList();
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
        List<Component> active = new ArrayList<>();
        List<Component> descriptions = new ArrayList<>();
        for (ToolUpgrade upgrade : upgrades) {
            int current = level(tool, upgrade);
            if (current == 0) {
                continue;
            }
            ConfigurationSection section = itemConfig(upgrade);
            active.add(messages.parseComponent(replace(config.getString("menu.active-line"), Map.of(
                    "%name%", messages.text(type.key + "-ui.upgrade-" + upgrade.path()),
                    "%level%", Integer.toString(current), "%max%", Integer.toString(section.getInt("max-level"))))));
            Map<String, String> values = Map.of(
                    "%level%", Integer.toString(current), "%max%", Integer.toString(section.getInt("max-level")),
                    "%chance%", upgrade == ToolUpgrade.EXTRA_DROP ? formatChance(chance(current)) : "",
                    "%mode%", lumberjackEnabled(tool) ? messages.text("axe-lumberjack-mode-on")
                            : messages.text("axe-lumberjack-mode-off"));
            for (String line : section.getStringList("active-description")) {
                descriptions.add(messages.parseComponent(replace(line, values)));
            }
        }
        if (!active.isEmpty()) {
            Component separator = messages.parseComponent(config.getString("menu.active-header"));
            lore.add(separator);
            lore.addAll(active);
            if (!descriptions.isEmpty()) {
                lore.add(separator);
                lore.addAll(descriptions);
            }
        }
        meta.lore(lore);
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS);
        if (upgrades.stream().anyMatch(upgrade -> !upgrade.isEnchantment() && level(tool, upgrade) > 0)) {
            meta.setEnchantmentGlintOverride(true);
        }
        tool.setItemMeta(meta);
    }

    private boolean hasActiveUpgrades(ItemStack tool) {
        return upgrades.stream().anyMatch(upgrade -> level(tool, upgrade) > 0);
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

    private int level(ItemStack tool, ToolUpgrade upgrade) {
        if (tool == null || !tool.hasItemMeta() || itemConfig(upgrade) == null) {
            return 0;
        }
        ItemMeta meta = tool.getItemMeta();
        Integer stored = meta.getPersistentDataContainer().get(levelKeys[upgrade.ordinal()], PersistentDataType.INTEGER);
        int value = stored == null && upgrade.isEnchantment()
                ? meta.getEnchantLevel(upgrade.enchantment()) : stored == null ? 0 : stored;
        return Math.max(0, Math.min(itemConfig(upgrade).getInt("max-level"), value));
    }

    private boolean lumberjackEnabled(ItemStack tool) {
        if (tool == null || !tool.hasItemMeta()) {
            return true;
        }
        Byte enabled = tool.getItemMeta().getPersistentDataContainer()
                .get(lumberjackEnabledKey, PersistentDataType.BYTE);
        return enabled == null || enabled != 0;
    }

    private boolean isTool(ItemStack item) {
        return item != null && item.getType().name().endsWith(type.suffix);
    }

    private ConfigurationSection itemConfig(ToolUpgrade upgrade) {
        return config == null ? null : config.getConfigurationSection("items." + upgrade.path());
    }

    private BigDecimal cost(double base, double multiplier, int current) {
        return BigDecimal.valueOf(base).multiply(BigDecimal.valueOf(multiplier).pow(current));
    }

    private double chance(int level) {
        List<Double> chances = itemConfig(ToolUpgrade.EXTRA_DROP).getDoubleList("chances");
        return chances.get(Math.min(chances.size() - 1, level - 1));
    }

    private String formatChance(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private String replace(String text, Map<String, String> placeholders) {
        String result = text;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            result = result.replace(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private boolean isTreeLog(Material material) {
        String name = material.name();
        return name.endsWith("_LOG") || name.endsWith("_WOOD") || name.endsWith("_STEM")
                || name.endsWith("_HYPHAE") || name.equals("BAMBOO_BLOCK") || name.equals("STRIPPED_BAMBOO_BLOCK");
    }

    private boolean isWoodBlock(Material material) {
        return isTreeLog(material) || material.name().endsWith("_PLANKS");
    }

    private boolean isWoodItem(Material material) {
        return isWoodBlock(material);
    }

    private void validate(YamlConfiguration loaded) {
        ConfigurationSection menu = loaded.getConfigurationSection("menu");
        int rows = menu == null ? 0 : menu.getInt("rows");
        Material panel = menu == null ? null : Material.matchMaterial(menu.getString("panel", ""));
        Material back = menu == null ? null : Material.matchMaterial(menu.getString("back-material", ""));
        int backSlot = menu == null ? -1 : menu.getInt("back-slot", -1);
        ConfigurationSection items = loaded.getConfigurationSection("items");
        if (menu == null || rows != 6 || panel == null || !panel.isItem() || back == null || !back.isItem()
                || backSlot < 0 || backSlot >= 54 || items == null) {
            throw new IllegalArgumentException("core/" + type.resource + " menu settings are invalid.");
        }
        Set<Integer> slots = new HashSet<>();
        for (String path : items.getKeys(false)) {
            ToolUpgrade upgrade;
            try {
                upgrade = ToolUpgrade.valueOf(path.toUpperCase(java.util.Locale.ROOT).replace('-', '_'));
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException("Unknown tool upgrade: " + path + ".", exception);
            }
            if (type == ToolType.SHOVEL && (upgrade == ToolUpgrade.LUMBERJACK
                    || upgrade == ToolUpgrade.TELEKINESIS || upgrade == ToolUpgrade.EXTRA_DROP)) {
                throw new IllegalArgumentException("Upgrade " + path + " is not supported by " + type.key + ".");
            }
            ConfigurationSection item = items.getConfigurationSection(path);
            Material icon = item == null ? null : Material.matchMaterial(item.getString("material", ""));
            int slot = item == null ? -1 : item.getInt("slot", -1);
            int max = item == null ? 0 : item.getInt("max-level");
            int expected = upgrade == ToolUpgrade.EFFICIENCY || upgrade == ToolUpgrade.DURABILITY ? 10 : 1;
            double mineral = item == null ? Double.NaN : item.getDouble("base-mineral-cost", Double.NaN);
            double vegetal = item == null ? 0 : item.getDouble("base-vegetal-cost", 0);
            double arboreal = item == null ? 0 : item.getDouble("base-arboreal-cost", 0);
            double multiplier = item == null ? Double.NaN : item.getDouble("cost-multiplier", Double.NaN);
            if (upgrade == ToolUpgrade.EXTRA_DROP) {
                expected = 3;
            }
            if (icon == null || !icon.isItem() || slot < 0 || slot >= 54 || slot == backSlot || !slots.add(slot)
                    || max != expected || !Double.isFinite(mineral) || mineral < 0
                    || !Double.isFinite(vegetal) || vegetal < 0 || !Double.isFinite(arboreal) || arboreal < 0
                    || mineral + vegetal + arboreal <= 0 || !Double.isFinite(multiplier) || multiplier < 1
                    || item.getStringList("lore").isEmpty() || item.getStringList("active-description").isEmpty()) {
                throw new IllegalArgumentException("core/" + type.resource + " items." + path + " is invalid.");
            }
            if (upgrade.isEnchantment() && upgrade.enchantment() == null) {
                throw new IllegalArgumentException("Missing enchantment registry entry for " + upgrade + ".");
            }
            if (upgrade == ToolUpgrade.EXTRA_DROP) {
                List<Double> chances = item.getDoubleList("chances");
                if (chances.size() != max || chances.stream().anyMatch(value -> !Double.isFinite(value)
                        || value <= 0 || value > 100)) {
                    throw new IllegalArgumentException("Extra drop chances must be between 0 and 100.");
                }
            }
        }
        if (menu.getString("title") == null || menu.getString("back-name") == null
                || menu.getString("active-header") == null || menu.getString("active-line") == null
                || menu.getString("status.cost") == null || menu.getString("status.available") == null
                || menu.getString("status.max-level") == null) {
            throw new IllegalArgumentException("core/" + type.resource + " menu text is incomplete.");
        }
        if (type == ToolType.AXE && (!items.contains("lumberjack") || !items.contains("mending")
                || !items.contains("telekinesis") || !items.contains("extra-drop"))) {
            throw new IllegalArgumentException("core/axes.yml must configure all axe-only upgrades.");
        }
        if (type == ToolType.SHOVEL && (!items.contains("mending") || !items.contains("silk-touch"))) {
            throw new IllegalArgumentException("core/shovels.yml must configure Mending and Silk Touch.");
        }
    }
}
