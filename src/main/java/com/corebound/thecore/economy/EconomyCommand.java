package com.corebound.thecore.economy;

import com.corebound.thecore.message.Messages;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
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
            case "balance" -> balance(sender, args);
            case "pay" -> pay(sender, args);
            default -> { return false; }
        }
        return true;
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
