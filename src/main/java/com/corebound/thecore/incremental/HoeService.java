package com.corebound.thecore.incremental;

import com.corebound.thecore.config.ConfigFiles;
import com.corebound.thecore.economy.EconomyRewardService;
import com.corebound.thecore.economy.RewardActivity;
import com.corebound.thecore.format.DisplayNumberFormat;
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
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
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

public final class HoeService implements Listener {
    private static final Set<Material> BERRY_HARVEST = Set.of(Material.SWEET_BERRY_BUSH);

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
    private final NamespacedKey[] levelKeys = new NamespacedKey[HoeUpgrade.values().length];
    private final NamespacedKey loreSizeKey;
    private final ThreadLocal<Boolean> dispatchingArea = ThreadLocal.withInitial(() -> false);
    private final ThreadLocal<Boolean> dispatchingBerryArea = ThreadLocal.withInitial(() -> false);
    private final ThreadLocal<Integer> harvestedInAction = ThreadLocal.withInitial(() -> 0);
    private EconomyRewardService economyRewards;
    private VegetalHarvestService vegetalHarvests;
    private YamlConfiguration config;
    private double cropHarvestExhaustionChance;
    private float actionExhaustionCost;

    public HoeService(JavaPlugin plugin, Messages messages, EssenceService essence, File configFile) {
        this.plugin = plugin;
        this.messages = messages;
        this.essence = essence;
        this.configFile = configFile;
        for (HoeUpgrade upgrade : HoeUpgrade.values()) {
            levelKeys[upgrade.ordinal()] = new NamespacedKey(plugin, HoeMasteryMath.levelKeyName(upgrade));
        }
        loreSizeKey = new NamespacedKey(plugin, HoeMasteryMath.loreSizeKeyName());
        reload();
    }

    public void attachEconomyRewards(EconomyRewardService economyRewards) {
        this.economyRewards = economyRewards;
    }

    public void attachVegetalHarvests(VegetalHarvestService vegetalHarvests) {
        this.vegetalHarvests = vegetalHarvests;
    }

    public void reload() {
        YamlConfiguration loaded = ConfigFiles.load(configFile);
        InputStream defaultsStream = plugin.getResource("mastery/hoes.yml");
        if (defaultsStream == null) {
            throw new IllegalArgumentException("Bundled mastery/hoes.yml is missing.");
        }
        try (InputStreamReader reader = new InputStreamReader(defaultsStream, StandardCharsets.UTF_8)) {
            loaded.setDefaults(YamlConfiguration.loadConfiguration(reader));
            loaded.options().copyDefaults(true);
            loaded.save(configFile);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Could not load mastery/hoes.yml defaults.", exception);
        }
        messages.localize(loaded);
        validate(loaded);
        double loadedHarvestChance = plugin.getConfig().getDouble("exhaustion.crop-harvest-chance", 0.10);
        double loadedExhaustionCost = plugin.getConfig().getDouble("exhaustion.cost", 0.5);
        if (!Double.isFinite(loadedHarvestChance) || loadedHarvestChance < 0.0 || loadedHarvestChance > 1.0
                || !Double.isFinite(loadedExhaustionCost) || loadedExhaustionCost < 0.0
                || loadedExhaustionCost > Float.MAX_VALUE) {
            throw new IllegalArgumentException(
                    "config.yml exhaustion.crop-harvest-chance must be between 0 and 1 and exhaustion.cost must be finite and non-negative.");
        }
        cropHarvestExhaustionChance = loadedHarvestChance;
        actionExhaustionCost = (float) loadedExhaustionCost;
        config = loaded;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRightClick(PlayerInteractEvent event) {
        if (event.getHand() == EquipmentSlot.OFF_HAND
                || !isHoe(event.getPlayer().getInventory().getItemInMainHand())) {
            return;
        }
        if (event.getAction() == Action.RIGHT_CLICK_AIR) {
            event.setCancelled(true);
            open(event.getPlayer(), event.getPlayer().getInventory().getHeldItemSlot());
            return;
        }
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK
                && !event.isCancelled()
                && event.getClickedBlock() != null
                && BERRY_HARVEST.contains(event.getClickedBlock().getType())
                && isMature(event.getClickedBlock())) {
            event.setCancelled(true);
            harvestBerry(event.getPlayer(), event.getClickedBlock(), event.getPlayer().getInventory().getItemInMainHand());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (!isHoe(tool) || !HoeMasteryMath.isSupportedCrop(event.getBlock().getType())
                || dispatchingBerryArea.get()) {
            return;
        }
        if (!isMature(event.getBlock())) {
            event.setDropItems(false);
            event.setCancelled(true);
            return;
        }
        if (dispatchingArea.get()) {
            harvest(event, tool);
            return;
        }

        int size = HoeMasteryMath.areaSize(level(tool, HoeUpgrade.AREA));
        int minimum = -(size / 2);
        int maximum = minimum + size - 1;
        dispatchingArea.set(true);
        harvestedInAction.set(0);
        int harvested;
        try {
            Block origin = event.getBlock();
            for (int x = minimum; x <= maximum; x++) {
                for (int z = minimum; z <= maximum; z++) {
                    Block target = origin.getRelative(x, 0, z);
                    if (!isMature(target)) {
                        continue;
                    }
                    if (target.equals(origin)) {
                        harvest(event, tool);
                    } else {
                        Bukkit.getPluginManager().callEvent(new BlockBreakEvent(target, player));
                    }
                }
            }
        } finally {
            harvested = harvestedInAction.get();
            harvestedInAction.remove();
            dispatchingArea.remove();
        }
        if (harvested > 0) {
            rewardHoeHarvest(player);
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
        for (HoeUpgrade upgrade : HoeUpgrade.values()) {
            if (event.getRawSlot() == itemConfig(upgrade).getInt("slot")) {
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

    private void harvest(BlockBreakEvent event, ItemStack tool) {
        Block block = event.getBlock();
        Player player = event.getPlayer();
        if (!isMature(block)) {
            return;
        }
        event.setDropItems(false);
        event.setCancelled(true);
        List<ItemStack> drops = new ArrayList<>();
        block.getDrops(tool, player).forEach(drop -> drops.add(drop.clone()));
        addEfficiencyDrops(drops, level(tool, HoeUpgrade.EFFICIENCY));
        addExtraDrops(drops, level(tool, HoeUpgrade.EXTRA_DROP));
        if (vegetalHarvests != null) {
            vegetalHarvests.awardCustomHarvest(player, block, drops, tool);
        }
        Ageable ageable = (Ageable) block.getBlockData();
        ageable.setAge(0);
        block.setBlockData(ageable, false);
        deliverDrops(player, block, tool, drops);
        damageHoe(player, tool);
        applyHarvestExhaustion(player);
        harvestedInAction.set(harvestedInAction.get() + 1);
    }

    private void harvestBerry(Player player, Block block, ItemStack tool) {
        if (!isMature(block)) {
            return;
        }
        int size = HoeMasteryMath.areaSize(level(tool, HoeUpgrade.AREA));
        int minimum = -(size / 2);
        int maximum = minimum + size - 1;
        dispatchingArea.set(true);
        harvestedInAction.set(0);
        int harvested;
        try {
            for (int x = minimum; x <= maximum; x++) {
                for (int z = minimum; z <= maximum; z++) {
                    Block target = block.getRelative(x, 0, z);
                    if (!isMature(target)) {
                        continue;
                    }
                    if (target.equals(block)) {
                        harvestBerrySingle(player, target, tool);
                    } else if (BERRY_HARVEST.contains(target.getType())) {
                        dispatchingBerryArea.set(true);
                        BlockBreakEvent protectionCheck = new BlockBreakEvent(target, player);
                        try {
                            Bukkit.getPluginManager().callEvent(protectionCheck);
                        } finally {
                            dispatchingBerryArea.remove();
                        }
                        if (!protectionCheck.isCancelled()) {
                            harvestBerrySingle(player, target, tool);
                        }
                    } else {
                        Bukkit.getPluginManager().callEvent(new BlockBreakEvent(target, player));
                    }
                }
            }
        } finally {
            harvested = harvestedInAction.get();
            harvestedInAction.remove();
            dispatchingArea.remove();
        }
        if (harvested > 0) {
            rewardHoeHarvest(player);
        }
    }

    private void harvestBerrySingle(Player player, Block block, ItemStack tool) {
        List<ItemStack> drops = new ArrayList<>();
        block.getDrops(tool, player).forEach(drop -> drops.add(drop.clone()));
        addEfficiencyDrops(drops, level(tool, HoeUpgrade.EFFICIENCY));
        addExtraDrops(drops, level(tool, HoeUpgrade.EXTRA_DROP));
        if (vegetalHarvests != null) {
            vegetalHarvests.awardCustomHarvest(player, block, drops, tool);
        }
        Ageable ageable = (Ageable) block.getBlockData();
        ageable.setAge(Math.min(1, ageable.getMaximumAge()));
        block.setBlockData(ageable, false);
        deliverDrops(player, block, tool, drops);
        damageHoe(player, tool);
        applyHarvestExhaustion(player);
        harvestedInAction.set(harvestedInAction.get() + 1);
    }

    private void applyHarvestExhaustion(Player player) {
        if (ExhaustionMath.roll(cropHarvestExhaustionChance, ThreadLocalRandom.current().nextDouble())) {
            player.getScheduler().run(plugin, task -> player.setExhaustion(
                    ExhaustionMath.addCost(player.getExhaustion(), actionExhaustionCost)), null);
        }
    }

    private void rewardHoeHarvest(Player player) {
        if (economyRewards != null) {
            economyRewards.tryReward(RewardActivity.HOE, player);
        }
    }

    private void damageHoe(Player player, ItemStack tool) {
        if (tool == null || !isHoe(tool)) {
            return;
        }
        // Area harvests reuse the same ItemStack for every block, so stop as soon as the tool left the hand
        // (otherwise a broken tool would keep triggering the break path and remove other identical stacks).
        if (!player.getInventory().getItemInMainHand().isSimilar(tool)) {
            return;
        }
        ItemMeta meta = tool.getItemMeta();
        if (!(meta instanceof org.bukkit.inventory.meta.Damageable damageable) || damageable.isUnbreakable()) {
            return;
        }
        int unbreaking = level(tool, HoeUpgrade.DURABILITY);
        if (unbreaking > 0 && ThreadLocalRandom.current().nextInt(unbreaking + 1) != 0) {
            return;
        }
        int maxDamage = damageable.hasMaxDamage()
                ? damageable.getMaxDamage() : tool.getType().getMaxDurability();
        int nextDamage = HoeMasteryMath.nextDamage(damageable.getDamage(), maxDamage);
        if (nextDamage == HoeMasteryMath.BROKEN) {
            player.getInventory().setItemInMainHand(null);
            player.getWorld().playSound(player.getLocation(), org.bukkit.Sound.ENTITY_ITEM_BREAK, 0.8f, 1.0f);
            return;
        }
        if (nextDamage == damageable.getDamage()) {
            return;
        }
        damageable.setDamage(nextDamage);
        tool.setItemMeta(meta);
    }

    private void addEfficiencyDrops(List<ItemStack> drops, int level) {
        int chance = HoeMasteryMath.efficiencyChance(level);
        if (chance == 0) {
            return;
        }
        List<ItemStack> bonusDrops = new ArrayList<>();
        for (ItemStack drop : drops) {
            if (ThreadLocalRandom.current().nextInt(100) < chance) {
                bonusDrops.add(drop.clone());
            }
        }
        drops.addAll(bonusDrops);
    }

    private void addExtraDrops(List<ItemStack> drops, int level) {
        if (level <= 0) {
            return;
        }
        double dropChance = extraDropChance(level) / 100.0;
        List<ItemStack> bonusDrops = new ArrayList<>();
        for (ItemStack drop : drops) {
            if (ThreadLocalRandom.current().nextDouble() < dropChance) {
                bonusDrops.add(drop.clone());
            }
        }
        drops.addAll(bonusDrops);
    }

    private double extraDropChance(int level) {
        return itemConfig(HoeUpgrade.EXTRA_DROP).getDoubleList("chances").get(level - 1);
    }

    private String formatChance(double chance) {
        return DisplayNumberFormat.format(chance);
    }

    private void deliverDrops(Player player, Block block, ItemStack tool, List<ItemStack> drops) {
        if (level(tool, HoeUpgrade.TELEKINESIS) > 0) {
            for (ItemStack drop : drops) {
                Map<Integer, ItemStack> overflow = player.getInventory().addItem(drop);
                overflow.values().forEach(leftover -> block.getWorld().dropItemNaturally(
                        block.getLocation().add(0.5, 0.5, 0.5), leftover));
            }
        } else {
            drops.forEach(drop -> block.getWorld().dropItemNaturally(
                    block.getLocation().add(0.5, 0.5, 0.5), drop));
        }
    }

    private void open(Player player, int hotbarSlot) {
        ItemStack tool = player.getInventory().getItem(hotbarSlot);
        if (!isHoe(tool)) {
            messages.send(player, "hoe-not-held");
            return;
        }
        if (hasActiveUpgrades(tool)) {
            updateToolLore(tool);
        }
        Holder holder = new Holder(hotbarSlot);
        holder.inventory = Bukkit.createInventory(
                holder, config.getInt("menu.rows") * 9, messages.parseComponent(config.getString("menu.title")));
        fill(holder.inventory);
        for (HoeUpgrade upgrade : HoeUpgrade.values()) {
            holder.inventory.setItem(itemConfig(upgrade).getInt("slot"), upgradeItem(tool, upgrade));
        }
        holder.inventory.setItem(config.getInt("menu.back-slot"), backItem());
        player.openInventory(holder.inventory);
    }

    private void upgrade(Player player, Holder holder, HoeUpgrade upgrade) {
        ItemStack tool = player.getInventory().getItem(holder.hotbarSlot);
        if (!isHoe(tool)) {
            player.closeInventory();
            messages.send(player, "hoe-not-held");
            return;
        }
        ConfigurationSection item = itemConfig(upgrade);
        int currentLevel = level(tool, upgrade);
        int maxLevel = item.getInt("max-level");
        if (currentLevel >= maxLevel) {
            messages.send(player, "hoe-upgrade-max-level");
            return;
        }
        BigDecimal mineral = cost(item.getDouble("base-mineral-cost"), item.getDouble("cost-multiplier"), currentLevel);
        BigDecimal vegetal = cost(item.getDouble("base-vegetal-cost"), item.getDouble("cost-multiplier"), currentLevel);
        try {
            if (!essence.spend(player.getUniqueId(), mineral, vegetal)) {
                messages.send(player, "hoe-upgrade-insufficient", Map.of(
                        "mineral", essence.format(mineral), "vegetal", essence.format(vegetal)));
                return;
            }
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE,
                    "Could not save hoe upgrade purchase for " + player.getUniqueId() + ".", exception);
            messages.send(player, "hoe-upgrade-save-failed");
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
        messages.send(player, "hoe-upgrade-success", Map.of(
                "upgrade", messages.text("hoe-ui.upgrade-" + upgrade.path()),
                "level", Integer.toString(nextLevel)));
    }

    private ItemStack upgradeItem(ItemStack tool, HoeUpgrade upgrade) {
        ConfigurationSection item = itemConfig(upgrade);
        int level = level(tool, upgrade);
        int maxLevel = item.getInt("max-level");
        boolean maxed = level >= maxLevel;
        BigDecimal mineral = cost(item.getDouble("base-mineral-cost"), item.getDouble("cost-multiplier"), level);
        BigDecimal vegetal = cost(item.getDouble("base-vegetal-cost"), item.getDouble("cost-multiplier"), level);
        String chance = switch (upgrade) {
            case EFFICIENCY -> Integer.toString(HoeMasteryMath.efficiencyChance(level));
            case EXTRA_DROP -> formatChance(extraDropChance(Math.max(1, level)));
            default -> "0";
        };
        String area = upgrade == HoeUpgrade.AREA
                ? Integer.toString(HoeMasteryMath.areaSize(level)) : "1";
        String title = replace(item.getString("display-name", ""), Map.of(
                "%level%", Integer.toString(level), "%max%", Integer.toString(maxLevel),
                "%chance%", chance, "%area%", area));
        String costLine = replace(config.getString("menu.status.cost"), Map.of(
                "%mineral%", essence.format(mineral), "%vegetal%", essence.format(vegetal)));
        String status = config.getString(maxed ? "menu.status.max-level" : "menu.status.available");
        List<Component> lore = item.getStringList("lore").stream()
                .filter(line -> !maxed || !line.contains("%cost%"))
                .map(line -> replace(line, Map.of(
                        "%level%", Integer.toString(level), "%max%", Integer.toString(maxLevel),
                        "%chance%", chance, "%area%", area, "%cost%", costLine, "%status%", status)))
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
        for (HoeUpgrade upgrade : HoeUpgrade.values()) {
            int current = level(tool, upgrade);
            if (current == 0) {
                continue;
            }
            ConfigurationSection upgradeConfig = itemConfig(upgrade);
            upgradeLines.add(messages.parseComponent(replace(config.getString("menu.active-line"), Map.of(
                    "%name%", messages.text("hoe-ui.upgrade-" + upgrade.path()),
                    "%level%", Integer.toString(current),
                    "%max%", Integer.toString(upgradeConfig.getInt("max-level"))))));
            List<String> descriptions = upgradeConfig.getStringList("active-description");
            if (descriptions.isEmpty()) {
                if (upgrade == HoeUpgrade.EFFICIENCY) {
                    descriptions = List.of(config.getString("menu.active-chance-line"));
                } else if (upgrade == HoeUpgrade.AREA) {
                    descriptions = List.of(config.getString("menu.active-area-line"));
                }
            }
            String chance = switch (upgrade) {
                case EFFICIENCY -> Integer.toString(HoeMasteryMath.efficiencyChance(current));
                case EXTRA_DROP -> formatChance(extraDropChance(current));
                default -> "";
            };
            Map<String, String> descriptionValues = Map.of(
                    "%level%", Integer.toString(current),
                    "%max%", Integer.toString(upgradeConfig.getInt("max-level")),
                    "%chance%", chance,
                    "%area%", upgrade == HoeUpgrade.AREA
                            ? Integer.toString(HoeMasteryMath.areaSize(current)) : "");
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
        if (level(tool, HoeUpgrade.EFFICIENCY) > 0 || level(tool, HoeUpgrade.EXTRA_DROP) > 0) {
            meta.setEnchantmentGlintOverride(true);
        }
        tool.setItemMeta(meta);
    }

    private boolean hasActiveUpgrades(ItemStack tool) {
        for (HoeUpgrade upgrade : HoeUpgrade.values()) {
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

    private int level(ItemStack tool, HoeUpgrade upgrade) {
        ItemMeta meta = tool.getItemMeta();
        Integer stored = meta.getPersistentDataContainer().get(levelKeys[upgrade.ordinal()], PersistentDataType.INTEGER);
        int value = stored == null && upgrade.isEnchantment()
                ? meta.getEnchantLevel(upgrade.enchantment()) : stored == null ? 0 : stored;
        return Math.max(0, Math.min(itemConfig(upgrade).getInt("max-level"), value));
    }

    private boolean isHoe(ItemStack item) {
        return item != null && item.getType().name().endsWith("_HOE");
    }

    private boolean isMature(Block block) {
        if (!HoeMasteryMath.isSupportedCrop(block.getType()) || !(block.getBlockData() instanceof Ageable ageable)) {
            return false;
        }
        return HoeMasteryMath.isMature(block.getType(), ageable.getAge(), ageable.getMaximumAge());
    }

    private ConfigurationSection itemConfig(HoeUpgrade upgrade) {
        return config.getConfigurationSection("items." + upgrade.path());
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

    private void validate(YamlConfiguration loaded) {
        ConfigurationSection menu = loaded.getConfigurationSection("menu");
        int rows = menu == null ? 0 : menu.getInt("rows");
        Material panel = menu == null ? null : Material.matchMaterial(menu.getString("panel", ""));
        Material backMaterial = menu == null ? null : Material.matchMaterial(menu.getString("back-material", ""));
        int backSlot = menu == null ? -1 : menu.getInt("back-slot", -1);
        if (menu == null || rows < 3 || rows > 6 || panel == null || !panel.isItem()
                || backMaterial == null || !backMaterial.isItem() || backSlot < 0 || backSlot >= rows * 9) {
            throw new IllegalArgumentException("mastery/hoes.yml menu settings are invalid.");
        }
        Set<Integer> slots = new HashSet<>();
        for (HoeUpgrade upgrade : HoeUpgrade.values()) {
            if (upgrade.isEnchantment() && upgrade.enchantment() == null) {
                throw new IllegalArgumentException("A required enchantment is missing from the registry: " + upgrade + ".");
            }
            ConfigurationSection item = loaded.getConfigurationSection("items." + upgrade.path());
            Material material = item == null ? null : Material.matchMaterial(item.getString("material", ""));
            int max = item == null ? 0 : item.getInt("max-level");
            double mineral = item == null ? 0 : item.getDouble("base-mineral-cost", Double.NaN);
            double vegetal = item == null ? 0 : item.getDouble("base-vegetal-cost", Double.NaN);
            double multiplier = item == null ? 0 : item.getDouble("cost-multiplier", Double.NaN);
            int slot = item == null ? -1 : item.getInt("slot", -1);
            int expectedMax = switch (upgrade) {
                case EFFICIENCY, DURABILITY, EXTRA_DROP -> 10;
                case REPAIR, TELEKINESIS -> 1;
                case AREA -> 4;
            };
            if (item == null || material == null || !material.isItem() || slot < 0 || slot >= rows * 9
                    || slot == backSlot || !slots.add(slot) || max != expectedMax
                    || !Double.isFinite(mineral) || mineral <= 0 || !Double.isFinite(vegetal) || vegetal <= 0
                    || !Double.isFinite(multiplier) || multiplier < 1 || item.getStringList("lore").isEmpty()) {
                throw new IllegalArgumentException("mastery/hoes.yml items." + upgrade.path() + " contains invalid settings.");
            }
            if (upgrade == HoeUpgrade.EXTRA_DROP) {
                List<Double> chances = item.getDoubleList("chances");
                if (chances.size() != max
                        || chances.stream().anyMatch(value -> !Double.isFinite(value) || value <= 0 || value > 100)
                        || !isIncreasing(chances)) {
                    throw new IllegalArgumentException(
                            "mastery/hoes.yml items.extra-drop.chances must increase from 0 to 100.");
                }
            }
        }
        if (menu.getString("title") == null || menu.getString("back-name") == null
                || menu.getString("active-header") == null || menu.getString("active-line") == null
                || menu.getString("active-chance-line") == null || menu.getString("active-area-line") == null
                || menu.getString("status.cost") == null || menu.getString("status.available") == null
                || menu.getString("status.max-level") == null) {
            throw new IllegalArgumentException("mastery/hoes.yml menu text is incomplete.");
        }
    }
}
