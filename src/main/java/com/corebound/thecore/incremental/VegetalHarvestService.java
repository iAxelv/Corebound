package com.corebound.thecore.incremental;

import com.corebound.thecore.island.IslandData;
import com.corebound.thecore.island.IslandService;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.block.data.Ageable;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/** Awards Vegetal Essence for eligible natural harvest drops on islands. */
public final class VegetalHarvestService implements Listener {
    private final JavaPlugin plugin;
    private final IslandService islands;
    private final EssenceService essence;
    private final VegetalHarvestPlacementStore placements;

    public VegetalHarvestService(
            JavaPlugin plugin, IslandService islands, EssenceService essence, File placementFile) {
        this.plugin = plugin;
        this.islands = islands;
        this.essence = essence;
        placements = new VegetalHarvestPlacementStore(placementFile);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (VegetalHarvestMath.isHarvestSource(event.getBlockPlaced().getType())) {
            markPlaced(event.getBlockPlaced());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (VegetalHarvestMath.isHarvestSource(event.getBlock().getType()) && !event.isDropItems()) {
            removePlaced(event.getBlock());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent event) {
        var block = event.getBlock();
        if (!VegetalHarvestMath.isHarvestSource(block.getType())) {
            return;
        }
        boolean playerPlaced = placements.contains(block);
        Material source = block.getType();
        // Clear placement state after a real block break; keep it for in-place berry harvests.
        removePlaced(block);
        Player player = event.getPlayer();
        if (player == null || playerPlaced && source != Material.NETHER_WART) {
            return;
        }
        if (source == Material.NETHER_WART
                && (!(block.getBlockData() instanceof Ageable ageable)
                        || !VegetalHarvestMath.isMatureNetherWart(ageable.getAge(), ageable.getMaximumAge()))) {
            return;
        }
        award(player, source, event.getItems().stream()
                .map(Item::getItemStack).toList(), player.getInventory().getItemInMainHand(), block.getLocation(), false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerHarvest(PlayerHarvestBlockEvent event) {
        var block = event.getHarvestedBlock();
        if (VegetalHarvestMath.isHarvestSource(block.getType())) {
            award(event.getPlayer(), block.getType(), event.getItemsHarvested(),
                    event.getPlayer().getInventory().getItemInMainHand(), block.getLocation(), false);
        }
    }

    /** Shares the normal drop award path with HoeService's manually handled mature crop harvests. */
    public void awardCustomHarvest(Player player, org.bukkit.block.Block block, List<ItemStack> drops, ItemStack tool) {
        award(player, block.getType(), drops, tool, block.getLocation(), false);
    }

    /** Awards eligible drops from a custom block break while excluding directly placed source blocks. */
    public void awardCustomBlockBreak(
            Player player, org.bukkit.block.Block block, List<ItemStack> drops, ItemStack tool) {
        award(player, block.getType(), drops, tool, block.getLocation(), placements.contains(block));
    }

    private void award(Player player, Material source, List<ItemStack> drops, ItemStack tool,
            org.bukkit.Location location, boolean playerPlaced) {
        if (player == null || !VegetalHarvestMath.isHarvestSource(source)) {
            return;
        }
        IslandData island = islands.islandAt(location).orElse(null);
        if (island == null) {
            return;
        }
        Map<Material, Integer> counts = new EnumMap<>(Material.class);
        for (ItemStack drop : drops) {
            if (drop != null && !drop.getType().isAir()) {
                counts.merge(drop.getType(), drop.getAmount(), Integer::sum);
            }
        }
        Map<Material, BigDecimal> values = new EnumMap<>(Material.class);
        counts.keySet().forEach(material -> essence.vegetalUnitPrice(material, island.index())
                .ifPresent(value -> values.put(material, value)));
        BigDecimal reward = VegetalHarvestMath.reward(source, counts, values, playerPlaced, hasSilkTouch(tool));
        if (reward.signum() <= 0) {
            return;
        }
        try {
            essence.deposit(player.getUniqueId(), BigDecimal.ZERO, reward);
        } catch (IOException | RuntimeException exception) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not deposit Vegetal Essence for harvest by " + player.getUniqueId() + ".", exception);
        }
    }

    private boolean hasSilkTouch(ItemStack tool) {
        return tool != null && tool.getEnchantmentLevel(Enchantment.SILK_TOUCH) > 0;
    }

    private void markPlaced(org.bukkit.block.Block block) {
        try {
            placements.mark(block);
        } catch (IOException exception) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not persist player-placed harvest block at " + describe(block) + ".", exception);
        }
    }

    private void removePlaced(org.bukkit.block.Block block) {
        try {
            placements.remove(block);
        } catch (IOException exception) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not update harvest placement data at " + describe(block) + ".", exception);
        }
    }

    private String describe(org.bukkit.block.Block block) {
        return block.getWorld().getName() + "," + block.getX() + "," + block.getY() + "," + block.getZ();
    }
}
