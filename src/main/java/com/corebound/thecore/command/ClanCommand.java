package com.corebound.thecore.command;

import com.corebound.thecore.clan.ClanData;
import com.corebound.thecore.clan.ClanService;
import com.corebound.thecore.gui.ClanMenuManager;
import com.corebound.thecore.message.Messages;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class ClanCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBCOMMANDS = List.of(
            "create", "delete", "invite", "kick", "chat", "promote", "demote", "join",
            "alliance", "accept", "broke", "pvp", "pvpalliance", "members", "rename",
            "leave", "rankup", "info", "transfer", "tag");

    private final ClanService clanService;
    private final ClanMenuManager clanMenu;
    private final Messages messages;

    public ClanCommand(ClanService clanService, ClanMenuManager clanMenu, Messages messages) {
        this.clanService = clanService;
        this.clanMenu = clanMenu;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player-only");
            return true;
        }
        if (args.length == 0) {
            messages.send(player, "clan-usage");
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create" -> {
                if (args.length != 2) {
                    messages.send(player, "clan-create-usage");
                    return true;
                }
                clanService.create(player, args[1]);
            }
            case "delete" -> delete(player, args);
            case "invite" -> invite(player, args);
            case "kick" -> {
                if (args.length != 2) {
                    messages.send(player, "clan-kick-usage");
                    return true;
                }
                clanService.kick(player, args[1]);
            }
            case "chat" -> {
                if (args.length != 1) {
                    messages.send(player, "clan-usage");
                    return true;
                }
                clanService.toggleClanChat(player);
            }
            case "promote" -> changeRank(player, args, true);
            case "demote" -> changeRank(player, args, false);
            case "join" -> join(player, args);
            case "alliance" -> alliance(player, args);
            case "accept" -> accept(player, args);
            case "broke" -> broke(player, args);
            case "pvp" -> {
                if (args.length != 1) {
                    messages.send(player, "clan-usage");
                    return true;
                }
                clanService.togglePvp(player);
            }
            case "pvpalliance" -> pvpAlliance(player, args);
            case "members" -> openMembers(player, args);
            case "rename" -> rename(player, args);
            case "leave" -> {
                if (args.length != 1) {
                    messages.send(player, "clan-usage");
                    return true;
                }
                clanService.leave(player);
            }
            case "rankup" -> {
                if (args.length != 1) {
                    messages.send(player, "clan-usage");
                    return true;
                }
                clanService.rankup(player);
            }
            case "info" -> openInfo(player, args);
            case "transfer" -> transfer(player, args);
            case "tag" -> setTag(player, args);
            default -> messages.send(player, "clan-usage");
        }
        return true;
    }

    private void delete(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "clan-usage");
            return;
        }
        ClanData clan = clanService.clanOf(player.getUniqueId()).orElse(null);
        if (clan == null) {
            messages.send(player, "clan-not-in-clan");
            return;
        }
        if (!clan.leader().equals(player.getUniqueId())) {
            messages.send(player, "clan-leader-only");
            return;
        }
        clanMenu.openDeleteConfirmation(player, clan);
    }

    private void invite(Player player, String[] args) {
        if (args.length != 2) {
            messages.send(player, "clan-invite-usage");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            messages.send(player, "clan-player-not-found");
            return;
        }
        clanService.invite(player, target);
    }

    private void changeRank(Player player, String[] args, boolean promote) {
        if (args.length != 2) {
            messages.send(player, "clan-rank-command-usage");
            return;
        }
        clanService.changeRank(player, args[1], promote);
    }

    private void join(Player player, String[] args) {
        if (args.length != 2) {
            messages.send(player, "clan-join-usage");
            return;
        }
        clanService.join(player, args[1]);
    }

    private void alliance(Player player, String[] args) {
        if (args.length != 2) {
            messages.send(player, "clan-alliance-usage");
            return;
        }
        clanService.requestAlliance(player, args[1]);
    }

    private void accept(Player player, String[] args) {
        if (args.length != 2) {
            messages.send(player, "clan-accept-usage");
            return;
        }
        clanService.acceptAlliance(player, args[1]);
    }

    private void broke(Player player, String[] args) {
        if (args.length != 2) {
            messages.send(player, "clan-broke-usage");
            return;
        }
        clanService.breakAlliance(player, args[1]);
    }

    private void pvpAlliance(Player player, String[] args) {
        if (args.length != 2) {
            messages.send(player, "clan-pvpalliance-usage");
            return;
        }
        clanService.toggleAlliancePvp(player, args[1]);
    }

    private void openMembers(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "clan-usage");
            return;
        }
        ClanData clan = clanService.clanOf(player.getUniqueId()).orElse(null);
        if (clan == null) {
            messages.send(player, "clan-not-in-clan");
            return;
        }
        clanMenu.openMembers(player, clan, 0);
    }

    private void openInfo(Player player, String[] args) {
        if (args.length > 2) {
            messages.send(player, "clan-usage");
            return;
        }
        ClanData clan = args.length == 2
                ? clanService.byName(args[1]).orElse(null)
                : clanService.clanOf(player.getUniqueId()).orElse(null);
        if (clan == null) {
            messages.send(player, args.length == 2 ? "clan-not-found" : "clan-not-in-clan");
            return;
        }
        clanMenu.openInfo(player, clan);
    }

    private void rename(Player player, String[] args) {
        if (args.length != 2) {
            messages.send(player, "clan-rename-usage");
            return;
        }
        clanService.rename(player, args[1]);
    }

    private void transfer(Player player, String[] args) {
        if (args.length != 2) {
            messages.send(player, "clan-transfer-usage");
            return;
        }
        clanService.transfer(player, args[1]);
    }

    private void setTag(Player player, String[] args) {
        if (args.length != 2) {
            messages.send(player, "clan-tag-usage");
            return;
        }
        clanService.setTag(player, args[1]);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player)) {
            return List.of();
        }
        if (args.length == 1) {
            return SUBCOMMANDS.stream()
                    .filter(option -> option.startsWith(args[0].toLowerCase(Locale.ROOT)))
                    .toList();
        }
        String subcommand = args[0].toLowerCase(Locale.ROOT);
        if (args.length != 2) {
            return List.of();
        }
        Optional<ClanData> clan = clanService.clanOf(player.getUniqueId());
        return switch (subcommand) {
            case "invite" -> onlinePlayerNames(args[1]);
            case "kick", "promote", "demote", "transfer" -> clan.map(data -> data.allMemberIds().stream()
                            .map(clanService::playerName)
                            .filter(name -> !name.equalsIgnoreCase(player.getName()))
                            .filter(name -> startsWith(name, args[1]))
                            .toList())
                    .orElse(List.of());
            case "join" -> clanService.pendingInviteClanName(player.getUniqueId())
                    .filter(name -> startsWith(name, args[1]))
                    .map(List::of)
                    .orElse(List.of());
            case "accept" -> clan.map(data -> clanService.pendingAllianceNames(data).stream()
                            .filter(name -> startsWith(name, args[1]))
                            .toList())
                    .orElse(List.of());
            case "alliance", "broke", "pvpalliance" -> clan.map(data ->
                            clanService.all().stream()
                                    .filter(other -> !other.id().equals(data.id()))
                                    .map(ClanData::name)
                                    .filter(name -> startsWith(name, args[1]))
                                    .toList())
                    .orElse(List.of());
            default -> List.of();
        };
    }

    private List<String> onlinePlayerNames(String prefix) {
        return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(name -> startsWith(name, prefix))
                .toList();
    }

    private boolean startsWith(String value, String prefix) {
        return value.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT));
    }
}
