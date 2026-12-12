package com.corebound.thecore.listener;

import com.corebound.thecore.incremental.EssenceService;
import com.corebound.thecore.message.Messages;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Awards hostile essence for player kills, with a per-killer victim blacklist that prevents
 * farming the same player repeatedly.
 */
public final class KillEssenceListener implements Listener {

    private final JavaPlugin plugin;
    private final EssenceService essences;
    private final Messages messages;
    private final Map<UUID, Map<UUID, Long>> blacklist = new ConcurrentHashMap<>();

    public KillEssenceListener(JavaPlugin plugin, EssenceService essences, Messages messages) {
        this.plugin = plugin;
        this.essences = essences;
        this.messages = messages;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.getUniqueId().equals(victim.getUniqueId())) {
            return;
        }

        if (!plugin.getConfig().getBoolean("essence.kill-reward.enabled", true)) {
            return;
        }

        double chance = plugin.getConfig().getDouble("essence.kill-reward.chance", 0.20D);
        if (chance < 0.0D) {
            chance = 0.0D;
        } else if (chance > 1.0D) {
            chance = 1.0D;
        }

        int amount = plugin.getConfig().getInt("essence.kill-reward.amount", 1);
        if (amount < 1) {
            amount = 1;
        }

        long seconds = plugin.getConfig().getLong("essence.kill-reward.blacklist-seconds", 300L);
        if (seconds < 0L) {
            seconds = 0L;
        }

        UUID killerId = killer.getUniqueId();
        UUID victimId = victim.getUniqueId();
        long now = System.currentTimeMillis();

        Map<UUID, Long> victims = blacklist.computeIfAbsent(killerId, key -> new ConcurrentHashMap<>());
        Long expiry = victims.get(victimId);
        if (expiry != null) {
            if (expiry > now) {
                return;
            }
            victims.remove(victimId, expiry);
        }

        // Record the attempt before rolling so a failed roll still blocks immediate retries.
        victims.put(victimId, now + seconds * 1000L);

        if (ThreadLocalRandom.current().nextDouble() >= chance) {
            return;
        }

        try {
            essences.deposit(killerId, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.valueOf(amount), BigDecimal.ZERO);
        } catch (IOException exception) {
            plugin.getLogger().log(
                    Level.SEVERE,
                    "Could not award hostile essence to " + killer.getName() + " (" + killerId + ").",
                    exception);
            return;
        }

        messages.send(killer, "essence-kill-reward", Map.of("amount", Integer.toString(amount)));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        blacklist.remove(event.getPlayer().getUniqueId());
    }
}
