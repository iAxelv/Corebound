package com.corebound.thecore.listener;

import com.corebound.thecore.island.IslandData;
import com.corebound.thecore.island.IslandService;
import com.corebound.thecore.island.IslandUpgradeService;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;

public final class IslandUpgradeListener implements Listener {
    private final IslandService islandService;
    private final IslandUpgradeService upgrades;
    private final Map<BlockPlaceEvent, UUID> pendingHopperPlacements = new ConcurrentHashMap<>();

    public IslandUpgradeListener(IslandService islandService, IslandUpgradeService upgrades) {
        this.islandService = islandService;
        this.upgrades = upgrades;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHopperPlace(BlockPlaceEvent event) {
        if (event.getBlockPlaced().getType() != Material.HOPPER) {
            return;
        }
        Optional<IslandData> island = islandService.islandAt(event.getBlockPlaced().getLocation());
        if (island.isPresent() && upgrades.reserveHopper(event.getPlayer(), island.get())) {
            pendingHopperPlacements.put(event, island.get().owner());
        } else if (island.isPresent()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onHopperPlaceComplete(BlockPlaceEvent event) {
        UUID owner = pendingHopperPlacements.remove(event);
        if (owner != null && event.isCancelled()) {
            upgrades.cancelHopperReservation(owner);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHopperBreak(BlockBreakEvent event) {
        if (event.getBlock().getType() == Material.HOPPER) {
            islandService.islandAt(event.getBlock().getLocation())
                    .ifPresent(island -> upgrades.recordHopperBreak(island.owner()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplosion(BlockExplodeEvent event) {
        recordExplosionHoppers(event.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplosion(EntityExplodeEvent event) {
        recordExplosionHoppers(event.blockList());
    }

    private void recordExplosionHoppers(Iterable<Block> blocks) {
        Map<UUID, Integer> removed = new java.util.HashMap<>();
        for (Block block : blocks) {
            if (block.getType() != Material.HOPPER) {
                continue;
            }
            islandService.islandAt(block.getLocation())
                    .ifPresent(island -> removed.merge(island.owner(), 1, Integer::sum));
        }
        upgrades.recordHopperBreaks(removed);
    }
}
