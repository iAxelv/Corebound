package com.corebound.thecore.economy;

import com.corebound.thecore.message.Messages;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class EconomyCommand implements CommandExecutor, TabCompleter {
    private final EconomyService economy;
    private final Messages messages;
    private final ShopMenu shop;

    public EconomyCommand(EconomyService economy, Messages messages, ShopMenu shop) {
        this.economy = economy;
        this.messages = messages;
        this.shop = shop;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "shop" -> {
                if (!(sender instanceof Player player)) messages.send(sender, "player-only");
                else shop.open(player);
            }
            case "sell" -> {
                if (!(sender instanceof Player player)) messages.send(sender, "player-only");
                else if (args.length != 0) messages.send(player, "sell-usage");
                else sellAll(player);
            }
            case "balance" -> balance(sender, args);
            case "pay" -> pay(sender, args);
            default -> { return false; }
        }
        return true;
    }

    private void sellAll(Player player) {
        List<ShopInventory.Sale> available = ShopInventory.sellable(
                List.copyOf(economy.items().values()), player.getInventory().getStorageContents());
        if (available.isEmpty()) {
            messages.send(player, "sell-no-items");
            return;
        }

        List<ShopInventory.Sale> sold = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        boolean transactionFailed = false;
        for (ShopInventory.Sale sale : available) {
            try {
                BigDecimal proceeds = economy.totalSellPrice(sale.item(), sale.amount());
                if (proceeds.signum() <= 0 || !economy.sell(player.getUniqueId(), sale.item(), sale.amount())) {
                    continue;
                }
                player.getInventory().setStorageContents(ShopInventory.remove(
                        player.getInventory().getStorageContents(), sale.item().material(), sale.amount()));
                sold.add(sale);
                total = total.add(proceeds);
            } catch (IOException | RuntimeException exception) {
                transactionFailed = true;
                Bukkit.getLogger().log(Level.SEVERE, "Could not complete /sell for " + player.getName() + ".", exception);
                break;
            }
        }

        if (sold.isEmpty()) {
            messages.send(player, transactionFailed ? "economy-save-failed" : "sell-no-value");
            return;
        }
        String messageKey = transactionFailed ? "sell-partial" : "sell-success";
        Component items = Component.join(JoinConfiguration.separator(Component.text(", ")),
                sold.stream().map(sale -> {
                    Component itemName = sale.item().displayName().isBlank()
                            ? Component.translatable(sale.item().material().translationKey())
                            : Messages.parse(sale.item().displayName());
                    return Component.text(sale.amount() + "x ").append(itemName);
                }).toList());
        Component message = messages.format(messageKey, Map.of(
                "items", items,
                "total", Component.text(EconomyFormat.format(total))));
        player.sendMessage(messages.component("prefix").append(message));
    }

    private void balance(CommandSender sender, String[] args) {
        if (args.length > 1) { messages.send(sender, "balance-usage"); return; }
        OfflinePlayer target;
        if (args.length == 0) {
            if (!(sender instanceof Player player)) { messages.send(sender, "player-only"); return; }
            target = player;
        } else {
            if (!sender.hasPermission("thecore.economy.balance.others")
                    && !sender.hasPermission("thecore.admin")) {
                messages.send(sender, "balance-no-permission");
                return;
            }
            target = resolve(args[0]);
            if (target == null) { messages.send(sender, "economy-player-not-found"); return; }
        }
        try {
            String amount = EconomyFormat.format(economy.balance(target.getUniqueId()));
            String name = target.getName() == null ? args.length == 0 ? sender.getName() : args[0] : target.getName();
            messages.send(sender, args.length == 0 ? "balance-self" : "balance-other",
                    Map.of("name", name, "balance", amount));
        } catch (IOException exception) {
            logFailure("balance", exception);
            messages.send(sender, "economy-save-failed");
        }
    }

    private void pay(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) { messages.send(sender, "player-only"); return; }
        if (args.length != 2) { messages.send(sender, "pay-usage"); return; }
        OfflinePlayer target = Bukkit.getPlayerExact(args[0]);
        if (target == null) target = Bukkit.getOfflinePlayerIfCached(args[0]);
        if (target == null) { messages.send(player, "pay-player-not-found"); return; }
        if (target.getUniqueId().equals(player.getUniqueId())) { messages.send(player, "pay-self"); return; }
        final java.math.BigDecimal amount;
        try { amount = EconomyCommandParser.amount(args[1]); }
        catch (IllegalArgumentException exception) { messages.send(player, "economy-invalid-amount"); return; }
        try {
            if (!economy.repository().transfer(player.getUniqueId(), target.getUniqueId(), amount, economy.startingBalance())) {
                messages.send(player, "economy-insufficient"); return;
            }
            String formatted = EconomyFormat.format(amount);
            String targetName = target.getName() == null ? args[0] : target.getName();
            messages.send(player, "pay-sent", Map.of("amount", formatted, "name", targetName));
            Player onlineTarget = target.getPlayer();
            if (onlineTarget != null) {
                messages.send(onlineTarget, "pay-received", Map.of("amount", formatted, "name", player.getName()));
            }
        } catch (IOException exception) {
            logFailure("pay", exception);
            messages.send(player, "economy-save-failed");
        }
    }

    public OfflinePlayer resolve(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        return Bukkit.getOfflinePlayerIfCached(name);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("balance") && args.length == 1
                && (sender.hasPermission("thecore.economy.balance.others")
                || sender.hasPermission("thecore.admin"))) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (command.getName().equalsIgnoreCase("pay") && args.length == 1) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        return List.of();
    }

    private void logFailure(String operation, IOException exception) {
        Bukkit.getLogger().log(Level.SEVERE, "Could not persist economy during " + operation + ".", exception);
    }
}
