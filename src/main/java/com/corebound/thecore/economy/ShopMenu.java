package com.corebound.thecore.economy;

import com.corebound.thecore.message.Messages;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class ShopMenu implements Listener {
    private enum View { SECTIONS, ITEMS, QUANTITY, STACKS }

    private static final class Holder implements InventoryHolder {
        private Inventory inventory;
        private final View view;
        private final String section;
        private final String itemId;
        private final int amount;
        private final boolean selling;
        private final int page;

        private Holder(View view, String section, String itemId, int amount, boolean selling, int page) {
            this.view = view;
            this.section = section;
            this.itemId = itemId;
            this.amount = amount;
            this.selling = selling;
            this.page = page;
        }

        @Override public Inventory getInventory() { return inventory; }
    }

    private final EconomyService economy;
    private final Messages messages;

    public ShopMenu(EconomyService economy, Messages messages) {
        this.economy = economy;
        this.messages = messages;
    }

    public void open(Player player) {
        YamlConfiguration config = economy.sectionConfig();
        Holder holder = new Holder(View.SECTIONS, null, null, 1, false, 0);
        holder.inventory = Bukkit.createInventory(holder, config.getInt("size", 54), component(config.getString("title", "Shop")));
        setPanels(holder.inventory, config.getConfigurationSection("panels"));
        for (EconomyService.ShopSection section : economy.sections()) {
            ItemStack icon = new ItemStack(section.material());
            ItemMeta meta = icon.getItemMeta();
            meta.displayName(Messages.parse(section.displayName()));
            meta.lore(section.lore().stream().map(Messages::parse).toList());
            icon.setItemMeta(meta);
            if (section.slot() >= 0 && section.slot() < holder.inventory.getSize()) holder.inventory.setItem(section.slot(), icon);
        }
        ConfigurationSection close = config.getConfigurationSection("close");
        if (close != null) {
            int slot = close.getInt("slot", 40);
            if (slot >= 0 && slot < holder.inventory.getSize()) {
                holder.inventory.setItem(slot, namedItem(material(close.getString("material", "ARROW")),
                        close.getString("display-name", "<red>Close"), close.getStringList("lore")));
            }
        }
        player.openInventory(holder.inventory);
    }

    private void setPanels(Inventory inventory, ConfigurationSection panels) {
        if (panels == null) return;
        for (String key : panels.getKeys(false)) {
            ConfigurationSection panel = panels.getConfigurationSection(key);
            if (panel == null) continue;
            ItemStack item = namedItem(material(panel.getString("material", "GRAY_STAINED_GLASS_PANE")),
                    panel.getString("display-name", " "), panel.getStringList("lore"));
            for (int slot : panel.getIntegerList("slots")) {
                if (slot >= 0 && slot < inventory.getSize()) inventory.setItem(slot, item.clone());
            }
        }
    }

    private void openItems(Player player, String section) {
        openItems(player, section, 0);
    }

    private void openItems(Player player, String section, int page) {
        YamlConfiguration layout = economy.layoutConfig();
        YamlConfiguration sections = economy.sectionConfig();
        String sectionName = sections.getString("sections." + section + ".display-name", section);
        String title = layout.getString("section.title", "Shop: <section>").replace("<section>", sectionName);
        int size = layout.getInt("section.size", 54);
        if (size < 18 || size > 54 || size % 9 != 0) size = 54;
        int contentSlots = size - 9;
        List<EconomyService.ShopItem> sectionItems = economy.items().values().stream()
                .filter(item -> item.section().equals(section))
                .sorted(java.util.Comparator.comparingInt(EconomyService.ShopItem::slot)
                        .thenComparing(EconomyService.ShopItem::id))
                .toList();
        int pages = pageCount(sectionItems.size(), contentSlots);
        int currentPage = Math.max(0, Math.min(page, pages - 1));
        Holder holder = new Holder(View.ITEMS, section, null, 1, false, currentPage);
        holder.inventory = Bukkit.createInventory(holder, size, component(title));
        int start = currentPage * contentSlots;
        int end = Math.min(start + contentSlots, sectionItems.size());
        for (int index = start; index < end; index++) {
            EconomyService.ShopItem item = sectionItems.get(index);
            ItemStack icon = new ItemStack(item.material());
            ItemMeta meta = icon.getItemMeta();
            if (!item.displayName().isBlank()) meta.displayName(Messages.parse(item.displayName()));
            List<Component> lore = new ArrayList<>(item.lore().stream().map(Messages::parse).toList());
            lore.addAll(priceLore(item));
            meta.lore(lore);
            icon.setItemMeta(meta);
            holder.inventory.setItem(index - start, icon);
        }
        int[] controls = sectionControls(layout, size);
        int previousSlot = controls[0];
        int indicatorSlot = controls[1];
        int backSlot = controls[2];
        int nextSlot = controls[3];
        set(holder, previousSlot, namedItem(material(layout.getString("section.previous-material", "ARROW")),
                messages.legacy("shop-page-previous"), List.of()));
        set(holder, indicatorSlot, namedItem(material(layout.getString("section.page-indicator-material", "PAPER")),
                messages.formatText("shop-page-indicator", Map.of("page", Integer.toString(currentPage + 1),
                        "pages", Integer.toString(pages))), List.of()));
        set(holder, nextSlot, namedItem(material(layout.getString("section.next-material", "ARROW")),
                messages.legacy("shop-page-next"), List.of()));
        set(holder, backSlot, namedItem(material(layout.getString("section.back-material", "ARROW")),
                layout.getString("section.back-name", messages.legacy("shop-page-back")), List.of()));
        player.openInventory(holder.inventory);
    }

    static int pageCount(int itemCount, int contentSlots) {
        if (itemCount < 0 || contentSlots < 1) throw new IllegalArgumentException("Invalid shop pagination size.");
        return Math.max(1, (itemCount + contentSlots - 1) / contentSlots);
    }

    private int[] sectionControls(YamlConfiguration layout, int size) {
        int rowStart = size - 9;
        List<Integer> usedSlots = new ArrayList<>();
        int previous = controlSlot(layout, "section.previous-slot", rowStart, rowStart, size, usedSlots);
        int indicator = controlSlot(layout, "section.page-indicator-slot", rowStart + 3,
                rowStart, size, usedSlots);
        int back = controlSlot(layout, "section.back-slot", rowStart + 4, rowStart, size, usedSlots);
        int next = controlSlot(layout, "section.next-slot", rowStart + 8, rowStart, size, usedSlots);
        return new int[] {previous, indicator, back, next};
    }

    private int controlSlot(YamlConfiguration layout, String path, int fallback, int rowStart, int size,
            List<Integer> usedSlots) {
        int slot = layout.getInt(path, fallback);
        if (slot < rowStart || slot >= size || usedSlots.contains(slot)) {
            slot = fallback;
            while (usedSlots.contains(slot) && slot < size) slot++;
            if (slot >= size) {
                slot = rowStart;
                while (usedSlots.contains(slot)) slot++;
            }
        }
        usedSlots.add(slot);
        return slot;
    }

    private List<Component> priceLore(EconomyService.ShopItem item) {
        DynamicPriceMath.TradePrices current = economy.tradePrices(item);
        DynamicPriceMath.TradePrices baseline = DynamicPriceMath.tradePrices(item.basePrice(), item.basePrice(),
                economy.minimumMultiplier(), economy.maximumMultiplier(), economy.tradeSpread());
        BigDecimal marketChange = DynamicPriceMath.percentageChange(item.basePrice(), current.market());
        Map<String, String> values = Map.of(
                "base_buy", EconomyFormat.format(baseline.buy()),
                "base_sell", EconomyFormat.format(baseline.sell()),
                "buy", EconomyFormat.format(current.buy()),
                "buy_fluctuation", fluctuation(DynamicPriceMath.percentageChange(baseline.buy(), current.buy())),
                "sell", EconomyFormat.format(current.sell()),
                "sell_fluctuation", fluctuation(DynamicPriceMath.percentageChange(baseline.sell(), current.sell())));
        List<Component> lore = new ArrayList<>(List.of(
                Messages.parse(messages.formatText("shop-item-base-buy-lore", values)),
                Messages.parse(messages.formatText("shop-item-base-sell-lore", values)),
                Messages.parse(messages.formatText("shop-item-buy-price-lore", values)),
                Messages.parse(messages.formatText("shop-item-sell-price-lore", values))));
        if (marketChange.signum() > 0) {
            lore.add(Messages.parse(messages.legacy("shop-market-demand")));
        } else if (marketChange.signum() < 0) {
            lore.add(Messages.parse(messages.legacy("shop-market-offer")));
        }
        return lore;
    }

    private String fluctuation(BigDecimal percentage) {
        BigDecimal rounded = percentage.setScale(1, java.math.RoundingMode.HALF_UP);
        return (rounded.signum() > 0 ? "+" : "") + rounded.toPlainString() + "%";
    }

    private void openQuantity(Player player, EconomyService.ShopItem item, int amount) {
        openQuantity(player, item, amount, false);
    }

    private void openQuantity(Player player, EconomyService.ShopItem item, int amount, boolean selling) {
        YamlConfiguration layout = economy.layoutConfig();
        int selectedAmount = selling ? Math.max(0, amount) : clamp(amount, item);
        Holder holder = new Holder(View.QUANTITY, item.section(), item.id(), selectedAmount, selling, 0);
        holder.inventory = Bukkit.createInventory(holder, layout.getInt("quantity.size", 54),
                component(layout.getString("quantity.title", "Choose quantity")));
        setPanels(holder.inventory, layout.getConfigurationSection("quantity.panels"));
        ItemStack display = new ItemStack(item.material(), Math.max(1,
                Math.min(Math.max(1, holder.amount), item.material().getMaxStackSize())));
        ItemMeta displayMeta = display.getItemMeta();
        if (!item.displayName().isBlank()) displayMeta.displayName(Messages.parse(item.displayName()));
        List<Component> displayLore = new ArrayList<>(item.lore().stream().map(Messages::parse).toList());
        if (selling) {
            displayLore.add(Messages.parse(messages.formatText("shop-sell-amount-lore",
                    Map.of("amount", Integer.toString(holder.amount)))));
            displayLore.add(Messages.parse(messages.formatText("shop-total-price-lore",
                    Map.of("price", EconomyFormat.format(economy.totalSellPrice(item, holder.amount))))));
        } else {
            displayLore.add(Messages.parse(layout.getString("quantity.amount-name", "Quantity: <amount>")
                    .replace("<amount>", Integer.toString(holder.amount))));
            displayLore.add(Messages.parse(layout.getString("quantity.price-lore", "Total: <price>")
                    .replace("<price>", EconomyFormat.format(economy.totalBuyPrice(item, holder.amount)))));
        }
        displayMeta.lore(displayLore);
        display.setItemMeta(displayMeta);
        set(holder, layout.getInt("quantity.item-slot", 22), display);

        if (!selling) {
            for (int step : new int[] {64, 32, 16, 1}) {
                String key = "decrease-" + step + "-slot";
                if (layout.contains("quantity." + key)) set(holder, layout.getInt("quantity." + key), namedItem(Material.RED_STAINED_GLASS_PANE,
                        layout.getString("quantity.decrease-name", "<red>-<amount>").replace("<amount>", Integer.toString(step)), List.of()));
            }
            for (int step : new int[] {1, 16, 32, 64}) {
                String key = "increase-" + step + "-slot";
                if (layout.contains("quantity." + key)) set(holder, layout.getInt("quantity." + key), namedItem(Material.LIME_STAINED_GLASS_PANE,
                        layout.getString("quantity.increase-name", "<green>+<amount>").replace("<amount>", Integer.toString(step)), List.of()));
            }
            set(holder, layout.getInt("quantity.stacks-slot", 31), namedItem(
                    material(layout.getString("quantity.stacks-material", "BARREL")),
                    layout.getString("quantity.stacks-name", "<aqua>Choose stacks of 64"), List.of()));
            set(holder, layout.getInt("quantity.buy-slot", 39), namedItem(
                    material(layout.getString("quantity.buy-material", "LIME_CONCRETE")),
                    layout.getString("quantity.buy-name", "<green>Buy"),
                    List.of(layout.getString("quantity.buy-lore", "<gray>Total: <gold><price>")
                            .replace("<price>", EconomyFormat.format(economy.totalBuyPrice(item, holder.amount))))));
        } else {
            set(holder, layout.getInt("quantity.buy-slot", 39), namedItem(
                    holder.amount > 0 ? Material.GOLD_INGOT : Material.BARRIER,
                    messages.legacy(holder.amount > 0 ? "shop-sell-all-name" : "shop-sell-none-name"),
                    List.of(messages.formatText("shop-total-price-lore", Map.of("price",
                            EconomyFormat.format(economy.totalSellPrice(item, holder.amount)))))));
        }
        set(holder, layout.getInt("quantity.cancel-slot", 41), namedItem(
                material(layout.getString("quantity.cancel-material", "REDSTONE_BLOCK")),
                layout.getString("quantity.cancel-name", "<red>Cancel"), List.of()));
        set(holder, layout.getInt("quantity.close-slot", 49), namedItem(
                material(layout.getString("quantity.close-material", "ARROW")),
                layout.getString("quantity.close-name", "<red>Close"), layout.getStringList("quantity.close-lore")));
        player.openInventory(holder.inventory);
    }

    private void openStacks(Player player, EconomyService.ShopItem item, int returnAmount) {
        YamlConfiguration layout = economy.layoutConfig();
        Holder holder = new Holder(View.STACKS, item.section(), item.id(), clamp(returnAmount, item), false, 0);
        holder.inventory = Bukkit.createInventory(holder, layout.getInt("stacks.size", 18),
                component(layout.getString("stacks.title", "Choose stacks")));
        setPanels(holder.inventory, layout.getConfigurationSection("stacks.panels"));
        List<Integer> slots = layout.getIntegerList("stacks.slots");
        for (int stacks = 1; stacks <= 9 && stacks <= slots.size(); stacks++) {
            int amount = stacks * item.stackSize();
            String name = layout.getString("stacks.stack-name", "<yellow><stacks> stack(s) - <amount> items")
                    .replace("<stacks>", Integer.toString(stacks)).replace("<amount>", Integer.toString(amount));
            String price = EconomyFormat.format(economy.totalBuyPrice(item, amount));
            int displayedStacks = Math.min(stacks, item.material().getMaxStackSize());
            ItemStack icon = new ItemStack(item.material(), displayedStacks);
            ItemMeta meta = icon.getItemMeta();
            if (!item.displayName().isBlank()) meta.displayName(Messages.parse(item.displayName()));
            List<Component> lore = new ArrayList<>(item.lore().stream().map(Messages::parse).toList());
            lore.add(Messages.parse(name));
            lore.add(Messages.parse(messages.formatText("shop-total-price-lore", Map.of("price", price))));
            meta.lore(lore);
            icon.setItemMeta(meta);
            set(holder, slots.get(stacks - 1), icon);
        }
        set(holder, layout.getInt("stacks.cancel-slot", 13), namedItem(
                material(layout.getString("stacks.cancel-material", "ARROW")),
                layout.getString("stacks.cancel-name", "<yellow>Back"), List.of()));
        player.openInventory(holder.inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getView().getTopInventory().getHolder(false) instanceof Holder holder)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getRawSlot();
        YamlConfiguration layout = economy.layoutConfig();
        if (holder.view != View.ITEMS && event.getClick() != ClickType.LEFT) return;
        switch (holder.view) {
            case SECTIONS -> {
                ConfigurationSection close = economy.sectionConfig().getConfigurationSection("close");
                if (close != null && slot == close.getInt("slot", 40)) {
                    player.closeInventory();
                    return;
                }
                economy.sections().stream().filter(section -> section.slot() == slot).findFirst()
                        .ifPresent(section -> openItems(player, section.id()));
            }
            case ITEMS -> {
                int[] controls = sectionControls(layout, holder.inventory.getSize());
                if (event.getClick() == ClickType.LEFT && slot == controls[0]) {
                    openItems(player, holder.section, Math.max(0, holder.page - 1));
                    return;
                }
                if (event.getClick() == ClickType.LEFT && slot == controls[2]) {
                    open(player);
                    return;
                }
                if (event.getClick() == ClickType.LEFT && slot == controls[3]) {
                    openItems(player, holder.section, holder.page + 1);
                    return;
                }
                if (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT) return;
                int contentSlots = holder.inventory.getSize() - 9;
                if (slot < 0 || slot >= contentSlots) return;
                List<EconomyService.ShopItem> sectionItems = economy.items().values().stream()
                        .filter(item -> item.section().equals(holder.section))
                        .sorted(java.util.Comparator.comparingInt(EconomyService.ShopItem::slot)
                                .thenComparing(EconomyService.ShopItem::id))
                        .toList();
                int itemIndex = holder.page * contentSlots + slot;
                if (itemIndex < 0 || itemIndex >= sectionItems.size()) return;
                EconomyService.ShopItem item = sectionItems.get(itemIndex);
                if (event.getClick() == ClickType.LEFT) openQuantity(player, item, 1);
                else openQuantity(player, item, countSellable(player, item), true);
            }
            case QUANTITY -> handleQuantity(player, holder, slot, layout);
            case STACKS -> handleStacks(player, holder, slot, layout);
        }
    }

    private void handleStacks(Player player, Holder holder, int slot, YamlConfiguration layout) {
        EconomyService.ShopItem item = economy.item(holder.itemId);
        if (item == null) { player.closeInventory(); return; }
        if (slot == layout.getInt("stacks.cancel-slot", 13)) { openQuantity(player, item, holder.amount); return; }
        int index = layout.getIntegerList("stacks.slots").indexOf(slot);
        if (index >= 0 && index < 9) buy(player, item, (index + 1) * item.stackSize());
    }

    private void handleQuantity(Player player, Holder holder, int slot, YamlConfiguration layout) {
        EconomyService.ShopItem item = economy.item(holder.itemId);
        if (item == null) { player.closeInventory(); return; }
        if (slot == layout.getInt("quantity.close-slot", 49)) { player.closeInventory(); return; }
        if (slot == layout.getInt("quantity.cancel-slot", 41)) { openItems(player, holder.section); return; }
        if (holder.selling) {
            if (slot == layout.getInt("quantity.buy-slot", 39) && holder.amount > 0) sell(player, item, holder.amount);
            return;
        }
        if (slot == layout.getInt("quantity.stacks-slot", 31)) { openStacks(player, item, holder.amount); return; }
        if (slot == layout.getInt("quantity.buy-slot", 39)) { buy(player, item, holder.amount); return; }
        for (int step : new int[] {64, 32, 16, 1}) {
            if (slot == layout.getInt("quantity.decrease-" + step + "-slot", -1)) {
                openQuantity(player, item, Math.max(1, holder.amount - step)); return;
            }
        }
        for (int step : new int[] {1, 16, 32, 64}) {
            if (slot == layout.getInt("quantity.increase-" + step + "-slot", -1)) {
                openQuantity(player, item, Math.min(item.stackSize() * 9, holder.amount + step)); return;
            }
        }
    }

    private void notifyPurchase(Player player, EconomyService.ShopItem item, int amount, BigDecimal cost) {
        Component itemName = item.displayName().isBlank()
                ? Component.translatable(item.material().translationKey())
                : Messages.parse(item.displayName());
        Component message = messages.format("shop-purchased", Map.of(
                "amount", Component.text(amount), "item", itemName,
                "price", Component.text(EconomyFormat.format(cost))));
        player.sendMessage(messages.component("prefix").append(message));
    }

    private void notifySale(Player player, EconomyService.ShopItem item, int amount, BigDecimal proceeds) {
        Component itemName = item.displayName().isBlank()
                ? Component.translatable(item.material().translationKey())
                : Messages.parse(item.displayName());
        Component message = messages.format("shop-sold", Map.of(
                "amount", Component.text(amount), "item", itemName,
                "price", Component.text(EconomyFormat.format(proceeds))));
        player.sendMessage(messages.component("prefix").append(message));
    }

    private void buy(Player player, EconomyService.ShopItem item, int amount) {
        if (available(player, item.material()) < amount) {
            messages.send(player, "shop-inventory-full");
            return;
        }
        try {
            BigDecimal cost = economy.totalBuyPrice(item, amount);
            if (!economy.purchase(player.getUniqueId(), item, amount)) {
                messages.send(player, "shop-insufficient", Map.of("price", EconomyFormat.format(cost)));
                return;
            }
            int remaining = amount;
            while (remaining > 0) {
                int stack = Math.min(remaining, item.material().getMaxStackSize());
                player.getInventory().addItem(new ItemStack(item.material(), stack));
                remaining -= stack;
            }
            notifyPurchase(player, item, amount, cost);
            openItems(player, item.section());
        } catch (IOException | IllegalArgumentException exception) {
            player.sendMessage(messages.component("economy-save-failed"));
        }
    }

    private void sell(Player player, EconomyService.ShopItem item, int amount) {
        int available = countSellable(player, item);
        if (available != amount || amount < 1) {
            openQuantity(player, item, available, true);
            return;
        }
        try {
            BigDecimal proceeds = economy.totalSellPrice(item, amount);
            if (!economy.sell(player.getUniqueId(), item, amount)) return;
            removeSellable(player, item, amount);
            notifySale(player, item, amount, proceeds);
            openItems(player, item.section());
        } catch (IOException | IllegalArgumentException exception) {
            player.sendMessage(messages.component("economy-save-failed"));
        }
    }

    private int available(Player player, Material material) {
        int available = 0;
        int max = material.getMaxStackSize();
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack == null || stack.getType().isAir()) available += max;
            else if (stack.getType() == material) available += Math.max(0, max - stack.getAmount());
        }
        return available;
    }

    private int countSellable(Player player, EconomyService.ShopItem item) {
        ItemStack template = new ItemStack(item.material());
        int count = 0;
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack != null && stack.isSimilar(template)) count += stack.getAmount();
        }
        return count;
    }

    private void removeSellable(Player player, EconomyService.ShopItem item, int amount) {
        ItemStack template = new ItemStack(item.material());
        ItemStack[] contents = player.getInventory().getStorageContents();
        int remaining = amount;
        for (int index = 0; index < contents.length && remaining > 0; index++) {
            ItemStack stack = contents[index];
            if (stack == null || !stack.isSimilar(template)) continue;
            int removed = Math.min(remaining, stack.getAmount());
            stack.setAmount(stack.getAmount() - removed);
            if (stack.getAmount() <= 0) contents[index] = null;
            remaining -= removed;
        }
        player.getInventory().setStorageContents(contents);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Holder) event.setCancelled(true);
    }

    private void set(Holder holder, int slot, ItemStack item) {
        if (slot >= 0 && slot < holder.inventory.getSize()) holder.inventory.setItem(slot, item);
    }

    private ItemStack namedItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Messages.parse(name));
        meta.lore(lore.stream().map(Messages::parse).toList());
        item.setItemMeta(meta);
        return item;
    }

    private Component component(String text) { return Messages.parse(text); }
    private Material material(String name) {
        Material material = Material.matchMaterial(name);
        return material == null || !material.isItem() ? Material.BARRIER : material;
    }
    private int clamp(int amount, EconomyService.ShopItem item) {
        return Math.max(1, Math.min(item.stackSize() * 9, amount));
    }
}
