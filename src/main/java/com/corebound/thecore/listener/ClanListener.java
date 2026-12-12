package com.corebound.thecore.listener;

import com.corebound.thecore.clan.ClanService;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Clan gameplay wiring: clan chat, kill/death points and clan/alliance PvP protection. */
public final class ClanListener implements Listener {
    private final JavaPlugin plugin;
    private final ClanService clanService;

    public ClanListener(JavaPlugin plugin, ClanService clanService) {
        this.plugin = plugin;
        this.clanService = clanService;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClanChat(AsyncChatEvent event) {
        UUID senderId = event.getPlayer().getUniqueId();
        if (!clanService.isClanChatEnabled(senderId)) {
            return;
        }
        event.setCancelled(true);
        event.viewers().clear();
        Component message = event.message();
        event.getPlayer().getScheduler().run(
                plugin, task -> clanService.sendClanChat(senderId, message), null);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer != null && !killer.getUniqueId().equals(victim.getUniqueId())) {
            clanService.awardKill(killer, victim);
        }
        clanService.penalizeDeath(victim);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = resolveAttacker(event);
        if (attacker == null) {
            return;
        }
        if (!clanService.canDamage(attacker, victim)) {
            event.setCancelled(true);
        }
    }

    private Player resolveAttacker(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player) {
            return player;
        }
        if (event.getDamager() instanceof Projectile projectile
                && projectile.getShooter() instanceof Player shooter) {
            return shooter;
        }
        return null;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clanService.clearClanChat(event.getPlayer().getUniqueId());
    }
}
