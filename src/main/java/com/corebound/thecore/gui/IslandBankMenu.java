package com.corebound.thecore.gui;

import com.corebound.thecore.island.IslandBankMath;
import com.corebound.thecore.island.IslandBankRepository;
import com.corebound.thecore.island.IslandBankService;
import com.corebound.thecore.island.IslandData;
import com.corebound.thecore.island.IslandPermission;
import com.corebound.thecore.island.IslandService;
import com.corebound.thecore.message.Messages;
import com.corebound.thecore.config.ConfigFiles;
import com.corebound.thecore.economy.EconomyCommandParser;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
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
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.plugin.java.JavaPlugin;

public final class IslandBankMenu implements Listener {
    private enum Action {
        DEPOSIT_CUSTOM,
        DEPOSIT_ALL,
        DEPOSIT_HALF,
        WITHDRAW_CUSTOM,
        WITHDRAW_ALL,
        WITHDRAW_HALF
    }

    private static final class BankHolder implements InventoryHolder {
        private final UUID islandOwner;
        private final boolean admin;
        private Inventory inventory;

        private BankHolder(UUID islandOwner, boolean admin) {
            this.islandOwner = islandOwner;
            this.admin = admin;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final class HistoryHolder implements InventoryHolder {
        private final UUID islandOwner;
        private final boolean admin;
        private final int page;
        private Inventory inventory;

        private HistoryHolder(UUID islandOwner, boolean admin, int page) {
            this.islandOwner = islandOwner;
            this.admin = admin;
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final DateTimeFormatter HISTORY_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")
            .withZone(ZoneId.systemDefault());
    private static final int HISTORY_PAGE_SIZE = 45;

    private final JavaPlugin plugin;
    private final IslandService islands;
    private final IslandBankService bankService;
    private final Messages messages;
    private YamlConfiguration config;

    public IslandBankMenu(
            JavaPlugin plugin, IslandService islands, IslandBankService bankService, Messages messages) {
        this.plugin = plugin;
        this.islands = islands;
        this.bankService = bankService;
        this.messages = messages;
        reload();
    }

    public void reload() {
        config = ConfigFiles.load(
                plugin.getDataFolder().toPath().resolve("is/bank.yml").toFile(),
                plugin.getResource("is/bank.yml"));
        messages.localize(config);
    }

    public void open(Player player, IslandData island) {
        open(player, island, false);
    }

    public void openAdmin(Player player, IslandData island) {
        if (!player.hasPermission("thecore.admin")) {
            messages.send(player, "admin-no-permission");
            return;
        }
        open(player, island, true);
    }

    private void open(Player player, IslandData island, boolean admin) {
        int rows = Math.max(1, Math.min(6, config.getInt("rows", 5)));
        BankHolder holder = new BankHolder(island.owner(), admin);
        holder.inventory = Bukkit.createInventory(
                holder, rows * 9, messages.parseComponent(config.getString("title", "Island Bank")));
        var bank = bankService.bank(island);
        long now = System.currentTimeMillis();
        Map<String, String> values = Map.of(
                "%balance%", bankService.format(bank.balance()),
                "%interest%", IslandBankMath.format(new BigDecimal(config.getString("interest-percent", "0"))),
                "%time%", IslandBankMath.remaining(now, bankService.nextInterestAt(island)));

        setFiller(holder.inventory);
        Set<Integer> reservedSlots = reservedSlots(holder.inventory.getSize());
        setPanels(holder.inventory, "panels", values, reservedSlots);
        setPanels(holder.inventory, "decoration", values, reservedSlots);

        ConfigurationSection items = config.getConfigurationSection("items");
        if (items != null) {
            for (String key : items.getKeys(false)) {
                ConfigurationSection item = items.getConfigurationSection(key);
                if (item == null) {
                    continue;
                }
                List<String> lore = item.getStringList("lore").stream()
                        .map(line -> replace(line, values))
                        .toList();
                String name = replace(item.getString("display-name", ""), values);
                setItem(holder.inventory, item, name, lore);
            }
        }
        setCloseItem(holder.inventory, values);
        player.openInventory(holder.inventory);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder(false) instanceof HistoryHolder history) {
            event.setCancelled(true);
            handleHistoryClick(event, history);
            return;
        }
        if (!(event.getInventory().getHolder(false) instanceof BankHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getRawSlot() < 0
                || event.getRawSlot() >= event.getView().getTopInventory().getSize()) {
            return;
        }
        if (event.getRawSlot() == config.getInt("close.slot", 40)) {
            player.closeInventory();
            return;
        }
        if (holder.admin && !player.hasPermission("thecore.admin")) {
            player.closeInventory();
            messages.send(player, "admin-no-permission");
            return;
        }
        IslandData island = holder.admin
                ? islands.allIslands().stream()
                        .filter(current -> current.owner().equals(holder.islandOwner))
                        .findFirst().orElse(null)
                : islands.islandForMember(player.getUniqueId())
                        .filter(current -> current.owner().equals(holder.islandOwner))
                        .orElse(null);
        if (island == null) {
            player.closeInventory();
            messages.send(player, holder.admin ? "island-not-found" : "island-not-created");
            return;
        }
        if (event.getRawSlot() == config.getInt("items.balance.slot", 22)) {
            openHistory(player, island, holder.admin, 0);
            return;
        }
        Action action = actionAt(event.getRawSlot());
        if (action == null) {
            return;
        }
        boolean deposit = action == Action.DEPOSIT_CUSTOM || action == Action.DEPOSIT_ALL
                || action == Action.DEPOSIT_HALF;
        IslandPermission permission = deposit ? IslandPermission.BANK_DEPOSIT : IslandPermission.BANK_WITHDRAW;
        if (!holder.admin && !island.hasPermission(player.getUniqueId(), permission)) {
            messages.send(player, "island-permission-denied");
            return;
        }
        if (action == Action.DEPOSIT_CUSTOM || action == Action.WITHDRAW_CUSTOM) {
            openAmountDialog(player, island, deposit, holder.admin);
            return;
        }
        try {
            BigDecimal amount = switch (action) {
                case DEPOSIT_ALL -> bankService.walletBalance(player.getUniqueId());
                case DEPOSIT_HALF -> IslandBankMath.half(bankService.walletBalance(player.getUniqueId()));
                case WITHDRAW_ALL -> bankService.bank(island).balance();
                case WITHDRAW_HALF -> IslandBankMath.half(bankService.bank(island).balance());
                default -> BigDecimal.ZERO;
            };
            if (holder.admin) {
                bankService.transferAdmin(player, island, deposit, amount);
            } else {
                bankService.transfer(player, island, deposit, amount);
            }
            open(player, island, holder.admin);
        } catch (java.io.IOException exception) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Could not read wallet for bank transfer.", exception);
            messages.send(player, "bank-transfer-failed");
        }
    }

    private void handleHistoryClick(InventoryClickEvent event, HistoryHolder holder) {
        if (!(event.getWhoClicked() instanceof Player player) || event.getRawSlot() < 0
                || event.getRawSlot() >= event.getView().getTopInventory().getSize()) {
            return;
        }
        if (holder.admin && !player.hasPermission("thecore.admin")) {
            player.closeInventory();
            messages.send(player, "admin-no-permission");
            return;
        }
        IslandData island = holder.admin
                ? islands.allIslands().stream()
                        .filter(current -> current.owner().equals(holder.islandOwner))
                        .findFirst().orElse(null)
                : islands.islandForMember(player.getUniqueId())
                        .filter(current -> current.owner().equals(holder.islandOwner))
                        .orElse(null);
        if (island == null) {
            player.closeInventory();
            messages.send(player, holder.admin ? "island-not-found" : "island-not-created");
            return;
        }
        int slot = event.getRawSlot();
        if (slot == 49) {
            open(player, island, holder.admin);
        } else if (slot == 45 && holder.page > 0) {
            openHistory(player, island, holder.admin, holder.page - 1);
        } else if (slot == 53
                && (holder.page + 1) * HISTORY_PAGE_SIZE < bankService.transactions(island).size()) {
            openHistory(player, island, holder.admin, holder.page + 1);
        }
    }

    private void openHistory(Player player, IslandData island, boolean admin, int requestedPage) {
        List<IslandBankRepository.Transaction> history = bankService.transactions(island);
        int pageCount = Math.max(1, (history.size() + HISTORY_PAGE_SIZE - 1) / HISTORY_PAGE_SIZE);
        int page = Math.max(0, Math.min(requestedPage, pageCount - 1));
        HistoryHolder holder = new HistoryHolder(island.owner(), admin, page);
        holder.inventory = Bukkit.createInventory(holder, 54, messages.component("bank-history-title"));

        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta fillerMeta = filler.getItemMeta();
        fillerMeta.displayName(text(" "));
        filler.setItemMeta(fillerMeta);
        for (int slot = 45; slot < 54; slot++) {
            holder.inventory.setItem(slot, filler);
        }
        setHistoryControl(holder.inventory, 45, "bank-history-previous", page > 0);
        setHistoryControl(holder.inventory, 49, "bank-history-back", true);
        setHistoryControl(holder.inventory, 53, "bank-history-next", page + 1 < pageCount);

        int start = page * HISTORY_PAGE_SIZE;
        int end = Math.min(history.size(), start + HISTORY_PAGE_SIZE);
        for (int index = start; index < end; index++) {
            IslandBankRepository.Transaction transaction = history.get(index);
            holder.inventory.setItem(index - start, transactionItem(transaction));
        }
        player.openInventory(holder.inventory);
    }

    private ItemStack transactionItem(IslandBankRepository.Transaction transaction) {
        String amount = bankService.format(transaction.amount());
        String balance = bankService.format(transaction.balanceBefore());
        String date = HISTORY_DATE.format(Instant.ofEpochMilli(transaction.timestamp()));
        Material material;
        String titleKey;
        List<String> lore;
        boolean glowing = false;
        switch (transaction.type()) {
            case INTEREST -> {
                material = Material.PAPER;
                titleKey = "bank-history-interest-title";
                lore = List.of(
                        historyLine("bank-history-date", date),
                        historyLine("bank-history-earned", amount),
                        historyLine("bank-history-balance-before", balance),
                        historyLine("bank-history-interest-rate", IslandBankMath.format(transaction.interestPercent())));
            }
            case DEPOSIT -> {
                material = Material.BOOK;
                titleKey = "bank-history-deposit-title";
                lore = List.of(
                        historyLine("bank-history-amount", amount),
                        historyLine("bank-history-actor", transaction.actor()),
                        historyLine("bank-history-balance-before", balance),
                        historyLine("bank-history-date", date));
            }
            case WITHDRAWAL -> {
                material = Material.BOOK;
                titleKey = "bank-history-withdrawal-title";
                glowing = true;
                lore = List.of(
                        historyLine("bank-history-amount", amount),
                        historyLine("bank-history-actor", transaction.actor()),
                        historyLine("bank-history-balance-before", balance),
                        historyLine("bank-history-date", date));
            }
            default -> throw new IllegalStateException("Unknown bank transaction type: " + transaction.type());
        }
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(text(messages.formatText(titleKey, Map.of("amount", amount))));
        meta.lore(lore.stream().map(this::text).toList());
        if (glowing) {
            meta.addEnchant(org.bukkit.enchantments.Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
        item.setItemMeta(meta);
        return item;
    }

    private String historyLine(String key, String value) {
        return messages.formatText(key, Map.of("value", value));
    }

    private void setHistoryControl(Inventory inventory, int slot, String key, boolean enabled) {
        String displayKey = !enabled && !key.equals("bank-history-back") ? key + "-disabled" : key;
        ItemStack item = new ItemStack(Material.ARROW);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(text(messages.legacy(displayKey)));
        item.setItemMeta(meta);
        inventory.setItem(slot, item);
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof BankHolder
                || event.getInventory().getHolder(false) instanceof HistoryHolder) {
            event.setCancelled(true);
        }
    }

    private void openAmountDialog(Player player, IslandData island, boolean deposit, boolean admin) {
        final BigDecimal current;
        try {
            current = deposit
                    ? bankService.walletBalance(player.getUniqueId())
                    : bankService.bank(island).balance();
        } catch (java.io.IOException exception) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE,
                    "Could not read the balance for the bank dialog.", exception);
            messages.send(player, "bank-transfer-failed");
            return;
        }
        String formatted = bankService.format(current);
        TextDialogInput input = DialogInput.text(
                        "amount", messages.component("bank-dialog-amount-label"))
                .maxLength(32)
                .build();
        ActionButton confirm = ActionButton.builder(messages.component("bank-dialog-confirm"))
                .action(DialogAction.customClick((response, audience) -> {
                    if (!(audience instanceof Player clicker)) {
                        return;
                    }
                    String raw = response.getText("amount");
                    clicker.getScheduler().run(plugin,
                            task -> submitAmount(clicker, island, deposit, raw, admin), null);
                }, ClickCallback.Options.builder().build()))
                .build();
        ActionButton cancel = ActionButton.builder(messages.component("bank-dialog-cancel")).build();
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(messages.format("bank-dialog-title",
                                Map.of("balance", Component.text(formatted))))
                        .body(List.of(DialogBody.plainMessage(messages.format("bank-dialog-body",
                                Map.of("balance", Component.text(formatted))))))
                        .inputs(List.of(input))
                        .build())
                .type(DialogType.multiAction(List.of(confirm), cancel, 1)));
        player.showDialog(dialog);
    }

    private void submitAmount(Player player, IslandData island, boolean deposit, String input, boolean admin) {
        if (input == null || input.isBlank()) {
            messages.send(player, "bank-invalid-amount");
            return;
        }
        BigDecimal amount;
        try {
            amount = EconomyCommandParser.amount(input.trim());
        } catch (IllegalArgumentException exception) {
            messages.send(player, "bank-invalid-amount");
            open(player, island, admin);
            return;
        }
        if (admin && !player.hasPermission("thecore.admin")) {
            messages.send(player, "admin-no-permission");
            return;
        }
        IslandData current = admin
                ? islands.allIslands().stream()
                        .filter(candidate -> candidate.owner().equals(island.owner()))
                        .findFirst().orElse(null)
                : islands.islandForMember(player.getUniqueId())
                        .filter(candidate -> candidate.owner().equals(island.owner()))
                        .orElse(null);
        if (current == null) {
            messages.send(player, admin ? "island-not-found" : "island-not-created");
            return;
        }
        if (admin) {
            bankService.transferAdmin(player, current, deposit, amount);
        } else {
            bankService.transfer(player, current, deposit, amount);
        }
        open(player, current, admin);
    }

    private Action actionAt(int slot) {
        for (Action action : Action.values()) {
            String key = action.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
            if (config.getInt("items." + key + ".slot", -1) == slot) {
                return action;
            }
        }
        return null;
    }

    private void setFiller(Inventory inventory) {
        ConfigurationSection filler = config.getConfigurationSection("filler");
        if (filler == null) {
            return;
        }
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            setItem(inventory, slot, filler, filler.getString("display-name", ""),
                    filler.getStringList("lore"));
        }
    }

    private void setPanels(
            Inventory inventory, String path, Map<String, String> values, Set<Integer> reservedSlots) {
        ConfigurationSection panels = config.getConfigurationSection(path);
        if (panels == null) {
            return;
        }
        for (String key : panels.getKeys(false)) {
            ConfigurationSection panel = panels.getConfigurationSection(key);
            if (panel == null) {
                continue;
            }
            String name = replace(panel.getString("display-name", panel.getString("name", "")), values);
            List<String> lore = panel.getStringList("lore").stream()
                    .map(line -> replace(line, values))
                    .toList();
            List<Integer> slots = panel.getIntegerList("slots");
            if (slots.isEmpty() && panel.contains("slot")) {
                slots = List.of(panel.getInt("slot"));
            }
            for (int slot : slots) {
                if (slot >= 0 && slot < inventory.getSize() && !reservedSlots.contains(slot)) {
                    setItem(inventory, slot, panel, name, lore);
                }
            }
        }
    }

    private Set<Integer> reservedSlots(int inventorySize) {
        Set<Integer> slots = new HashSet<>();
        slots.add(config.getInt("close.slot", 40));
        ConfigurationSection items = config.getConfigurationSection("items");
        if (items != null) {
            for (String key : items.getKeys(false)) {
                ConfigurationSection item = items.getConfigurationSection(key);
                if (item != null) {
                    slots.add(item.getInt("slot", -1));
                }
            }
        }
        slots.removeIf(slot -> slot < 0 || slot >= inventorySize);
        return slots;
    }

    private void setCloseItem(Inventory inventory, Map<String, String> values) {
        ConfigurationSection close = config.getConfigurationSection("close");
        if (close == null) {
            return;
        }
        String name = replace(close.getString("display-name", close.getString("name", "<red>Close")), values);
        List<String> lore = close.getStringList("lore").stream()
                .map(line -> replace(line, values))
                .toList();
        setItem(inventory, close.getInt("slot", 40), close, name, lore);
    }

    private void setItem(Inventory inventory, ConfigurationSection section, String name, List<String> lore) {
        setItem(inventory, section.getInt("slot", -1), section, name, lore);
    }

    private void setItem(
            Inventory inventory, int slot, ConfigurationSection section, String name, List<String> lore) {
        Material material = panelMaterial(section);
        if (slot < 0 || slot >= inventory.getSize() || material == null) {
            return;
        }
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(text(name));
        meta.lore(lore.stream().map(this::text).toList());
        applyColor(meta, section.getString("color", ""));
        item.setItemMeta(meta);
        inventory.setItem(slot, item);
    }

    private Material panelMaterial(ConfigurationSection section) {
        String configured = section.getString("material", "PAPER");
        String color = section.getString("color", "").trim();
        if (!color.isEmpty() && !color.startsWith("#") && configured.equalsIgnoreCase("STAINED_GLASS_PANE")) {
            Material colored = Material.matchMaterial(color.toUpperCase(Locale.ROOT) + "_STAINED_GLASS_PANE");
            if (colored != null) {
                return colored;
            }
        }
        return Material.matchMaterial(configured);
    }

    private void applyColor(ItemMeta meta, String color) {
        if (color == null || !color.matches("#[0-9a-fA-F]{6}")) {
            return;
        }
        Color tint = Color.fromRGB(Integer.parseInt(color.substring(1), 16));
        if (meta instanceof LeatherArmorMeta leather) {
            leather.setColor(tint);
        } else if (meta instanceof PotionMeta potion) {
            potion.setColor(tint);
        }
    }

    private String replace(String input, Map<String, String> values) {
        String result = input;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            result = result.replace(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private Component text(String value) {
        return messages.parseComponent(value).decoration(TextDecoration.ITALIC, false);
    }
}
