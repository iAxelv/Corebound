package com.corebound.thecore.command;

import com.corebound.thecore.TheCorePlugin;
import com.corebound.thecore.home.HomeLocation;
import com.corebound.thecore.home.HomeService;
import com.corebound.thecore.island.IslandService;
import com.corebound.thecore.message.Messages;
import com.corebound.thecore.world.TeleportService;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/**
 * Handles {@code /sethome}, {@code /home}, {@code /delhome} and {@code /homes}.
 *
 * <p>Homes are named and only created inside existing islands. Teleports reuse
 * {@link TeleportService}, so the configured warmup, movement cancellation and
 * already-pending checks apply exactly as they do for {@code /spawn} and {@code /tpa}.</p>
 */
public final class HomeCommand implements CommandExecutor, TabCompleter {
    private final TheCorePlugin plugin;
    private final IslandService islandService;
    private final HomeService homeService;
    private final TeleportService teleportService;
    private final Messages messages;

    public HomeCommand(
            TheCorePlugin plugin,
            IslandService islandService,
            HomeService homeService,
            TeleportService teleportService,
            Messages messages) {
        this.plugin = plugin;
        this.islandService = islandService;
        this.homeService = homeService;
        this.teleportService = teleportService;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player-only");
            return true;
        }
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "sethome" -> setHome(player, args);
            case "home" -> teleportHome(player, args);
            case "delhome" -> deleteHome(player, args);
            case "homes" -> listHomes(player);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void setHome(Player player, String[] args) {
        if (args.length != 1) {
            messages.send(player, "sethome-usage");
            return;
        }
        String name = args[0];
        if (!HomeService.isValidName(name)) {
            messages.send(player, "sethome-invalid-name");
            return;
        }
        Location location = player.getLocation();
        World world = location.getWorld();
        if (world == null
                || !world.getUID().equals(islandService.islandWorld().getUID())
                || islandService.islandAt(location).isEmpty()) {
            messages.send(player, "sethome-not-on-island");
            return;
        }
        try {
            HomeService.SetResult result = homeService.setHome(player, name, location);
            if (result == HomeService.SetResult.LIMIT_REACHED) {
                messages.send(player, "sethome-limit-reached", Map.of(
                        "limit", Integer.toString(homeService.maxHomes(player))));
                return;
            }
            messages.send(player, result == HomeService.SetResult.UPDATED
                    ? "sethome-updated"
                    : "sethome-created", Map.of("home", HomeService.normalize(name)));
        } catch (IOException exception) {
            reportSaveFailure(player, "Could not save a home for " + player.getName() + ".", exception);
        }
    }

    private void teleportHome(Player player, String[] args) {
        if (args.length > 1) {
            messages.send(player, "home-usage");
            return;
        }
        List<String> homes = homeService.homes(player.getUniqueId());
        if (homes.isEmpty()) {
            messages.send(player, "home-list-empty");
            return;
        }

        String name;
        if (args.length == 0) {
            if (homes.size() > 1) {
                messages.send(player, "home-usage");
                messages.send(player, "home-list", Map.of("homes", String.join(", ", homes)));
                return;
            }
            name = homes.get(0);
        } else {
            name = HomeService.normalize(args[0]);
        }

        Optional<HomeLocation> found = homeService.home(player.getUniqueId(), name);
        if (found.isEmpty()) {
            messages.send(player, "home-not-found", Map.of(
                    "home", name,
                    "homes", String.join(", ", homes)));
            return;
        }

        HomeLocation home = found.get();
        World world = Bukkit.getWorld(home.worldName());
        if (world == null) {
            messages.send(player, "home-world-missing", Map.of("home", name));
            return;
        }
        teleportService.teleport(player, home.toLocation(world), "home-teleported", Map.of("home", name));
    }

    private void deleteHome(Player player, String[] args) {
        if (args.length > 1) {
            messages.send(player, "delhome-usage");
            return;
        }
        List<String> homes = homeService.homes(player.getUniqueId());
        if (homes.isEmpty()) {
            messages.send(player, "home-list-empty");
            return;
        }

        String name;
        if (args.length == 0) {
            if (homes.size() > 1) {
                messages.send(player, "delhome-usage");
                messages.send(player, "home-list", Map.of("homes", String.join(", ", homes)));
                return;
            }
            name = homes.get(0);
        } else {
            name = HomeService.normalize(args[0]);
        }

        try {
            if (!homeService.deleteHome(player.getUniqueId(), name)) {
                messages.send(player, "delhome-not-found", Map.of("home", name));
                return;
            }
        } catch (IOException exception) {
            reportSaveFailure(player, "Could not delete a home for " + player.getName() + ".", exception);
            return;
        }
        messages.send(player, "home-deleted", Map.of("home", name));
    }

    private void listHomes(Player player) {
        List<String> homes = homeService.homes(player.getUniqueId());
        if (homes.isEmpty()) {
            messages.send(player, "home-list-empty");
            return;
        }
        messages.send(player, "home-list", Map.of("homes", String.join(", ", homes)));
    }

    private void reportSaveFailure(Player player, String logMessage, IOException exception) {
        plugin.getLogger().log(Level.SEVERE, logMessage, exception);
        messages.send(player, "home-save-failed");
    }

    @Override
    public List<String> onTabComplete(
            CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player) || args.length != 1) {
            return List.of();
        }
        String commandName = command.getName().toLowerCase(Locale.ROOT);
        if (!commandName.equals("home") && !commandName.equals("delhome") && !commandName.equals("sethome")) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> suggestions = new ArrayList<>();
        for (String name : homeService.homes(player.getUniqueId())) {
            if (name.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                suggestions.add(name);
            }
        }
        suggestions.sort(String.CASE_INSENSITIVE_ORDER);
        return suggestions;
    }
}
