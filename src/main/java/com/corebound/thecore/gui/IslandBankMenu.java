package com.corebound.thecore.gui;

import com.corebound.thecore.island.IslandBankMath;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.TextDecoration;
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
        private Inventory inventory;

        private BankHolder(UUID islandOwner) {
            this.islandOwner = islandOwner;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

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
        int rows = Math.max(1, Math.min(6, config.getInt("rows", 3)));
        BankHolder holder = new BankHolder(island.owner());
        holder.inventory = Bukkit.createInventory(
                holder, rows * 9, messages.parseComponent(config.getString("title", "Island Bank")));
        var bank = bankService.bank(island);
        long now = System.currentTimeMillis();
        Map<String, String> values = Map.of(
                "%balance%", bankService.format(bank.balance()),
                "%interest%", IslandBankMath.format(new BigDecimal(config.getString("interest-percent", "0"))),
                "%time%", IslandBankMath.remaining(now, bankService.nextInterestAt(island)));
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
        player.openInventory(holder.inventory);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof BankHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getRawSlot() < 0
                || event.getRawSlot() >= event.getView().getTopInventory().getSize()) {
            return;
        }
        IslandData island = islands.islandForMember(player.getUniqueId())
                .filter(current -> current.owner().equals(holder.islandOwner))
                .orElse(null);
        if (island == null) {
            player.closeInventory();
            messages.send(player, "island-not-created");
            return;
        }
        Action action = actionAt(event.getRawSlot());
        if (action == null) {
            return;
        }
        boolean deposit = action == Action.DEPOSIT_CUSTOM || action == Action.DEPOSIT_ALL
                || action == Action.DEPOSIT_HALF;
        IslandPermission permission = deposit ? IslandPermission.BANK_DEPOSIT : IslandPermission.BANK_WITHDRAW;
        if (!island.hasPermission(player.getUniqueId(), permission)) {
            messages.send(player, "island-permission-denied");
            return;
        }
        if (action == Action.DEPOSIT_CUSTOM || action == Action.WITHDRAW_CUSTOM) {
            openAmountDialog(player, island, deposit);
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
            bankService.transfer(player, island, deposit, amount);
            open(player, island);
        } catch (java.io.IOException exception) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Could not read wallet for bank transfer.", exception);
            messages.send(player, "bank-transfer-failed");
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof BankHolder) {
            event.setCancelled(true);
        }
    }

    private void openAmountDialog(Player player, IslandData island, boolean deposit) {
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
                            task -> submitAmount(clicker, island, deposit, raw), null);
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

    private void submitAmount(Player player, IslandData island, boolean deposit, String input) {
        if (input == null || input.isBlank()) {
            messages.send(player, "bank-invalid-amount");
            return;
        }
        BigDecimal amount;
        try {
            amount = EconomyCommandParser.amount(input.trim());
        } catch (IllegalArgumentException exception) {
            messages.send(player, "bank-invalid-amount");
            open(player, island);
            return;
        }
        IslandData current = islands.islandForMember(player.getUniqueId())
                .filter(candidate -> candidate.owner().equals(island.owner()))
                .orElse(null);
        if (current == null) {
            messages.send(player, "island-not-created");
            return;
        }
        bankService.transfer(player, current, deposit, amount);
        open(player, current);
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

    private void setItem(Inventory inventory, ConfigurationSection section, String name, List<String> lore) {
        int slot = section.getInt("slot", -1);
        Material material = Material.matchMaterial(section.getString("material", "PAPER"));
        if (slot < 0 || slot >= inventory.getSize() || material == null) {
            return;
        }
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(text(name));
        meta.lore(lore.stream().map(this::text).toList());
        item.setItemMeta(meta);
        inventory.setItem(slot, item);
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
