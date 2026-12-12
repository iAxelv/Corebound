package com.corebound.thecore.command;

import com.corebound.thecore.message.Messages;
import com.corebound.thecore.world.SpawnService;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** Handles {@code /spawn} and {@code /setspawn} through a single executor. */
public final class SpawnCommand implements CommandExecutor, TabCompleter {
    private final SpawnService spawnService;
    private final Messages messages;

    public SpawnCommand(SpawnService spawnService, Messages messages) {
        this.spawnService = spawnService;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "spawn" -> spawn(sender);
            case "setspawn" -> setSpawn(sender);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void spawn(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player-only");
            return;
        }
        if (!spawnService.isConfigured()) {
            messages.send(player, "spawn-not-set");
            return;
        }
        Location destination = spawnService.location();
        if (destination == null) {
            messages.send(player, "spawn-world-missing");
            return;
        }
        if (!spawnService.teleport(player)) {
            messages.send(player, "spawn-teleport-failed");
            return;
        }
        messages.send(player, "spawn-teleported", Map.of(
                "world", destination.getWorld().getName(),
                "x", coordinate(destination.getX()),
                "y", coordinate(destination.getY()),
                "z", coordinate(destination.getZ())));
    }

    private void setSpawn(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player-only");
            return;
        }
        if (!player.hasPermission("thecore.admin")) {
            messages.send(player, "core-no-permission");
            return;
        }
        Location location = player.getLocation().clone();
        try {
            spawnService.set(location);
        } catch (RuntimeException exception) {
            Bukkit.getLogger().log(Level.SEVERE,
                    "Could not save the global spawn for " + player.getName() + ".", exception);
            messages.send(player, "spawn-save-failed");
            return;
        }
        messages.send(player, "spawn-set", Map.of(
                "world", location.getWorld().getName(),
                "x", coordinate(location.getX()),
                "y", coordinate(location.getY()),
                "z", coordinate(location.getZ()),
                "yaw", coordinate(location.getYaw()),
                "pitch", coordinate(location.getPitch())));
    }

    private static String coordinate(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    @Override
    public List<String> onTabComplete(
            CommandSender sender, Command command, String alias, String[] args) {
        return List.of();
    }
}
