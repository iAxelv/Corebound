package com.corebound.thecore.command;

import com.corebound.thecore.TheCorePlugin;
import com.corebound.thecore.economy.EconomyCommandParser;
import com.corebound.thecore.economy.EconomyFormat;
import com.corebound.thecore.economy.EconomyRepository;
import com.corebound.thecore.economy.EconomyService;
import java.math.BigDecimal;
import com.corebound.thecore.gui.IslandTopMenu;
import com.corebound.thecore.gui.IslandMenuManager;
import com.corebound.thecore.gui.IslandUpgradeMenu;
import com.corebound.thecore.gui.IslandBankMenu;
import com.corebound.thecore.gui.EssenceInfoMenu;
import com.corebound.thecore.island.IslandData;
import com.corebound.thecore.island.IslandPermission;
import com.corebound.thecore.island.IslandRepository;
import com.corebound.thecore.island.IslandService;
import com.corebound.thecore.message.Messages;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class CoreCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBCOMMANDS = List.of(
            "create", "home", "visit", "invite", "accept", "open", "close",
            "settings", "members", "upgrades", "top", "delete", "leave", "kick", "ban", "unban", "bypass",
            "chat", "perms", "transfer", "promote", "demote", "setspawn", "rename", "bank", "essences", "fly", "admin");
    private final TheCorePlugin plugin;
    private final IslandService islandService;
    private final IslandRepository repository;
    private final Messages messages;
    private final IslandMenuManager menus;
    private final IslandTopMenu topMenu;
    private final IslandUpgradeMenu upgradeMenu;
    private final IslandBankMenu bankMenu;
    private final EssenceInfoMenu essenceInfoMenu;
    private final EconomyService economy;

    public CoreCommand(
            TheCorePlugin plugin,
            IslandService islandService,
            IslandRepository repository,
            Messages messages,
            IslandMenuManager menus,
            IslandTopMenu topMenu,
            IslandUpgradeMenu upgradeMenu,
            IslandBankMenu bankMenu,
            EssenceInfoMenu essenceInfoMenu,
            EconomyService economy) {
        this.plugin = plugin;
        this.islandService = islandService;
        this.repository = repository;
        this.messages = messages;
        this.menus = menus;
        this.topMenu = topMenu;
        this.upgradeMenu = upgradeMenu;
        this.bankMenu = bankMenu;
        this.essenceInfoMenu = essenceInfoMenu;
        this.economy = economy;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("core")) {
            if (!sender.hasPermission("thecore.admin")) {
                messages.send(sender, "core-no-permission");
                return true;
            }
            if (args.length > 0 && args[0].equalsIgnoreCase("eco")) {
                adminEconomy(sender, args);
                return true;
            }
            if (args.length != 1 || !args[0].equalsIgnoreCase("reload")) {
                messages.send(sender, "core-usage");
                return true;
            }
            try {
                plugin.reloadConfigurations();
                messages.send(sender, "core-reload-success");
            } catch (IOException | IllegalArgumentException exception) {
                plugin.getLogger().log(Level.SEVERE, "Could not reload Corebound configuration.", exception);
                messages.send(sender, "core-reload-failure");
            }
            return true;
        }
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player-only");
            return true;
        }
        if (args.length == 0) {
            messages.send(player, "usage");
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create" -> {
                if (args.length != 2) {
                    messages.send(player, "is-create-usage");
                } else {
                    islandService.create(player, args[1]);
                }
            }
            case "home" -> home(player, args);
            case "visit" -> visit(player, args);
            case "invite" -> invite(player, args);
            case "accept" -> accept(player, args);
            case "open" -> setOpen(player, args, true);
            case "close" -> setOpen(player, args, false);
            case "bypass" -> bypass(player, args);
            case "settings" -> openSettings(player, args);
            case "members" -> openMembers(player, args);
            case "upgrades" -> openUpgrades(player, args);
            case "top" -> openTop(player, args);
            case "delete" -> delete(player, args);
            case "leave" -> leave(player, args);
            case "kick" -> memberAction(player, args, MemberAction.KICK);
            case "ban" -> memberAction(player, args, MemberAction.BAN);
            case "unban" -> memberAction(player, args, MemberAction.UNBAN);
            case "chat" -> islandChat(player, args);
            case "perms" -> permissions(player, args);
            case "transfer" -> transfer(player, args);
            case "promote" -> changeRank(player, args, true);
            case "demote" -> changeRank(player, args, false);
            case "setspawn" -> setSpawn(player, args);
            case "rename" -> rename(player, args);
            case "bank" -> openBank(player, args);
            case "essences" -> openEssences(player, args);
            case "fly" -> toggleFly(player, args);
            case "admin" -> admin(player, args);
            default -> messages.send(player, "usage");
        }
        return true;
    }

    private void adminEconomy(CommandSender sender, String[] args) {
        if (args.length != 4) {
            messages.send(sender, "core-eco-usage");
            return;
        }
        OfflinePlayer target = Bukkit.getPlayerExact(args[2]);
        if (target == null) target = Bukkit.getOfflinePlayerIfCached(args[2]);
        if (target == null) {
            messages.send(sender, "economy-player-not-found");
            return;
        }
        final EconomyRepository.Change change;
        try {
            change = EconomyCommandParser.change(args[1]);
        } catch (IllegalArgumentException exception) {
            messages.send(sender, "core-eco-usage");
            return;
        }
        try {
            BigDecimal amount = change == EconomyRepository.Change.SET
                    ? EconomyCommandParser.nonNegativeAmount(args[3])
                    : EconomyCommandParser.amount(args[3]);
            if (change == EconomyRepository.Change.TAKE
                    && economy.balance(target.getUniqueId()).compareTo(amount) < 0) {
                messages.send(sender, "economy-insufficient");
                return;
            }
            economy.repository().change(target.getUniqueId(), amount, change, economy.startingBalance());
            messages.send(sender, "core-eco-success", Map.of("action", args[1].toLowerCase(Locale.ROOT),
                    "name", target.getName() == null ? args[2] : target.getName(),
                    "balance", EconomyFormat.format(economy.balance(target.getUniqueId()))));
        } catch (IllegalArgumentException exception) {
            messages.send(sender, "economy-invalid-amount");
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE, "Could not save player economy data.", exception);
            messages.send(sender, "economy-save-failed");
        }
    }

    private void admin(Player player, String[] args) {
        if (!player.hasPermission("thecore.admin")) {
            messages.send(player, "admin-no-permission");
            return;
        }
        if (args.length < 2) {
            messages.send(player, "is-admin-usage");
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "bypass" -> {
                if (args.length != 2) {
                    messages.send(player, "is-admin-usage");
                    return;
                }
                boolean enabled = islandService.toggleBypass(player.getUniqueId());
                messages.send(player, enabled ? "bypass-enabled" : "bypass-disabled");
            }
            case "join" -> adminJoin(player, args);
            case "delete" -> adminDelete(player, args);
            case "transfer" -> adminTransfer(player, args);
            case "kick" -> adminKick(player, args);
            case "bank" -> adminBank(player, args);
            default -> messages.send(player, "is-admin-usage");
        }
    }

    private void adminJoin(Player actor, String[] args) {
        if (args.length != 4) {
            messages.send(actor, "is-admin-usage");
            return;
        }
        IslandData island = repository.byName(args[2]).orElse(null);
        if (island == null) {
            messages.send(actor, "island-not-found");
            return;
        }
        OfflinePlayer target = cachedOrOnlinePlayer(args[3]);
        if (target == null) {
            messages.send(actor, "admin-player-not-found");
            return;
        }
        UUID targetId = target.getUniqueId();
        if (targetId.equals(island.owner()) || island.members().containsKey(targetId)) {
            messages.send(actor, "invite-already-member");
            return;
        }
        if (island.bannedPlayers().contains(targetId)) {
            messages.send(actor, "invite-banned");
            return;
        }
        Optional<IslandData> currentIsland = repository.forPlayer(targetId);
        if (currentIsland.isPresent() && !currentIsland.get().owner().equals(island.owner())) {
            messages.send(actor, "invite-has-island");
            return;
        }
        try {
            repository.replace(island.withMember(targetId, true, System.currentTimeMillis())
                    .withCoop(targetId, false));
        } catch (IOException exception) {
            saveFailure(actor, island, exception);
            return;
        }
        String targetName = Optional.ofNullable(target.getName()).orElse(args[3]);
        Player onlineTarget = Bukkit.getPlayer(targetId);
        if (onlineTarget != null) {
            messages.send(onlineTarget, "admin-joined-target", Map.of("island", island.name()));
        }
        messages.send(actor, "admin-join-success", Map.of("player", targetName, "island", island.name()));
    }

    private void adminDelete(Player player, String[] args) {
        if (args.length != 3) {
            messages.send(player, "is-admin-usage");
            return;
        }
        IslandData island = repository.byName(args[2]).orElse(null);
        if (island == null) {
            messages.send(player, "island-not-found");
            return;
        }
        menus.openAdminDeleteConfirmation(player, island);
        messages.send(player, "delete-confirm-opened");
    }

    private void adminTransfer(Player player, String[] args) {
        if (args.length != 4) {
            messages.send(player, "is-admin-usage");
            return;
        }
        IslandData island = repository.byName(args[2]).orElse(null);
        if (island == null) {
            messages.send(player, "island-not-found");
            return;
        }
        OfflinePlayer target = cachedOrOnlinePlayer(args[3]);
        if (target == null) {
            messages.send(player, "admin-player-not-found");
            return;
        }
        if (target.getUniqueId().equals(island.owner()) || island.bannedPlayers().contains(target.getUniqueId())) {
            messages.send(player, "transfer-invalid-target");
            return;
        }
        menus.openAdminTransferConfirmation(player, island, target.getUniqueId());
        messages.send(player, "transfer-confirm-opened");
    }

    private void adminKick(Player player, String[] args) {
        if (args.length != 4) {
            messages.send(player, "is-admin-usage");
            return;
        }
        IslandData island = repository.byName(args[2]).orElse(null);
        if (island == null) {
            messages.send(player, "island-not-found");
            return;
        }
        UUID targetId = resolvePlayerId(args[3], island);
        if (targetId == null || !island.members().containsKey(targetId)) {
            messages.send(player, "member-not-found");
            return;
        }
        if (targetId.equals(island.owner())) {
            messages.send(player, "member-cannot-kick-owner");
            return;
        }
        IslandData updated = island.withMember(targetId, false, 0).withCoop(targetId, false);
        try {
            repository.replace(updated);
        } catch (IOException exception) {
            saveFailure(player, island, exception);
            return;
        }
        islandService.clearIslandChat(targetId);
        islandService.cancelInvite(targetId, island.owner());
        String targetName = Optional.ofNullable(Bukkit.getOfflinePlayer(targetId).getName()).orElse(args[3]);
        Map<String, String> replacements = Map.of(
                "target", targetName,
                "island", island.name(),
                "actor", player.getName());
        islandService.broadcastIslandMessage(updated, player.getUniqueId(), "island-member-kicked", replacements);
        Player onlineTarget = Bukkit.getPlayer(targetId);
        boolean eject = onlineTarget != null && islandService.islandAt(onlineTarget.getLocation())
                .filter(current -> current.owner().equals(island.owner())).isPresent();
        if (eject) {
            islandService.ejectFromIsland(onlineTarget, island, "member-kicked-target", replacements);
        } else if (onlineTarget != null) {
            messages.send(onlineTarget, "member-kicked-target", replacements);
        }
        messages.send(player, "admin-kick-success", Map.of("player", targetName, "island", island.name()));
    }

    private void adminBank(Player player, String[] args) {
        if (args.length != 3) {
            messages.send(player, "is-admin-usage");
            return;
        }
        IslandData island = repository.byName(args[2]).orElse(null);
        if (island == null) {
            messages.send(player, "island-not-found");
            return;
        }
        bankMenu.openAdmin(player, island);
    }

    private OfflinePlayer cachedOrOnlinePlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        return online != null ? online : Bukkit.getOfflinePlayerIfCached(name);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("core")) {
            if (!sender.hasPermission("thecore.admin")) return List.of();
            if (args.length == 1) {
                return List.of("reload", "eco").stream()
                        .filter(option -> option.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("eco")) {
                return List.of("give", "take", "set", "remove").stream()
                        .filter(option -> option.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
            }
            if (args.length == 3 && args[0].equalsIgnoreCase("eco")) {
                return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                        .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
            }
            return List.of();
        }
        if (args.length == 1) {
            return SUBCOMMANDS.stream()
                    .filter(option -> option.startsWith(args[0].toLowerCase(Locale.ROOT)))
                    .toList();
        }
        if (args[0].equalsIgnoreCase("admin")) {
            if (!sender.hasPermission("thecore.admin")) return List.of();
            if (args.length == 2) {
                return List.of("bypass", "join", "delete", "transfer", "kick", "bank").stream()
                        .filter(option -> option.startsWith(args[1].toLowerCase(Locale.ROOT)))
                        .toList();
            }
            String operation = args[1].toLowerCase(Locale.ROOT);
            if (args.length == 3 && List.of("join", "delete", "transfer", "kick", "bank").contains(operation)) {
                return islandService.allIslands().stream()
                        .map(IslandData::name)
                        .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(args[2].toLowerCase(Locale.ROOT)))
                        .toList();
            }
            if (args.length == 4 && operation.equals("join")) {
                return onlinePlayerNames(args[3]);
            }
            if (args.length == 4 && (operation.equals("transfer") || operation.equals("kick"))) {
                IslandData island = repository.byName(args[2]).orElse(null);
                if (island == null) return List.of();
                if (operation.equals("kick")) {
                    return island.members().keySet().stream()
                            .map(Bukkit::getOfflinePlayer)
                            .map(OfflinePlayer::getName)
                            .filter(java.util.Objects::nonNull)
                            .filter(name -> name.toLowerCase(Locale.ROOT)
                                    .startsWith(args[3].toLowerCase(Locale.ROOT)))
                            .toList();
                }
                return onlinePlayerNames(args[3]);
            }
            return List.of();
        }
        if (args.length == 2 && List.of("invite", "kick", "ban", "unban").contains(
                args[0].toLowerCase(Locale.ROOT))) {
            return Bukkit.getOnlinePlayers().stream()
                    .map(player -> player.getName())
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT)))
                    .toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("accept") && sender instanceof Player player) {
            return islandService.pendingInviterNames(player.getUniqueId()).stream()
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT)))
                    .toList();
        }
        if (args.length == 2 && List.of("transfer", "promote", "demote", "perms").contains(
                args[0].toLowerCase(Locale.ROOT)) && sender instanceof Player player) {
            return islandService.islandForMember(player.getUniqueId()).stream()
                    .flatMap(island -> island.members().keySet().stream())
                    .map(id -> Bukkit.getOfflinePlayer(id).getName())
                    .filter(java.util.Objects::nonNull)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT)))
                    .toList();
        }
        return List.of();
    }

    private List<String> onlinePlayerNames(String prefix) {
        return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT)))
                .toList();
    }

    private void openBank(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "usage");
            return;
        }
        IslandData island = islandService.islandForMember(player.getUniqueId()).orElse(null);
        if (island == null) {
            messages.send(player, "island-not-created");
            return;
        }
        bankMenu.open(player, island);
    }

    private void openEssences(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "usage");
            return;
        }
        IslandData island = islandService.islandForMember(player.getUniqueId()).orElse(null);
        if (island == null) {
            messages.send(player, "essence-island-required");
            return;
        }
        essenceInfoMenu.open(player, island);
    }

    private void home(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "usage");
            return;
        }
        Optional<IslandData> island = repository.forPlayer(player.getUniqueId());
        if (island.isEmpty()) {
            messages.send(player, "island-not-created");
        } else if (islandService.teleportHome(player, island.get())) {
            messages.send(player, "teleported-home");
        } else {
            messages.send(player, "teleport-failed");
        }
    }

    private void visit(Player player, String[] args) {
        if (args.length != 2) {
            messages.send(player, "usage");
            return;
        }
        Optional<IslandData> island = repository.byName(args[1]);
        if (island.isEmpty()) {
            island = repository.all().stream()
                    .filter(data -> args[1].equalsIgnoreCase(
                            Optional.ofNullable(Bukkit.getOfflinePlayer(data.owner()).getName()).orElse("")))
                    .findFirst();
        }
        if (island.isEmpty()) {
            messages.send(player, "island-not-found");
            return;
        }
        IslandData destination = island.get();
        UUID playerId = player.getUniqueId();
        if (islandService.isDeleting(destination.owner())) {
            messages.send(player, "island-being-deleted");
            return;
        }
        if (destination.bannedPlayers().contains(playerId)) {
            messages.send(player, "island-banned");
            return;
        }
        if (!destination.open()
                && !destination.owner().equals(playerId)
                && !destination.members().containsKey(playerId)
                && !destination.coops().contains(playerId)
                && !islandService.hasBypass(playerId)) {
            messages.send(player, "island-closed");
            return;
        }
        if (!islandService.teleport(player, destination)) {
            messages.send(player, "teleport-failed");
            return;
        }
        String ownerName = Optional.ofNullable(Bukkit.getOfflinePlayer(destination.owner()).getName())
                .orElse(destination.name());
        messages.send(player, "teleported-visit", Map.of("name", ownerName));
    }

    private void invite(Player player, String[] args) {
        if (args.length != 2) {
            messages.send(player, "invite-usage");
            return;
        }
        IslandData island = islandWithPermission(player, IslandPermission.INVITE);
        if (island == null) {
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            messages.send(player, "invite-player-not-found");
            return;
        }
        if (target.getUniqueId().equals(player.getUniqueId())) {
            messages.send(player, "invite-already-member");
            return;
        }
        islandService.invite(player, target, island);
    }

    private void accept(Player player, String[] args) {
        if (args.length != 2) {
            messages.send(player, "accept-usage");
            return;
        }
        islandService.acceptInvite(player, args[1]);
    }

    private void setOpen(Player player, String[] args, boolean open) {
        if (args.length != 1) {
            messages.send(player, "usage");
            return;
        }
        IslandData island = islandWithPermission(player, IslandPermission.OPEN_CLOSE);
        if (island == null) {
            return;
        }
        if (island.open() == open) {
            messages.send(player, open ? "island-already-open" : "island-already-closed");
            return;
        }
        try {
            repository.replace(island.withOpen(open));
        } catch (IOException exception) {
            saveFailure(player, island, exception);
            return;
        }
        islandService.broadcastIslandMessage(island, player.getUniqueId(),
                open ? "island-opened-broadcast" : "island-closed-broadcast",
                Map.of("actor", player.getName()));
        if (!open) {
            islandService.ejectVisitors(island);
        }
        messages.send(player, open ? "island-opened" : "island-closed-by-owner");
    }

    private void bypass(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "usage");
        } else if (!player.hasPermission("thecore.bypass")) {
            messages.send(player, "bypass-no-permission");
        } else {
            boolean enabled = islandService.toggleBypass(player.getUniqueId());
            messages.send(player, enabled ? "bypass-enabled" : "bypass-disabled");
        }
    }

    private void openSettings(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "usage");
            return;
        }
        Optional<IslandData> island = islandService.islandForMember(player.getUniqueId());
        if (island.isEmpty()) {
            messages.send(player, "island-not-created");
            return;
        }
        if (!island.get().hasPermission(player.getUniqueId(), IslandPermission.SETTINGS)) {
            messages.send(player, "island-permission-denied");
            return;
        }
        menus.openSettings(player, island.get());
    }

    private void openMembers(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "usage");
            return;
        }
        Optional<IslandData> island = repository.forPlayer(player.getUniqueId());
        if (island.isEmpty()) {
            messages.send(player, "island-not-created");
        } else {
            menus.openMembers(player, island.get(), 0);
        }
    }

    private void openTop(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "usage");
            return;
        }
        topMenu.open(player);
    }

    private void openUpgrades(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "usage");
            return;
        }
        IslandData island = islandWithPermission(player, IslandPermission.MANAGE_UPGRADES);
        if (island != null) {
            upgradeMenu.open(player, island);
        }
    }

    private void delete(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "usage");
            return;
        }
        IslandData island = islandWithPermission(player, IslandPermission.DELETE);
        if (island != null) {
            menus.openDeleteConfirmation(player, island);
            messages.send(player, "delete-confirm-opened");
        }
    }

    private void leave(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "leave-usage");
            return;
        }
        islandService.leaveIsland(player);
    }

    private void toggleFly(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "fly-usage");
            return;
        }
        islandService.toggleIslandFlight(player);
    }

    private void islandChat(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "usage");
            return;
        }
        islandService.toggleIslandChat(player);
    }

    private void permissions(Player player, String[] args) {
        if (args.length > 2) {
            messages.send(player, "usage");
            return;
        }
        IslandData island = islandWithPermission(player, IslandPermission.MANAGE_PERMS);
        if (island == null) {
            return;
        }
        UUID target = null;
        if (args.length == 2) {
            target = resolvePlayerId(args[1], island);
            if (target == null || !island.members().containsKey(target)) {
                messages.send(player, "island-member-not-found");
                return;
            }
        }
        menus.openPermissions(player, island, target);
    }

    private void transfer(Player player, String[] args) {
        if (args.length != 2) {
            messages.send(player, "transfer-usage");
            return;
        }
        IslandData island = ownedIsland(player);
        if (island == null) {
            return;
        }
        UUID target = resolvePlayerId(args[1], island);
        if (target == null || !island.members().containsKey(target)) {
            messages.send(player, "transfer-invalid-target");
            return;
        }
        menus.openTransferConfirmation(player, island, target);
        messages.send(player, "transfer-confirm-opened");
    }

    private void changeRank(Player player, String[] args, boolean promote) {
        if (args.length != 2) {
            messages.send(player, "rank-command-usage");
            return;
        }
        IslandData island = islandWithPermission(player, IslandPermission.PROMOTE);
        if (island == null) {
            return;
        }
        UUID target = resolvePlayerId(args[1], island);
        if (target == null || !island.members().containsKey(target)) {
            messages.send(player, "island-member-not-found");
            return;
        }
        islandService.changeMemberRank(player, island, target, promote);
    }

    private void setSpawn(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "usage");
            return;
        }
        IslandData island = islandWithPermission(player, IslandPermission.SET_SPAWN);
        if (island != null) {
            islandService.setSpawn(player, island);
        }
    }

    private void rename(Player player, String[] args) {
        if (args.length != 2) {
            messages.send(player, "rename-usage");
            return;
        }
        IslandData island = islandWithPermission(player, IslandPermission.RENAME);
        if (island != null) {
            islandService.renameIsland(player, island, args[1]);
        }
    }

    private enum MemberAction {
        KICK,
        BAN,
        UNBAN
    }

    private void memberAction(Player player, String[] args, MemberAction action) {
        if (args.length != 2) {
            messages.send(player, "member-usage");
            return;
        }
        IslandData island = islandWithPermission(player, IslandPermission.KICK_USERS);
        if (island == null) {
            return;
        }
        UUID targetId = resolvePlayerId(args[1], island);
        if (targetId == null && action == MemberAction.BAN
                && args[1].matches("[A-Za-z0-9_]{3,16}")) {
            OfflinePlayer cachedPlayer = Bukkit.getOfflinePlayerIfCached(args[1]);
            if (cachedPlayer != null) {
                targetId = cachedPlayer.getUniqueId();
            }
        }
        if (targetId == null) {
            messages.send(player, "member-not-found");
            return;
        }
        if (targetId.equals(island.owner())) {
            messages.send(player, action == MemberAction.BAN ? "member-cannot-ban-owner" : "member-cannot-kick-owner");
            return;
        }
        if (targetId.equals(player.getUniqueId())) {
            messages.send(player, "member-self-action");
            return;
        }
        if (island.members().containsKey(targetId)
                && island.rank(player.getUniqueId()).level() <= island.rank(targetId).level()) {
            messages.send(player, "rank-action-higher-only");
            return;
        }
        if (action == MemberAction.KICK && !island.members().containsKey(targetId)) {
            messages.send(player, "member-not-found");
            return;
        }
        if (action == MemberAction.UNBAN && !island.bannedPlayers().contains(targetId)) {
            messages.send(player, "member-not-banned");
            return;
        }
        IslandData updated = switch (action) {
                case KICK -> island.withMember(targetId, false, 0).withCoop(targetId, false);
                case BAN -> island.withBanned(targetId, true);
                case UNBAN -> island.withBanned(targetId, false);
        };
        try {
            repository.replace(updated);
        } catch (IOException exception) {
            saveFailure(player, island, exception);
            return;
        }
        if (action == MemberAction.BAN) {
            islandService.cancelInvite(targetId, island.owner());
        }
        if (action == MemberAction.KICK || action == MemberAction.BAN) {
            islandService.clearIslandChat(targetId);
        }
        Player targetPlayer = Bukkit.getPlayer(targetId);
        String targetName = targetPlayer == null ? args[1] : targetPlayer.getName();
        String targetMessageKey = switch (action) {
            case KICK -> "member-kicked-target";
            case BAN -> "member-banned-target";
            case UNBAN -> "member-unbanned-target";
        };
        Map<String, String> actionReplacements = Map.of(
                "target", targetName,
                "island", island.name(),
                "actor", player.getName());
        islandService.broadcastIslandMessage(updated, player.getUniqueId(), switch (action) {
            case KICK -> "island-member-kicked";
            case BAN -> "island-member-banned";
            case UNBAN -> "island-member-unbanned";
        }, actionReplacements);
        boolean ejectTarget = targetPlayer != null
                && (action == MemberAction.KICK || action == MemberAction.BAN)
                && islandService.islandAt(targetPlayer.getLocation())
                        .filter(current -> current.owner().equals(island.owner()))
                        .isPresent();
        if (action == MemberAction.KICK || action == MemberAction.BAN) {
            if (ejectTarget) {
                islandService.ejectFromIsland(targetPlayer, island, targetMessageKey, actionReplacements);
            }
        }
        if (targetPlayer != null && !ejectTarget) {
            messages.send(targetPlayer, targetMessageKey, actionReplacements);
        }
        messages.send(player, switch (action) {
            case KICK -> "member-kicked";
            case BAN -> "member-banned";
            case UNBAN -> "member-unbanned";
        }, Map.of("name", targetName));
    }

    private UUID resolvePlayerId(String name, IslandData island) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online.getUniqueId();
        }
        List<UUID> known = new ArrayList<>();
        known.addAll(island.members().keySet());
        known.addAll(island.coops());
        known.addAll(island.bannedPlayers());
        return known.stream()
                .filter(id -> name.equalsIgnoreCase(
                        Optional.ofNullable(Bukkit.getOfflinePlayer(id).getName()).orElse("")))
                .findFirst()
                .orElseGet(() -> {
                    if (island.bannedPlayers().stream().anyMatch(id -> id.toString().equalsIgnoreCase(name))) {
                        return UUID.fromString(name);
                    }
                    return null;
                });
    }

    private IslandData ownedIsland(Player player) {
        Optional<IslandData> island = repository.byOwner(player.getUniqueId());
        if (island.isEmpty()) {
            messages.send(player, repository.byMember(player.getUniqueId()).isPresent()
                    ? "members-owner-only"
                    : "island-not-created");
            return null;
        }
        return island.get();
    }

    private IslandData islandWithPermission(Player player, IslandPermission permission) {
        Optional<IslandData> island = islandService.islandForMember(player.getUniqueId());
        if (island.isEmpty()) {
            messages.send(player, "island-not-created");
            return null;
        }
        if (!island.get().hasPermission(player.getUniqueId(), permission)) {
            messages.send(player, "island-permission-denied");
            return null;
        }
        return island.get();
    }

    private void saveFailure(Player player, IslandData island, IOException exception) {
        plugin.getLogger().severe("Could not save island '" + island.name() + "': " + exception.getMessage());
        messages.send(player, "data-save-failed");
    }
}
