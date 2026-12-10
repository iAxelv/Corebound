package com.corebound.thecore.gui;

import com.corebound.thecore.incremental.EssenceService;
import com.corebound.thecore.incremental.SacrificePriceMath;
import com.corebound.thecore.island.IslandData;
import com.corebound.thecore.island.IslandService;
import com.corebound.thecore.message.Messages;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

/** Read-only island-specific view of the sacrifice prices configured in values.yml. */
public final class EssenceInfoMenu implements Listener {
    private static final String[] TYPE_KEYS = {"ores", "vegetals", "hostiles", "arboreal"};
    private static final EssenceService.Type[] TYPES = EssenceService.Type.values();
    private static final int SIZE = 54;

    private static final class Holder implements InventoryHolder {
        private final long islandIndex;
        private final EssenceService.Type type;
        private final int page;
        private Inventory inventory;

        private Holder(long islandIndex, EssenceService.Type type, int page) {
            this.islandIndex = islandIndex;
            this.type = type;
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final JavaPlugin plugin;
    private final IslandService islands;
    private final EssenceService essences;
    private final Messages messages;
    private final File typesFile;
    private final File materialsFile;
    private YamlConfiguration typesConfig;
    private YamlConfiguration materialsConfig;

    public EssenceInfoMenu(
            JavaPlugin plugin, IslandService islands, EssenceService essences, Messages messages,
            File typesFile, File materialsFile) {
        this.plugin = plugin;
        this.islands = islands;
        this.essences = essences;
        this.messages = messages;
        this.typesFile = typesFile;
        this.materialsFile = materialsFile;
        reload();
    }

    public void reload() {
        typesConfig = load(typesFile, "gui/essences/types.yml");
        materialsConfig = load(materialsFile, "gui/essences/materials.yml");
        validate();
    }

    private YamlConfiguration load(File file, String resource) {
        YamlConfiguration loaded = YamlConfiguration.loadConfiguration(file);
        InputStream input = plugin.getResource(resource);
        if (input == null) {
            throw new IllegalArgumentException("Bundled " + resource + " is missing.");
        }
        try (InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            loaded.setDefaults(YamlConfiguration.loadConfiguration(reader));
            loaded.options().copyDefaults(true);
            loaded.save(file);
            messages.localize(loaded);
            return loaded;
        } catch (IOException exception) {
            throw new IllegalArgumentException("Could not load " + resource + ".", exception);
        }
    }

    private void validate() {
        ConfigurationSection types = typesConfig.getConfigurationSection("menu.types");
        if (typesConfig.getInt("menu.rows") != 6 || types == null
                || itemMaterial(typesConfig.getString("menu.panel")) == null
                || typesConfig.getString("menu.panel-name") == null) {
            throw new IllegalArgumentException("gui/essences/types.yml menu settings are invalid.");
        }
        java.util.Set<Integer> typeSlots = new java.util.HashSet<>();
        for (String key : TYPE_KEYS) {
            ConfigurationSection type = types.getConfigurationSection(key);
            if (type == null || !typeSlots.add(type.getInt("slot", -1))
                    || !isInterior(type.getInt("slot", -1)) || itemMaterial(type.getString("material")) == null
                    || type.getString("name") == null || type.getStringList("lore").isEmpty()) {
                throw new IllegalArgumentException("gui/essences/types.yml has invalid type settings for " + key + ".");
            }
        }
        if (!isEdge(typesConfig.getInt("menu.close-slot", -1))
                || itemMaterial(typesConfig.getString("menu.close.material")) == null
                || typesConfig.getString("menu.close.name") == null) {
            throw new IllegalArgumentException("gui/essences/types.yml close settings are invalid.");
        }

        if (materialsConfig.getInt("menu.rows") != 6 || itemMaterial(materialsConfig.getString("menu.panel")) == null
                || materialsConfig.getString("menu.panel-name") == null) {
            throw new IllegalArgumentException("gui/essences/materials.yml menu settings are invalid.");
        }
        List<Integer> itemSlots = materialsConfig.getIntegerList("menu.item-slots");
        if (itemSlots.isEmpty() || itemSlots.stream().anyMatch(slot -> !isInterior(slot))
                || itemSlots.stream().distinct().count() != itemSlots.size()) {
            throw new IllegalArgumentException("gui/essences/materials.yml item slots must be unique interior slots.");
        }
        java.util.Set<Integer> controls = new java.util.HashSet<>();
        for (String key : List.of("back", "previous", "page", "next", "close")) {
            int slot = materialsConfig.getInt("menu." + key + ".slot", -1);
            String controlPath = "menu." + key;
            if (!isEdge(slot) || !controls.add(slot)
                    || itemMaterial(materialsConfig.getString(controlPath + ".material")) == null
                    || materialsConfig.getString(controlPath + ".name") == null) {
                throw new IllegalArgumentException("gui/essences/materials.yml has invalid " + key + " control.");
            }
        }
        if (typesConfig.getString("menu.title") == null || materialsConfig.getString("menu.title") == null
                || materialsConfig.getString("menu.item.name") == null
                || materialsConfig.getStringList("menu.item.lore").isEmpty()) {
            throw new IllegalArgumentException("Essence menu text is incomplete.");
        }
    }

    private boolean isInterior(int slot) {
        return slot >= 0 && slot < SIZE && slot / 9 > 0 && slot / 9 < 5 && slot % 9 > 0 && slot % 9 < 8;
    }

    private boolean isEdge(int slot) {
        return slot >= 0 && slot < SIZE && (slot / 9 == 0 || slot / 9 == 5 || slot % 9 == 0 || slot % 9 == 8);
    }

    private Material itemMaterial(String configured) {
        Material material = configured == null ? null : Material.matchMaterial(configured);
        return material != null && material.isItem() ? material : null;
    }

    public void open(Player player, IslandData island) {
        openTypes(player, island.index());
    }

    private void openTypes(Player player, long islandIndex) {
        Holder holder = new Holder(islandIndex, null, 0);
        holder.inventory = Bukkit.createInventory(holder, SIZE,
                component(typesConfig.getString("menu.title"), Map.of()));
        fill(holder.inventory, typesConfig.getString("menu.panel"), typesConfig.getString("menu.panel-name"));
        ConfigurationSection configuredTypes = typesConfig.getConfigurationSection("menu.types");
        for (int index = 0; index < TYPE_KEYS.length; index++) {
            String key = TYPE_KEYS[index];
            ConfigurationSection type = configuredTypes.getConfigurationSection(key);
            int count = essences.sacrificeValues(TYPES[index], islandIndex).size();
            ItemStack item = new ItemStack(itemMaterial(type.getString("material")));
            ItemMeta meta = item.getItemMeta();
            meta.displayName(component(type.getString("name"), Map.of()));
            meta.lore(type.getStringList("lore").stream()
                    .map(line -> component(line, Map.of("%count%", Integer.toString(count)))).toList());
            item.setItemMeta(meta);
            holder.inventory.setItem(type.getInt("slot"), item);
        }
        holder.inventory.setItem(typesConfig.getInt("menu.close-slot"), configuredItem(
                typesConfig.getConfigurationSection("menu.close"), Map.of()));
        player.openInventory(holder.inventory);
    }

    private void openMaterials(Player player, long islandIndex, EssenceService.Type type, int page) {
        List<EssenceService.SacrificeValue> values = sortByCurrentPrice(essences.sacrificeValues(type, islandIndex));
        List<Integer> slots = materialsConfig.getIntegerList("menu.item-slots");
        int pages = Math.max(1, (values.size() + slots.size() - 1) / slots.size());
        int selectedPage = Math.max(0, Math.min(page, pages - 1));
        String essenceName = messages.legacy(switch (type) {
            case ORES -> "essence.mineral-name";
            case VEGETALS -> "essence.vegetal-name";
            case HOSTILES -> "essence.hostile-name";
            case ARBOREAL -> "essence.arboreal-name";
        });
        Holder holder = new Holder(islandIndex, type, selectedPage);
        holder.inventory = Bukkit.createInventory(holder, SIZE,
                component(materialsConfig.getString("menu.title"), Map.of("%essence%", essenceName)));
        fill(holder.inventory, materialsConfig.getString("menu.panel"), materialsConfig.getString("menu.panel-name"));

        int start = selectedPage * slots.size();
        int end = Math.min(values.size(), start + slots.size());
        for (int index = start; index < end; index++) {
            EssenceService.SacrificeValue value = values.get(index);
            BigDecimal percent = SacrificePriceMath.percentageChange(value.basePrice(), value.currentPrice());
            String fluctuation = (percent.signum() > 0 ? "+" : "") + percent.toPlainString() + "%";
            Map<String, String> placeholders = Map.of(
                    "%name%", value.name(),
                    "%base%", essences.format(value.basePrice()),
                    "%current%", essences.format(value.currentPrice()),
                    "%fluctuation%", fluctuation);
            ItemStack item = new ItemStack(value.material());
            ItemMeta meta = item.getItemMeta();
            meta.displayName(component(materialsConfig.getString("menu.item.name"), placeholders));
            meta.lore(materialsConfig.getStringList("menu.item.lore").stream()
                    .map(EssenceInfoMenu::normalizeLegacyLoreLine)
                    .filter(line -> line != null)
                    .map(line -> component(line, placeholders)).toList());
            item.setItemMeta(meta);
            holder.inventory.setItem(slots.get(index - start), item);
        }

        holder.inventory.setItem(materialsConfig.getInt("menu.back.slot"), configuredItem(
                materialsConfig.getConfigurationSection("menu.back"), Map.of()));
        holder.inventory.setItem(materialsConfig.getInt("menu.previous.slot"), configuredItem(
                materialsConfig.getConfigurationSection("menu.previous"), Map.of()));
        holder.inventory.setItem(materialsConfig.getInt("menu.page.slot"), configuredItem(
                materialsConfig.getConfigurationSection("menu.page"), Map.of(
                        "%page%", Integer.toString(selectedPage + 1), "%pages%", Integer.toString(pages))));
        holder.inventory.setItem(materialsConfig.getInt("menu.next.slot"), configuredItem(
                materialsConfig.getConfigurationSection("menu.next"), Map.of()));
        holder.inventory.setItem(materialsConfig.getInt("menu.close.slot"), configuredItem(
                materialsConfig.getConfigurationSection("menu.close"), Map.of()));
        player.openInventory(holder.inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Holder holder)) {
            return;
        }
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()
                || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!isIslandMember(player, holder.islandIndex)) {
            player.closeInventory();
            messages.send(player, "essence-island-required");
            return;
        }
        int slot = event.getRawSlot();
        if (holder.type == null) {
            if (slot == typesConfig.getInt("menu.close-slot")) {
                player.closeInventory();
                return;
            }
            ConfigurationSection configuredTypes = typesConfig.getConfigurationSection("menu.types");
            for (int index = 0; index < TYPE_KEYS.length; index++) {
                if (slot == configuredTypes.getInt(TYPE_KEYS[index] + ".slot")) {
                    openMaterials(player, holder.islandIndex, TYPES[index], 0);
                    return;
                }
            }
            return;
        }
        if (slot == materialsConfig.getInt("menu.back.slot")) {
            openTypes(player, holder.islandIndex);
        } else if (slot == materialsConfig.getInt("menu.close.slot")) {
            player.closeInventory();
        } else if (slot == materialsConfig.getInt("menu.previous.slot")) {
            if (holder.page > 0) openMaterials(player, holder.islandIndex, holder.type, holder.page - 1);
        } else if (slot == materialsConfig.getInt("menu.next.slot")) {
            openMaterials(player, holder.islandIndex, holder.type, holder.page + 1);
        }
    }

    static List<EssenceService.SacrificeValue> sortByFluctuation(List<EssenceService.SacrificeValue> values) {
        return values.stream()
                .sorted(Comparator.comparing((EssenceService.SacrificeValue value) ->
                        SacrificePriceMath.percentageChange(value.basePrice(), value.currentPrice())).reversed())
                .toList();
    }

    static String normalizeLegacyLoreLine(String line) {
        String normalized = line.replaceAll("(?i)(Island market:|Mercado de la isla:|Mercado:)\\s*", "")
                .stripLeading();
        String plain = normalized.replaceAll("<[^>]+>", "").stripLeading().toLowerCase(Locale.ROOT);
        if (plain.startsWith("fluctuation:") || plain.startsWith("fluctuación:")
                || plain.startsWith("offer:") || plain.startsWith("demand:")
                || plain.startsWith("oferta:") || plain.startsWith("demanda:")
                || normalized.contains("%market%")) {
            return null;
        }
        if (normalized.contains("%current%") && !normalized.contains("%fluctuation%")) {
            normalized += " <dark_gray>(%fluctuation%)";
        }
        return normalized;
    }

    private boolean isIslandMember(Player player, long islandIndex) {
        return islands.islandForMember(player.getUniqueId()).map(IslandData::index).orElse(-1L) == islandIndex;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Holder) {
            event.setCancelled(true);
        }
    }

    private void fill(Inventory inventory, String configuredPanel, String panelName) {
        ItemStack panel = new ItemStack(itemMaterial(configuredPanel));
        ItemMeta meta = panel.getItemMeta();
        meta.displayName(component(panelName, Map.of()));
        panel.setItemMeta(meta);
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (!isInterior(slot)) inventory.setItem(slot, panel);
        }
    }

    private ItemStack configuredItem(ConfigurationSection config, Map<String, String> placeholders) {
        ItemStack item = new ItemStack(itemMaterial(config.getString("material")));
        ItemMeta meta = item.getItemMeta();
        meta.displayName(component(config.getString("name"), placeholders));
        item.setItemMeta(meta);
        return item;
    }

    private net.kyori.adventure.text.Component component(String raw, Map<String, String> placeholders) {
        String text = raw;
        for (Map.Entry<String, String> placeholder : placeholders.entrySet()) {
            text = text.replace(placeholder.getKey(), placeholder.getValue());
        }
        return messages.parseComponent(text);
    }
}
