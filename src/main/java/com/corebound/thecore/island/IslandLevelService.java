package com.corebound.thecore.island;

import java.util.Map;
import java.util.Optional;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;

/** Tracks placed level blocks in the playable area of each island. */
public final class IslandLevelService implements Listener {
    private final IslandService islands;
    private final IslandLevelRepository repository;

    public IslandLevelService(IslandService islands, IslandLevelRepository repository) {
        this.islands = islands;
        this.repository = repository;
    }

    public Map<IslandLevelBlock, Long> counts(long islandIndex) {
        return repository.counts(islandIndex);
    }

    public long level(long islandIndex, Map<IslandLevelBlock, Long> weights) {
        return repository.level(islandIndex, weights);
    }

    public void flush() throws java.io.IOException {
        repository.flush();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Optional<IslandLevelBlock> levelBlock = IslandLevelBlock.fromMaterial(event.getBlockPlaced().getType().name());
        if (levelBlock.isEmpty()) {
            return;
        }
        islands.islandAt(event.getBlockPlaced().getLocation())
                .ifPresent(island -> repository.add(island.index(), levelBlock.get(), 1));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        remove(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().forEach(this::remove);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().forEach(this::remove);
    }

    private void remove(Block block) {
        Optional<IslandLevelBlock> levelBlock = IslandLevelBlock.fromMaterial(block.getType().name());
        if (levelBlock.isEmpty()) {
            return;
        }
        islands.islandAt(block.getLocation())
                .ifPresent(island -> repository.add(island.index(), levelBlock.get(), -1));
    }
}
