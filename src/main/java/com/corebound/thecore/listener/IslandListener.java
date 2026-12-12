package com.corebound.thecore.listener;

import com.corebound.thecore.TheCorePlugin;
import com.corebound.thecore.island.IslandData;
import com.corebound.thecore.island.IslandSettings;
import com.corebound.thecore.island.IslandService;
import com.corebound.thecore.message.Messages;
import com.corebound.thecore.world.SpawnService;
import io.papermc.paper.event.entity.EntityMoveEvent;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Projectile;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;

public final class IslandListener implements Listener {
    @FunctionalInterface
    private interface Cancellation {
        void set(boolean cancelled);
    }

    private final TheCorePlugin plugin;
    private final IslandService islandService;
    private final Messages messages;
    private final SpawnService spawnService;
    private final NamespacedKey mobIslandKey;
    private final Set<UUID> joinFallProtection = ConcurrentHashMap.newKeySet();
    private final Set<UUID> pendingVoidRescues = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> nextStormStrike = new ConcurrentHashMap<>();
    private final Map<UUID, EnvironmentSnapshot> playerEnvironments = new ConcurrentHashMap<>();
    private long environmentTick;

    private record EnvironmentSnapshot(UUID islandOwner, IslandSettings settings) {
    }

    public IslandListener(
            TheCorePlugin plugin,
            IslandService islandService,
            Messages messages,
            SpawnService spawnService) {
        this.plugin = plugin;
        this.islandService = islandService;
        this.messages = messages;
        this.spawnService = spawnService;
        mobIslandKey = new NamespacedKey(plugin, "mob_island_boundary");
        plugin.getServer().getGlobalRegionScheduler()
                .runAtFixedRate(plugin, task -> applyStormEffects(), 20L, 20L);
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        islandService.islandAt(event.getBlock().getLocation()).ifPresent(island -> {
            boolean mayBreak = hasBuildBypass(event.getPlayer())
                    || islandService.hasBypass(event.getPlayer().getUniqueId())
                    || island.owner().equals(event.getPlayer().getUniqueId())
                    || island.members().containsKey(event.getPlayer().getUniqueId())
                    || (plugin.getConfig().getBoolean("protection.allow-trusted-break", true)
                            && island.coops().contains(event.getPlayer().getUniqueId()));
            if (!mayBreak) {
                event.setCancelled(true);
                messages.send(event.getPlayer(), "island-protected");
            }
        });
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        protectBlock(event.getPlayer(), event.getBlock().getLocation(), cancelled -> event.setCancelled(cancelled));
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getClickedBlock() != null
                && isEnchantingTableInteraction(event.getClickedBlock().getType(), event.getAction())) {
            event.setCancelled(true);
            return;
        }
        if (plugin.getConfig().getBoolean("protection.allow-visitor-interact", false)
                || event.getClickedBlock() == null) {
            return;
        }
        protectBlock(event.getPlayer(), event.getClickedBlock().getLocation(),
                cancelled -> event.setCancelled(cancelled));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEnchantingInventoryOpen(InventoryOpenEvent event) {
        if (event.getInventory().getType() == InventoryType.ENCHANTING) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEnchantingInventoryClick(InventoryClickEvent event) {
        if (event.getView().getTopInventory().getType() == InventoryType.ENCHANTING) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEnchantingInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getType() == InventoryType.ENCHANTING) {
            event.setCancelled(true);
        }
    }

    static boolean isEnchantingTableInteraction(Material material, Action action) {
        return material == Material.ENCHANTING_TABLE && action == Action.RIGHT_CLICK_BLOCK;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        protectBlock(
                event.getPlayer(),
                event.getBlockClicked().getRelative(event.getBlockFace()).getLocation(),
                cancelled -> event.setCancelled(cancelled));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        protectBlock(event.getPlayer(), event.getBlockClicked().getLocation(),
                cancelled -> event.setCancelled(cancelled));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!player.hasPlayedBefore() && spawnService.isConfigured()) {
            player.getScheduler().run(plugin, task -> {
                if (player.isOnline()) {
                    spawnService.teleport(player);
                }
            }, null);
        }
        player.getScheduler().run(plugin, task -> {
            if (player.isOnline()) {
                islandService.refreshBorder(player);
                refreshPlayerEnvironment(player);
                islandService.refreshIslandFlight(player);
                normalizeIslandSpawnBiome(player.getLocation().getChunk());
                islandService.islandIntersectingMobZone(player.getLocation())
                        .ifPresent(islandService::cleanupHostileMobsIfDisabled);
                islandService.islandAt(player.getLocation())
                        .filter(island -> islandService.isBannedFromIsland(player.getUniqueId(), island))
                        .ifPresent(island -> islandService.ejectFromIsland(player, island, "island-banned"));
            }
        }, null);
        if (!plugin.getConfig().getBoolean("protection.prevent-fall-damage-on-join", true)) {
            return;
        }

        UUID playerId = player.getUniqueId();
        joinFallProtection.add(playerId);
        player.setFallDistance(0);
        player.getScheduler().runDelayed(
                plugin, task -> joinFallProtection.remove(playerId), null, 100L);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (event.getTo() == null || sameBlock(event.getFrom(), event.getTo())) {
            return;
        }
        IslandData island = islandService.islandAt(event.getTo()).orElse(null);
        if (island != null && islandService.isBannedFromIsland(event.getPlayer().getUniqueId(), island)) {
            event.setCancelled(true);
            messages.send(event.getPlayer(), "island-banned");
            return;
        }
        refreshPlayerEnvironment(event.getPlayer(), island);
        islandService.updateBorder(event.getPlayer(), event.getTo());
        islandService.refreshIslandFlight(event.getPlayer());
        if (event.getPlayer().getLocation().clone().subtract(0, 0.05, 0)
                .getBlock().getType().isSolid()) {
            joinFallProtection.remove(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        islandService.updateBorder(player);
        refreshPlayerEnvironment(player);
        islandService.refreshIslandFlight(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleportEnvironment(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        player.getScheduler().run(plugin, task -> {
            if (player.isOnline()) {
                islandService.updateBorder(player);
                refreshPlayerEnvironment(player);
                islandService.refreshIslandFlight(player);
                normalizeIslandSpawnBiome(player.getLocation().getChunk());
            }
        }, null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onIslandTeleport(PlayerTeleportEvent event) {
        islandService.islandAt(event.getTo())
                .filter(island -> islandService.isBannedFromIsland(event.getPlayer().getUniqueId(), island))
                .ifPresent(island -> {
                    event.setCancelled(true);
                    messages.send(event.getPlayer(), "island-banned");
                });
    }

    /**
     * Deaths always send the player back to their island spawn when they belong to an
     * island, and to the global {@code /spawn} otherwise.
     */
    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        islandService.islandAt(event.getRespawnLocation())
                .filter(island -> islandService.isBannedFromIsland(player.getUniqueId(), island))
                .ifPresent(island -> messages.send(player, "island-banned"));

        IslandData home = islandService.islandForMember(player.getUniqueId()).orElse(null);
        Location destination = home != null && !islandService.isDeleting(home.owner())
                ? islandService.homeLocation(home)
                : spawnService.location();
        if (destination != null) {
            event.setRespawnLocation(destination);
        }

        player.getScheduler().run(plugin, task -> {
            if (player.isOnline()) {
                islandService.updateBorder(player);
                refreshPlayerEnvironment(player);
                islandService.refreshIslandFlight(player);
            }
        }, null);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        islandService.clearBypass(playerId);
        islandService.clearIslandChat(playerId);
        islandService.clearIslandFlight(playerId);
        playerEnvironments.remove(playerId);
        pendingVoidRescues.remove(playerId);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onIslandChat(AsyncChatEvent event) {
        UUID senderId = event.getPlayer().getUniqueId();
        if (!islandService.isIslandChatEnabled(senderId)) {
            return;
        }
        event.setCancelled(true);
        event.viewers().clear();
        Component message = event.message();
        event.getPlayer().getScheduler().run(
                plugin, task -> islandService.sendIslandChat(senderId, message), null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFallDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            islandService.islandAt(player.getLocation())
                    .filter(island -> !island.settings().damage())
                    .ifPresent(island -> event.setCancelled(true));
        }
        if (event.getEntity() instanceof Player player
                && event.getCause() == EntityDamageEvent.DamageCause.FALL
                && joinFallProtection.contains(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVoidDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        IslandData island = islandService.islandAt(player.getLocation()).orElse(null);
        if (!shouldRescueFromVoid(
                event.getCause(), player.getWorld().getUID(), islandService.islandWorld().getUID(), island != null)) {
            return;
        }

        // Cancel before scheduling so the void damage cannot kill the player while the teleport is queued.
        event.setCancelled(true);
        UUID playerId = player.getUniqueId();
        if (island == null || !pendingVoidRescues.add(playerId)) {
            return;
        }
        var scheduled = player.getScheduler().run(plugin, task -> {
            pendingVoidRescues.remove(playerId);
            if (!player.isOnline()
                    || !player.getWorld().getUID().equals(islandService.islandWorld().getUID())) {
                return;
            }
            IslandData currentIsland = islandService.islandAt(player.getLocation()).orElse(null);
            if (currentIsland == null || currentIsland.index() != island.index()) {
                return;
            }
            islandService.teleportHome(player, currentIsland);
        }, () -> pendingVoidRescues.remove(playerId));
        if (scheduled == null) {
            pendingVoidRescues.remove(playerId);
        }
    }

    static boolean shouldRescueFromVoid(
            EntityDamageEvent.DamageCause cause, UUID playerWorldId, UUID islandWorldId, boolean hasIsland) {
        return cause == EntityDamageEvent.DamageCause.VOID
                && playerWorldId != null
                && playerWorldId.equals(islandWorldId)
                && hasIsland;
    }

    @EventHandler(ignoreCancelled = true)
    public void onIslandPvp(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = null;
        if (event.getDamager() instanceof Player direct) {
            attacker = direct;
        } else if (event.getDamager() instanceof Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            if (shooter instanceof Player shooterPlayer) {
                attacker = shooterPlayer;
            }
        }
        if (attacker == null) {
            return;
        }
        islandService.islandAt(victim.getLocation())
                .filter(island -> !island.settings().pvp())
                .ifPresent(island -> event.setCancelled(true));
    }

    @EventHandler(ignoreCancelled = true)
    public void onIslandExplosion(EntityExplodeEvent event) {
        IslandData sourceIsland = islandService.islandAt(event.getLocation()).orElse(null);
        if (sourceIsland != null && !sourceIsland.settings().explosions()) {
            event.setCancelled(true);
            return;
        }
        event.blockList().removeIf(block -> islandService.islandAt(block.getLocation())
                .filter(island -> !island.settings().explosions())
                .isPresent());
    }

    @EventHandler(ignoreCancelled = true)
    public void onIslandBlockExplosion(BlockExplodeEvent event) {
        IslandData sourceIsland = islandService.islandAt(event.getBlock().getLocation()).orElse(null);
        if (sourceIsland != null && !sourceIsland.settings().explosions()) {
            event.setCancelled(true);
            return;
        }
        event.blockList().removeIf(block -> islandService.islandAt(block.getLocation())
                .filter(island -> !island.settings().explosions())
                .isPresent());
    }

    @EventHandler(ignoreCancelled = true)
    public void onFluidFlow(BlockFromToEvent event) {
        IslandData sourceIsland = islandService.islandAt(event.getBlock().getLocation()).orElse(null);
        IslandData targetIsland = islandService.islandAt(event.getToBlock().getLocation()).orElse(null);
        boolean isLava = event.getBlock().getType() == org.bukkit.Material.LAVA;
        if (sourceIsland != null && isFlowDisabled(sourceIsland.settings(), isLava)
                || targetIsland != null && isFlowDisabled(targetIsland.settings(), isLava)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onRedstoneChange(BlockRedstoneEvent event) {
        islandService.islandAt(event.getBlock().getLocation())
                .filter(island -> !island.settings().redstone())
                .ifPresent(island -> event.setNewCurrent(event.getOldCurrent()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        boolean hostile = event.getEntity() instanceof Enemy;
        IslandData island = islandService.islandAt(event.getLocation()).orElse(null);
        IslandData chunkIsland = island == null
                ? islandService.islandIntersectingMobZone(event.getLocation()).orElse(null)
                : null;
        IslandData settingsIsland = island != null ? island : chunkIsland;
        if (settingsIsland != null && IslandMobSpawnPolicy.shouldCancel(
                event.getSpawnReason(), hostile, island != null, island != null || chunkIsland != null,
                settingsIsland.settings())) {
            event.setCancelled(true);
            return;
        }
        if (event.getEntity() instanceof Mob && island != null) {
            bindMobToIsland(event.getEntity(), island);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMobMove(EntityMoveEvent event) {
        confineMob(event.getEntity(), event.getFrom(), event.getTo(), event::setCancelled);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMobTeleport(EntityTeleportEvent event) {
        if (event.getTo() != null) {
            confineMob(event.getEntity(), event.getFrom(), event.getTo(), event::setCancelled);
        }
    }

    private void confineMob(
            org.bukkit.entity.Entity entity,
            Location from,
            Location to,
            Cancellation cancel) {
        if (!(entity instanceof Mob)) {
            return;
        }

        Long assignedIsland = entity.getPersistentDataContainer().get(mobIslandKey, PersistentDataType.LONG);
        if (assignedIsland != null && islandService.islandByIndex(assignedIsland).isEmpty()) {
            entity.getPersistentDataContainer().remove(mobIslandKey);
            assignedIsland = null;
        }
        if (to.getWorld() == null
                || !to.getWorld().getUID().equals(islandService.islandWorld().getUID())) {
            if (assignedIsland != null) {
                cancel.set(true);
            }
            return;
        }

        IslandData originIsland = islandService.islandAt(from).orElse(null);
        IslandData destinationIsland = islandService.islandAt(to).orElse(null);
        Long originIndex = originIsland == null ? null : originIsland.index();
        Long destinationIndex = destinationIsland == null ? null : destinationIsland.index();
        boolean hostileMobsEnabled = destinationIsland == null || destinationIsland.settings().hostileMobs();
        if (IslandMobBoundaryPolicy.shouldCancelMove(
                assignedIsland, originIndex, destinationIndex, entity instanceof Enemy, hostileMobsEnabled)) {
            cancel.set(true);
            return;
        }

        if (assignedIsland == null) {
            IslandData island = originIsland != null ? originIsland : destinationIsland;
            if (island == null) {
                return;
            }
            bindMobToIsland(entity, island);
        }
    }

    private void bindMobToIsland(org.bukkit.entity.Entity entity, IslandData island) {
        entity.getPersistentDataContainer().set(mobIslandKey, PersistentDataType.LONG, island.index());
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (org.bukkit.entity.Entity entity : event.getEntities()) {
            if (!(entity instanceof Mob)) {
                continue;
            }

            Long assignedIndex = entity.getPersistentDataContainer().get(mobIslandKey, PersistentDataType.LONG);
            IslandData island = assignedIndex == null
                    ? null
                    : islandService.islandByIndex(assignedIndex).orElse(null);
            boolean hasAssignment = assignedIndex != null && island != null;
            if (island == null) {
                island = islandService.islandAt(entity.getLocation()).orElse(null);
            }
            IslandData currentIsland = islandService.islandAt(entity.getLocation()).orElse(null);
            boolean insideIsland = island != null && currentIsland != null
                    && currentIsland.index() == island.index();
            if (island == null && !hasAssignment) {
                island = islandService.islandIntersectingMobZone(entity.getLocation()).orElse(null);
            }
            if (entity instanceof Enemy && island != null
                    && IslandMobSpawnPolicy.shouldRemoveLoadedHostile(
                            entity.getEntitySpawnReason(), insideIsland, true, island.settings().hostileMobs())) {
                entity.remove();
                continue;
            }
            if (island == null) {
                continue;
            }

            bindMobToIsland(entity, island);
            if (!insideIsland) {
                entity.teleport(clampInsideIsland(entity.getLocation(), island));
            }
        }
    }

    private Location clampInsideIsland(Location location, IslandData island) {
        double radius = Math.max(0.0, islandService.islandRadius(island) - 0.75);
        double centerX = island.centerX() + 0.5;
        double centerZ = island.centerZ() + 0.5;
        double x = Math.max(centerX - radius, Math.min(centerX + radius, location.getX()));
        double z = Math.max(centerZ - radius, Math.min(centerZ + radius, location.getZ()));
        return new Location(location.getWorld(), x, location.getY(), z, location.getYaw(), location.getPitch());
    }

    @EventHandler
    public void onIslandChunkLoad(ChunkLoadEvent event) {
        normalizeIslandSpawnBiome(event.getChunk());
    }

    private void normalizeIslandSpawnBiome(Chunk chunk) {
        org.bukkit.World world = islandService.islandWorld();
        if (!chunk.getWorld().getUID().equals(world.getUID())) {
            return;
        }

        int minHeight = world.getMinHeight();
        int maxHeight = world.getMaxHeight();
        int blockX = chunk.getX() << 4;
        int blockZ = chunk.getZ() << 4;
        for (int localX = 0; localX < 16; localX += 4) {
            for (int localZ = 0; localZ < 16; localZ += 4) {
                Location sample = new Location(world, blockX + localX, minHeight, blockZ + localZ);
                if (islandService.islandAt(sample).isEmpty()) {
                    continue;
                }
                for (int y = minHeight; y < maxHeight; y += 4) {
                    Block block = chunk.getBlock(localX, y, localZ);
                    if (block.getBiome() != Biome.PLAINS) {
                        block.setBiome(Biome.PLAINS);
                    }
                }
            }
        }
    }

    private void protectBlock(Player player, Location location, Cancellation cancel) {
        islandService.islandAt(location).ifPresent(island -> {
            boolean mayBuild = hasBuildBypass(player)
                    || islandService.canBuild(island, player.getUniqueId());
            if (!mayBuild) {
                cancel.set(true);
                messages.send(player, "island-protected");
            }
        });
    }

    private boolean hasBuildBypass(Player player) {
        return player.hasPermission("thecore.build") || player.hasPermission("thecore.*");
    }

    private boolean isFlowDisabled(IslandSettings settings, boolean lava) {
        return lava ? !settings.lavaFlow() : !settings.waterFlow();
    }

    private void refreshPlayerEnvironment(Player player) {
        refreshPlayerEnvironment(player, islandService.islandAt(player.getLocation()).orElse(null));
    }

    private void refreshPlayerEnvironment(Player player, IslandData island) {
        EnvironmentSnapshot current = island == null
                ? null
                : new EnvironmentSnapshot(island.owner(), island.settings());
        UUID playerId = player.getUniqueId();
        if (java.util.Objects.equals(playerEnvironments.get(playerId), current)) {
            return;
        }
        if (current == null) {
            playerEnvironments.remove(playerId);
            islandService.applyPersonalEnvironment(player, null);
            return;
        }
        playerEnvironments.put(playerId, current);
        islandService.applyPersonalEnvironment(player, current.settings());
    }

    private void applyStormEffects() {
        environmentTick += 20;
        for (IslandData island : islandService.allIslands()) {
            if (!island.settings().alwaysThunderstorm()) {
                nextStormStrike.remove(island.owner());
                continue;
            }
            long nextStrike = nextStormStrike.getOrDefault(island.owner(), environmentTick);
            if (environmentTick < nextStrike) {
                continue;
            }
            int radius = (int) plugin.getConfig().getDouble("world.island-radius", 35);
            int x = Math.toIntExact(island.centerX())
                    + ThreadLocalRandom.current().nextInt(-radius, radius + 1);
            int z = Math.toIntExact(island.centerZ())
                    + ThreadLocalRandom.current().nextInt(-radius, radius + 1);
            plugin.getServer().getRegionScheduler().run(
                    plugin, islandService.islandWorld(), x >> 4, z >> 4, task -> {
                        int y = Math.min(islandService.islandWorld().getMaxHeight() - 1,
                                islandService.islandWorld().getHighestBlockYAt(x, z) + 1);
                        islandService.islandWorld().strikeLightningEffect(
                                new Location(islandService.islandWorld(), x, y, z));
                    });
            nextStormStrike.put(island.owner(),
                    environmentTick + ThreadLocalRandom.current().nextLong(120L, 241L));
        }
    }

    private boolean sameBlock(Location first, Location second) {
        return first.getWorld() == second.getWorld()
                && first.getBlockX() == second.getBlockX()
                && first.getBlockY() == second.getBlockY()
                && first.getBlockZ() == second.getBlockZ();
    }
}
