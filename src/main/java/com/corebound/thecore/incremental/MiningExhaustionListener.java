package com.corebound.thecore.incremental;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Adds vanilla player exhaustion after a successful block break. */
public final class MiningExhaustionListener implements Listener {
    private final JavaPlugin plugin;
    private double miningExhaustionChance;
    private float actionExhaustionCost;

    public MiningExhaustionListener(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        double loadedMiningChance = plugin.getConfig().getDouble("exhaustion.mining-chance", 0.10);
        double loadedExhaustionCost = plugin.getConfig().getDouble("exhaustion.cost", 0.5);
        if (!Double.isFinite(loadedMiningChance) || loadedMiningChance < 0.0 || loadedMiningChance > 1.0
                || !Double.isFinite(loadedExhaustionCost) || loadedExhaustionCost < 0.0
                || loadedExhaustionCost > Float.MAX_VALUE) {
            throw new IllegalArgumentException(
                    "config.yml exhaustion.mining-chance must be between 0 and 1 and exhaustion.cost must be finite and non-negative.");
        }
        miningExhaustionChance = loadedMiningChance;
        actionExhaustionCost = (float) loadedExhaustionCost;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!ExhaustionMath.roll(miningExhaustionChance, ThreadLocalRandom.current().nextDouble())) {
            return;
        }
        Player player = event.getPlayer();
        player.getScheduler().run(plugin, task -> player.setExhaustion(
                ExhaustionMath.addCost(player.getExhaustion(), actionExhaustionCost)), null);
    }
}
