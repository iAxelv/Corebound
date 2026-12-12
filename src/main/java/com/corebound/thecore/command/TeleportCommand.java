package com.corebound.thecore.command;

import com.corebound.thecore.TheCorePlugin;
import com.corebound.thecore.message.Messages;
import com.corebound.thecore.player.PlayerPreferencesRepository;
import com.corebound.thecore.world.TeleportService;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Handles {@code /tpa}, {@code /tpaccept}, {@code /tpdeny} and {@code /tptoggle}.
 *
 * <p>Requests are ephemeral: they live in memory with an expiry task and are discarded
 * on restart. Accepting a request teleports the sender through {@link TeleportService},
 * so the configured warmup and movement cancellation apply to the sender.</p>
 */
public final class TeleportCommand implements CommandExecutor, TabCompleter, Listener {
    private final TheCorePlugin plugin;
    private final Messages messages;
    private final TeleportService teleportService;
    private final PlayerPreferencesRepository preferences;
    private final Map<RequestKey, TpaRequest> requests = new ConcurrentHashMap<>();
    private int requestSeconds = 60;

    public TeleportCommand(
            TheCorePlugin plugin,
            Messages messages,
            TeleportService teleportService,
            PlayerPreferencesRepository preferences) {
        this.plugin = plugin;
        this.messages = messages;
        this.teleportService = teleportService;
        this.preferences = preferences;
        reload();
    }

    /** Reloads {@code tpa.request-seconds} from config.yml. */
    public void reload() {
        requestSeconds = Math.max(1, plugin.getConfig().getInt("tpa.request-seconds", 60));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "player-only");
            return true;
        }
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "tpa" -> requestTeleport(player, args);
            case "tpaccept" -> accept(player, args);
            case "tpdeny" -> deny(player, args);
            case "tptoggle" -> toggle(player, args);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void requestTeleport(Player sender, String[] args) {
        if (args.length != 1) {
            messages.send(sender, "tpa-usage");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            messages.send(sender, "tpa-player-not-found");
            return;
        }
        if (target.getUniqueId().equals(sender.getUniqueId())) {
            messages.send(sender, "tpa-self");
            return;
        }
        if (!preferences.isTpaEnabled(target.getUniqueId())) {
            messages.send(sender, "tpa-target-disabled", Map.of("player", target.getName()));
            return;
        }
        RequestKey key = new RequestKey(sender.getUniqueId(), target.getUniqueId());
        if (requests.containsKey(key)) {
            messages.send(sender, "tpa-already-pending", Map.of("player", target.getName()));
            return;
        }

        int seconds = requestSeconds;
        TpaRequest request = new TpaRequest(
                sender.getUniqueId(), sender.getName(), target.getUniqueId(), target.getName());
        requests.put(key, request);
        request.expiryTask = plugin.getServer().getGlobalRegionScheduler().runDelayed(
                plugin,
                task -> expire(key),
                seconds * 20L);
        messages.send(sender, "tpa-sent", Map.of("player", target.getName()));
        messages.send(target, "tpa-received", Map.of(
                "player", sender.getName(),
                "seconds", Integer.toString(seconds)));
    }

    private void accept(Player target, String[] args) {
        if (args.length != 1) {
            messages.send(target, "tpaccept-usage");
            return;
        }
        TpaRequest request = findRequest(target.getUniqueId(), args[0]);
        if (request == null) {
            messages.send(target, "tpa-no-request");
            return;
        }
        clear(request);
        Player sender = Bukkit.getPlayer(request.sender());
        if (sender == null || !sender.isOnline()) {
            messages.send(target, "tpa-no-request");
            return;
        }
        messages.send(sender, "tpa-accepted-sender", Map.of("player", target.getName()));
        messages.send(target, "tpa-accepted-target", Map.of("player", sender.getName()));
        teleportService.teleport(
                sender,
                target.getLocation(),
                "tpa-teleported",
                Map.of("player", target.getName()));
    }

    private void deny(Player target, String[] args) {
        if (args.length > 1) {
            messages.send(target, "tpdeny-usage");
            return;
        }
        TpaRequest request;
        if (args.length == 1) {
            request = findRequest(target.getUniqueId(), args[0]);
            if (request == null) {
                messages.send(target, "tpa-no-request");
                return;
            }
        } else {
            List<TpaRequest> pending = requestsFor(target.getUniqueId());
            if (pending.isEmpty()) {
                messages.send(target, "tpa-no-request");
                return;
            }
            if (pending.size() > 1) {
                List<String> names = new ArrayList<>(pending.size());
                for (TpaRequest entry : pending) {
                    names.add(entry.senderName());
                }
                names.sort(String.CASE_INSENSITIVE_ORDER);
                messages.send(target, "tpdeny-multiple", Map.of("players", String.join(", ", names)));
                return;
            }
            request = pending.get(0);
        }
        clear(request);
        messages.send(target, "tpa-denied-target", Map.of("player", request.senderName()));
        Player sender = Bukkit.getPlayer(request.sender());
        if (sender != null && sender.isOnline()) {
            messages.send(sender, "tpa-denied-sender", Map.of("player", target.getName()));
        }
    }

    private void toggle(Player player, String[] args) {
        if (args.length != 0) {
            messages.send(player, "tptoggle-usage");
            return;
        }
        boolean enabled = !preferences.isTpaEnabled(player.getUniqueId());
        preferences.setTpaEnabled(player.getUniqueId(), enabled);
        messages.send(player, enabled ? "tptoggle-enabled" : "tptoggle-disabled");
    }

    private void expire(RequestKey key) {
        TpaRequest request = requests.remove(key);
        if (request == null) {
            return;
        }
        Player sender = Bukkit.getPlayer(request.sender());
        if (sender != null && sender.isOnline()) {
            messages.send(sender, "tpa-expired-sender", Map.of("player", request.targetName()));
        }
        Player target = Bukkit.getPlayer(request.target());
        if (target != null && target.isOnline()) {
            messages.send(target, "tpa-expired-target", Map.of("player", request.senderName()));
        }
    }

    private void clear(TpaRequest request) {
        requests.remove(new RequestKey(request.sender(), request.target()), request);
        if (request.expiryTask != null) {
            request.expiryTask.cancel();
        }
    }

    private TpaRequest findRequest(UUID targetId, String senderName) {
        for (TpaRequest request : requests.values()) {
            if (request.target().equals(targetId)
                    && request.senderName().equalsIgnoreCase(senderName)) {
                return request;
            }
        }
        return null;
    }

    private List<TpaRequest> requestsFor(UUID targetId) {
        List<TpaRequest> pending = new ArrayList<>();
        for (TpaRequest request : requests.values()) {
            if (request.target().equals(targetId)) {
                pending.add(request);
            }
        }
        return pending;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        for (Map.Entry<RequestKey, TpaRequest> entry : requests.entrySet()) {
            TpaRequest request = entry.getValue();
            if (!request.sender().equals(playerId) && !request.target().equals(playerId)) {
                continue;
            }
            if (requests.remove(entry.getKey(), request) && request.expiryTask != null) {
                request.expiryTask.cancel();
            }
        }
    }

    @Override
    public List<String> onTabComplete(
            CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player) || args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> suggestions = new ArrayList<>();
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "tpa" -> {
                for (Player online : Bukkit.getOnlinePlayers()) {
                    if (!online.getUniqueId().equals(player.getUniqueId())) {
                        addMatching(suggestions, online.getName(), prefix);
                    }
                }
            }
            case "tpaccept", "tpdeny" -> {
                for (TpaRequest request : requestsFor(player.getUniqueId())) {
                    addMatching(suggestions, request.senderName(), prefix);
                }
            }
            default -> {
                return List.of();
            }
        }
        suggestions.sort(String.CASE_INSENSITIVE_ORDER);
        return suggestions;
    }

    private static void addMatching(List<String> suggestions, String name, String prefix) {
        if (name != null && name.toLowerCase(Locale.ROOT).startsWith(prefix)) {
            suggestions.add(name);
        }
    }

    private record RequestKey(UUID sender, UUID target) {
    }

    private static final class TpaRequest {
        private final UUID sender;
        private final String senderName;
        private final UUID target;
        private final String targetName;
        private ScheduledTask expiryTask;

        private TpaRequest(UUID sender, String senderName, UUID target, String targetName) {
            this.sender = sender;
            this.senderName = senderName;
            this.target = target;
            this.targetName = targetName;
        }

        private UUID sender() {
            return sender;
        }

        private String senderName() {
            return senderName;
        }

        private UUID target() {
            return target;
        }

        private String targetName() {
            return targetName;
        }
    }
}
