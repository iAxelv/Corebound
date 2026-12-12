package com.corebound.thecore.world;

import com.corebound.thecore.TheCorePlugin;
import com.corebound.thecore.message.Messages;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/**
 * Centralises warmup-based teleports such as {@code /spawn} and {@code /tpa}.
 *
 * <p>When {@code teleport.warmup-seconds} is greater than zero the destination is kept
 * pending while an actionbar countdown runs once per second. The pending teleport is
 * cancelled when the player changes block (head rotation does not count) or disconnects.
 * The pending state is per player and never persisted.</p>
 */
public final class TeleportService implements Listener {
    private final TheCorePlugin plugin;
    private final Messages messages;
    private final TeleportSounds sounds;
    private final Map<UUID, PendingTeleport> pending = new ConcurrentHashMap<>();
    private int warmupSeconds = 3;
    private boolean cancelOnMove = true;

    public TeleportService(TheCorePlugin plugin, Messages messages) {
        this.plugin = plugin;
        this.messages = messages;
        sounds = new TeleportSounds(plugin);
        reload();
    }

    /** Reloads {@code teleport.*} from config.yml without cancelling active warmups. */
    public void reload() {
        warmupSeconds = Math.max(0, plugin.getConfig().getInt("teleport.warmup-seconds", 3));
        cancelOnMove = plugin.getConfig().getBoolean("teleport.cancel-on-move", true);
        sounds.reload();
    }

    public int warmupSeconds() {
        return warmupSeconds;
    }

    public boolean cancelsOnMove() {
        return cancelOnMove;
    }

    /** Returns {@code true} while the player has a warmup teleport in progress. */
    public boolean isPending(UUID playerId) {
        return playerId != null && pending.containsKey(playerId);
    }

    /**
     * Starts a warmup teleport to {@code destination} and shows {@code successMessageKey}
     * when it completes. With a warmup of zero the teleport happens immediately.
     *
     * @return {@code true} when the teleport was started or completed.
     */
    public boolean teleport(Player player, Location destination, String successMessageKey) {
        return teleport(player, destination, successMessageKey, Map.of());
    }

    /**
     * Variant of {@link #teleport(Player, Location, String)} that applies placeholders to
     * the success message, for example {@code %player%} for a teleport to another player.
     */
    public boolean teleport(
            Player player,
            Location destination,
            String successMessageKey,
            Map<String, String> replacements) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(successMessageKey, "successMessageKey");
        Map<String, String> safeReplacements = replacements == null ? Map.of() : Map.copyOf(replacements);
        if (destination == null || destination.getWorld() == null) {
            messages.send(player, "teleport-failed");
            return false;
        }
        if (isPending(player.getUniqueId())) {
            messages.send(player, "teleport-already-pending");
            return false;
        }
        if (warmupSeconds <= 0) {
            return complete(player, destination, successMessageKey, safeReplacements);
        }

        PendingTeleport state = new PendingTeleport(
                destination.clone(), successMessageKey, safeReplacements, warmupSeconds);
        pending.put(player.getUniqueId(), state);
        sendCountdown(player, state.remainingSeconds);
        ScheduledTask task = player.getScheduler().runAtFixedRate(
                plugin,
                scheduled -> tick(player, state),
                () -> pending.remove(player.getUniqueId(), state),
                20L,
                20L);
        if (task == null) {
            pending.remove(player.getUniqueId(), state);
            return false;
        }
        state.task = task;
        sounds.playStart(player);
        return true;
    }

    /**
     * Cancels a warmup teleport for the player. When {@code messageKey} is not
     * {@code null} the player receives that message.
     */
    public void cancel(Player player, String messageKey) {
        if (player == null) {
            return;
        }
        PendingTeleport state = pending.remove(player.getUniqueId());
        if (state == null) {
            return;
        }
        cancelTask(state);
        sounds.playCancel(player);
        if (messageKey != null) {
            messages.send(player, messageKey);
        }
    }

    /** Cancels every active warmup, used when the plugin disables. */
    public void cancelAll() {
        for (PendingTeleport state : pending.values()) {
            cancelTask(state);
        }
        pending.clear();
    }

    private void tick(Player player, PendingTeleport state) {
        if (pending.get(player.getUniqueId()) != state) {
            cancelTask(state);
            return;
        }
        if (!player.isOnline()) {
            pending.remove(player.getUniqueId(), state);
            cancelTask(state);
            return;
        }
        state.remainingSeconds--;
        if (state.remainingSeconds > 0) {
            sendCountdown(player, state.remainingSeconds);
            return;
        }
        pending.remove(player.getUniqueId(), state);
        cancelTask(state);
        complete(player, state.destination, state.successMessageKey, state.replacements);
    }

    private boolean complete(
            Player player,
            Location destination,
            String successMessageKey,
            Map<String, String> replacements) {
        if (!player.isOnline()) {
            return false;
        }
        if (!player.teleport(destination)) {
            messages.send(player, "teleport-failed");
            return false;
        }
        messages.send(player, successMessageKey, replacements);
        sounds.playSuccess(player);
        return true;
    }

    private void sendCountdown(Player player, int seconds) {
        Component message = messages.format(
                "teleport-countdown",
                Map.of("seconds", Component.text(Integer.toString(seconds))));
        player.sendActionBar(message);
    }

    private static void cancelTask(PendingTeleport state) {
        if (state.task != null) {
            state.task.cancel();
        }
    }

    private static boolean sameBlock(Location from, Location to) {
        return from.getWorld() == to.getWorld()
                && from.getBlockX() == to.getBlockX()
                && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!cancelOnMove || pending.isEmpty()) {
            return;
        }
        Player player = event.getPlayer();
        if (!pending.containsKey(player.getUniqueId())) {
            return;
        }
        Location to = event.getTo();
        if (to == null || sameBlock(event.getFrom(), to)) {
            return;
        }
        cancel(player, "teleport-cancelled");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        PendingTeleport state = pending.remove(event.getPlayer().getUniqueId());
        if (state != null) {
            cancelTask(state);
        }
    }

    /** Drops the warmup when another plugin or a vanilla action teleports the player first. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (pending.containsKey(event.getPlayer().getUniqueId())) {
            cancel(event.getPlayer(), "teleport-cancelled");
        }
    }

    private static final class PendingTeleport {
        private final Location destination;
        private final String successMessageKey;
        private final Map<String, String> replacements;
        private int remainingSeconds;
        private ScheduledTask task;

        private PendingTeleport(
                Location destination,
                String successMessageKey,
                Map<String, String> replacements,
                int remainingSeconds) {
            this.destination = destination;
            this.successMessageKey = successMessageKey;
            this.replacements = replacements;
            this.remainingSeconds = remainingSeconds;
        }
    }
}
