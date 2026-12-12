package com.corebound.thecore.island;

import com.corebound.thecore.TheCorePlugin;
import com.corebound.thecore.incremental.IslandCreatedEvent;
import com.corebound.thecore.message.Messages;
import com.corebound.thecore.world.SpawnService;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormat;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardReader;
import com.sk89q.worldedit.function.operation.Operation;
import com.sk89q.worldedit.function.operation.Operations;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.world.block.BlockTypes;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Player;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.WeatherType;
import org.bukkit.structure.Structure;
import net.kyori.adventure.text.Component;

public final class IslandService {
    private static final String SCHEMATIC_ERROR =
            "Base schematic file not found in plugins/Corebound/schematics/. Aborting island creation.";

    private final TheCorePlugin plugin;
    private final World world;
    private final IslandRepository repository;
    private final Messages messages;
    private final IslandSounds sounds;
    private final SpawnService spawnService;
    private IslandPermissions permissions;
    private long gridDistance;
    private double islandRadius;
    private double mobSpawnPadding;
    private final Set<UUID> pendingOwners = ConcurrentHashMap.newKeySet();
    private final Set<String> pendingNames = ConcurrentHashMap.newKeySet();
    private final Set<UUID> islandBypass = ConcurrentHashMap.newKeySet();
    private final Map<UUID, IslandInvite> invites = new ConcurrentHashMap<>();
    private final Set<UUID> islandChats = ConcurrentHashMap.newKeySet();
    private final Set<UUID> islandFlightEnabled = ConcurrentHashMap.newKeySet();
    private final Set<UUID> deletingIslands = ConcurrentHashMap.newKeySet();

    private record IslandInvite(UUID inviter, UUID islandOwner, String islandName, ScheduledTask expiry) {
    }

    public IslandService(
            TheCorePlugin plugin,
            World world,
            IslandRepository repository,
            Messages messages,
            IslandSounds sounds,
            SpawnService spawnService) {
        this.plugin = plugin;
        this.world = world;
        this.repository = repository;
        this.messages = messages;
        this.sounds = sounds;
        this.spawnService = spawnService;
        gridDistance = plugin.getConfig().getLong("world.distance-between-islands", 3000);
        islandRadius = plugin.getConfig().getDouble("world.island-radius", 35);
        mobSpawnPadding = mobSpawnPadding(plugin.getConfig());
        this.permissions = IslandPermissions.load(
                plugin.getDataFolder().toPath().resolve("is/is_perms.yml").toFile(), messages);
    }

    public boolean toggleIslandFlight(Player player) {
        UUID playerId = player.getUniqueId();
        IslandData island = islandAt(player.getLocation()).orElse(null);
        if (island == null) {
            player.setFlying(false);
            player.setAllowFlight(false);
            islandFlightEnabled.remove(playerId);
            messages.send(player, "fly-outside-island");
            return false;
        }

        if (!canFlyOnIsland(player, island)) {
            player.setFlying(false);
            player.setAllowFlight(false);
            islandFlightEnabled.remove(playerId);
            messages.send(player, "fly-permission-denied");
            return false;
        }

        if (islandFlightEnabled.remove(playerId)) {
            player.setFlying(false);
            player.setAllowFlight(false);
            messages.send(player, "fly-disabled");
            return false;
        }
        islandFlightEnabled.add(playerId);
        player.setAllowFlight(true);
        messages.send(player, "fly-enabled");
        return true;
    }

    public void clearIslandFlight(UUID playerId) {
        islandFlightEnabled.remove(playerId);
    }

    public void refreshIslandFlight(Player player) {
        IslandData island = islandAt(player.getLocation()).orElse(null);
        if (island == null) {
            islandFlightEnabled.remove(player.getUniqueId());
            player.setFlying(false);
            player.setAllowFlight(false);
            return;
        }
        if (!islandFlightEnabled.contains(player.getUniqueId())
                || !canFlyOnIsland(player, island)) {
            islandFlightEnabled.remove(player.getUniqueId());
            player.setFlying(false);
            player.setAllowFlight(false);
            return;
        }
        player.setAllowFlight(true);
    }

    public boolean canFlyOnIsland(Player player, IslandData island) {
        return hasBypass(player.getUniqueId())
                || island.hasPermission(player.getUniqueId(), IslandPermission.FLY);
    }

    public void reloadConfiguration() {
        long newGridDistance = plugin.getConfig().getLong("world.distance-between-islands", 3000);
        double newIslandRadius = plugin.getConfig().getDouble("world.island-radius", 35);
        int maxRadiusLevel = plugin.getConfig().getInt("island-upgrades.radius.max-level", 5);
        int radiusIncrease = plugin.getConfig().getInt("island-upgrades.radius.increase-per-level", 5);
        double maximumIslandRadius = newIslandRadius + (double) maxRadiusLevel * radiusIncrease;
        if (newGridDistance <= 0 || !Double.isFinite(newIslandRadius) || newIslandRadius <= 0
                || maxRadiusLevel < 0 || radiusIncrease < 1
                || newGridDistance <= maximumIslandRadius * 2) {
            throw new IllegalArgumentException("Invalid world island spacing or radius in config.yml.");
        }
        if (newGridDistance != gridDistance && !repository.all().isEmpty()) {
            throw new IllegalArgumentException(
                    "world.distance-between-islands cannot change while island data exists.");
        }
        IslandPermissions newPermissions = IslandPermissions.load(
                plugin.getDataFolder().toPath().resolve("is/is_perms.yml").toFile(), messages);
        gridDistance = newGridDistance;
        islandRadius = newIslandRadius;
        mobSpawnPadding = mobSpawnPadding(plugin.getConfig());
        permissions = newPermissions;
    }

    private static double mobSpawnPadding(org.bukkit.configuration.file.FileConfiguration config) {
        double padding = config.getDouble("world.mob-spawn-padding", 48);
        return Double.isFinite(padding) && padding >= 0 ? padding : 48;
    }

    public boolean create(Player player, String islandName) {
        if (!islandName.matches("[A-Za-z0-9_]{3,16}")) {
            messages.send(player, "invalid-island-name");
            return false;
        }
        UUID owner = player.getUniqueId();
        String normalizedName = islandName.toLowerCase(Locale.ROOT);
        if (repository.forPlayer(owner).isPresent() || pendingOwners.contains(owner)) {
            messages.send(player, repository.byMember(owner).isPresent() ? "already-island-member" : "already-has-island");
            return false;
        }
        if (repository.byName(islandName).isPresent() || pendingNames.contains(normalizedName)) {
            messages.send(player, "island-name-taken");
            return false;
        }

        String schematicName = plugin.getConfig().getString("world.default-schematic", "default.schem");
        Path schematicsFolder = new File(plugin.getDataFolder(), "schematics").toPath().toAbsolutePath().normalize();
        Path schematicPath = schematicsFolder.resolve(schematicName).normalize();
        if (!schematicPath.startsWith(schematicsFolder)) {
            messages.send(player, "schematic-format");
            return false;
        }
        File schematic = schematicPath.toFile();
        if (!schematic.isFile()) {
            plugin.getLogger().severe(SCHEMATIC_ERROR);
            messages.send(player, "schematic-missing");
            return false;
        }
        String lowerName = schematic.getName().toLowerCase(Locale.ROOT);
        boolean isNbt = lowerName.endsWith(".nbt");
        boolean isSchematic = lowerName.endsWith(".schem");
        if (!isNbt && !isSchematic) {
            messages.send(player, "schematic-format");
            return false;
        }

        Structure structure = null;
        try {
            if (isNbt) {
                structure = Bukkit.getStructureManager().loadStructure(schematic);
            }
        } catch (IOException | IllegalArgumentException exception) {
            plugin.getLogger().severe("Could not load island structure '" + schematic.getName() + "': "
                    + exception.getMessage());
            messages.send(player, "structure-load-failed");
            return false;
        }
        if (isNbt && structure == null) {
            plugin.getLogger().severe("Paper returned no structure for " + schematic.getAbsolutePath() + ".");
            messages.send(player, "structure-load-failed");
            return false;
        }
        pendingOwners.add(owner);
        pendingNames.add(normalizedName);
        long index;
        try {
            index = repository.reserveNextIndex();
        } catch (IOException exception) {
            releasePending(owner, normalizedName);
            plugin.getLogger().severe("Could not reserve an island grid slot: " + exception.getMessage());
            messages.send(player, "data-save-failed");
            return false;
        }
        IslandCoordinates coordinates = IslandGrid.coordinates(
                index, plugin.getConfig().getLong("world.distance-between-islands", 3000));
        if (isSchematic) {
            try {
                pasteSchematicAsync(owner, islandName, normalizedName, index, coordinates, schematic);
            } catch (IllegalArgumentException | IllegalStateException exception) {
                releasePending(owner, normalizedName);
                plugin.getLogger().severe("Could not schedule island structure paste: " + exception.getMessage());
                messages.send(player, "structure-place-failed");
                return false;
            }
            messages.send(player, "island-creating", java.util.Map.of("name", islandName));
            return true;
        }

        if (structure == null) {
            plugin.getLogger().severe("Paper returned no structure for " + schematic.getAbsolutePath() + ".");
            messages.send(player, "structure-load-failed");
            releasePending(owner, normalizedName);
            return false;
        }
        try {
            structure.place(
                    new Location(world, coordinates.x(), 100, coordinates.z()),
                    true,
                    StructureRotation.NONE,
                    Mirror.NONE,
                    0,
                    1.0f,
                    new Random());
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().severe("Could not place island structure '" + schematic.getName() + "': "
                    + exception.getMessage());
            messages.send(player, "structure-place-failed");
            releasePending(owner, normalizedName);
            return false;
        }
        try {
            return finishCreation(owner, islandName, index, coordinates);
        } finally {
            releasePending(owner, normalizedName);
        }
    }

    private void pasteSchematicAsync(
            UUID owner, String islandName, String normalizedName, long index,
            IslandCoordinates coordinates, File schematic) {
        com.sk89q.worldedit.world.World editWorld = BukkitAdapter.adapt(world);
        BlockVector3 target = BlockVector3.at(
                Math.toIntExact(coordinates.x()), 100, Math.toIntExact(coordinates.z()));

        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            try {
                ClipboardFormat format = ClipboardFormats.findByFile(schematic);
                if (format == null) {
                    throw new IOException("No WorldEdit clipboard format recognized " + schematic.getName() + ".");
                }

                Clipboard clipboard;
                try (ClipboardReader reader = format.getReader(Files.newInputStream(schematic.toPath()))) {
                    clipboard = reader.read();
                }

                try (EditSession editSession = WorldEdit.getInstance().newEditSession(editWorld)) {
                    // Island foundation pastes are synthetic and are never exposed as a player undo.
                    // Disabling history avoids FAWE writing a compressed undo record per island.
                    editSession.setTrackingHistory(false);
                    editSession.setFastMode(true);
                    Operation operation = new ClipboardHolder(clipboard)
                            .createPaste(editSession)
                            .to(target)
                            .ignoreAirBlocks(false)
                            .build();
                    Operations.complete(operation);
                }

                plugin.getServer().getGlobalRegionScheduler().run(plugin, regionTask -> {
                    try {
                        finishCreation(owner, islandName, index, coordinates);
                    } finally {
                        releasePending(owner, normalizedName);
                    }
                });
            } catch (IOException | WorldEditException | RuntimeException exception) {
                plugin.getLogger().log(
                        Level.SEVERE,
                        "Could not asynchronously paste island structure '" + islandName + "'.",
                        exception);
                plugin.getServer().getGlobalRegionScheduler().run(plugin, regionTask -> {
                    Player player = Bukkit.getPlayer(owner);
                    if (player != null) {
                        player.getScheduler().run(plugin,
                                playerTask -> messages.send(player, "structure-place-failed"), null);
                    }
                    releasePending(owner, normalizedName);
                });
            }
        });
    }

    private boolean finishCreation(UUID owner, String islandName, long index, IslandCoordinates coordinates) {
        IslandData island = new IslandData(
                owner, islandName, index, coordinates.x(), coordinates.z(), true, System.currentTimeMillis(),
                java.util.Map.of(), java.util.Map.of(), java.util.Set.of(), java.util.Set.of(),
                IslandSettings.defaults(), permissions.defaultsForIsland(), java.util.Map.of(),
                java.util.Map.of(), null);
        try {
            repository.add(island);
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not persist island '" + islandName + "': " + exception.getMessage());
            Player player = Bukkit.getPlayer(owner);
            if (player != null) {
                messages.send(player, "data-save-failed");
            }
            return false;
        }
        Bukkit.getPluginManager().callEvent(new IslandCreatedEvent(island));
        Player player = Bukkit.getPlayer(owner);
        if (player != null) {
            player.getScheduler().run(plugin, task -> {
                sounds.play(player, "sounds.island-created");
                if (!teleport(player, island)) {
                    messages.send(player, "teleport-failed");
                    return;
                }
                messages.send(player, "island-created", java.util.Map.of("name", islandName));
            }, null);
        }
        return true;
    }

    private void releasePending(UUID owner, String normalizedName) {
        pendingOwners.remove(owner);
        pendingNames.remove(normalizedName);
    }

    public Optional<IslandData> islandByIndex(long index) {
        return repository.byIndex(index);
    }

    public Optional<IslandData> islandAt(Location location) {
        if (location.getWorld() == null || !location.getWorld().getUID().equals(world.getUID())) {
            return Optional.empty();
        }

        if (gridDistance <= 0) {
            return Optional.empty();
        }
        long gridX = Math.round(location.getBlockX() / (double) gridDistance);
        long gridZ = Math.round(location.getBlockZ() / (double) gridDistance);
        long index;
        try {
            index = IslandGrid.indexAt(gridX, gridZ);
        } catch (IllegalArgumentException | ArithmeticException exception) {
            return Optional.empty();
        }
        return repository.byIndex(index)
                .filter(island -> IslandSpawnArea.containsBlock(
                        location.getBlockX(), location.getBlockZ(), island.centerX(), island.centerZ(),
                        islandRadius(island)));
    }

    /**
     * Returns the island whose play area intersects the location's chunk, if any.
     * This is intentionally broader than {@link #islandAt(Location)} and is only for
     * spawn checks that must also reject mobs appearing just beyond an island border.
     */
    public Optional<IslandData> islandIntersectingChunk(Location location) {
        return islandIntersectingChunk(location, 0.0);
    }

    /**
     * Returns the island whose hostile-mob exclusion zone intersects the location's chunk.
     * The zone extends {@code world.mob-spawn-padding} blocks past the protected island radius
     * so mobs cannot spawn on decorative terrain that sits outside the world border.
     */
    public Optional<IslandData> islandIntersectingMobZone(Location location) {
        return islandIntersectingChunk(location, mobSpawnPadding);
    }

    private Optional<IslandData> islandIntersectingChunk(Location location, double padding) {
        if (location.getWorld() == null || !location.getWorld().getUID().equals(world.getUID())
                || gridDistance <= 0) {
            return Optional.empty();
        }

        int chunkX = Math.floorDiv(location.getBlockX(), 16);
        int chunkZ = Math.floorDiv(location.getBlockZ(), 16);
        long nearestGridX = Math.round((chunkX * 16.0 + 7.5) / gridDistance);
        long nearestGridZ = Math.round((chunkZ * 16.0 + 7.5) / gridDistance);
        for (long gridX = nearestGridX - 1; gridX <= nearestGridX + 1; gridX++) {
            for (long gridZ = nearestGridZ - 1; gridZ <= nearestGridZ + 1; gridZ++) {
                try {
                    Optional<IslandData> candidate = repository.byIndex(IslandGrid.indexAt(gridX, gridZ))
                            .filter(island -> IslandSpawnArea.intersectsChunk(
                                    chunkX, chunkZ, island.centerX(), island.centerZ(),
                                    islandRadius(island) + padding));
                    if (candidate.isPresent()) {
                        return candidate;
                    }
                } catch (IllegalArgumentException | ArithmeticException ignored) {
                    // A candidate outside the spiral's representable grid cannot contain an island.
                }
            }
        }
        return Optional.empty();
    }

    /** Radius of the no-hostile-spawn zone, including decorative terrain outside the border. */
    public double mobSpawnRadius(IslandData island) {
        return islandRadius(island) + mobSpawnPadding;
    }

    public boolean isInMobZone(Location location, IslandData island) {
        return location.getWorld() != null
                && location.getWorld().getUID().equals(world.getUID())
                && IslandSpawnArea.containsBlock(
                        location.getBlockX(), location.getBlockZ(),
                        island.centerX(), island.centerZ(), mobSpawnRadius(island));
    }

    public double islandRadius() {
        return islandRadius;
    }

    public double islandRadius(IslandData island) {
        return islandRadius + (double) island.upgrades().radiusLevel()
                * plugin.getConfig().getInt("island-upgrades.radius.increase-per-level", 5);
    }

    public int memberCapacity(IslandData island) {
        return plugin.getConfig().getInt("island-upgrades.members.base-capacity", 2)
                + island.upgrades().memberCapacityLevel()
                        * plugin.getConfig().getInt("island-upgrades.members.increase-per-level", 1);
    }

    public void refreshIslandBorder(IslandData island) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.getScheduler().run(plugin, task -> islandAt(player.getLocation())
                    .filter(current -> current.owner().equals(island.owner()))
                    .ifPresent(current -> applyBorder(player, current)), null);
        }
    }

    public boolean toggleBypass(UUID playerId) {
        if (islandBypass.remove(playerId)) {
            return false;
        }
        islandBypass.add(playerId);
        return true;
    }

    public boolean hasBypass(UUID playerId) {
        return islandBypass.contains(playerId);
    }

    public boolean canBuild(IslandData island, UUID playerId) {
        return island.canBuild(playerId) || hasBypass(playerId);
    }

    public void refreshIslandEnvironment(IslandData island) {
        if (!island.settings().hostileMobs()) {
            removeHostileMobs(island);
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.getScheduler().run(plugin, task -> islandAt(player.getLocation())
                    .filter(current -> current.owner().equals(island.owner()))
                    .ifPresent(current -> applyPersonalEnvironment(player, island.settings())), null);
        }
    }

    /** Removes already-loaded hostiles when hostile mobs are disabled on the island. */
    public void cleanupHostileMobsIfDisabled(IslandData island) {
        if (!island.settings().hostileMobs()) {
            removeHostileMobs(island);
        }
    }

    private void removeHostileMobs(IslandData island) {
        double radius = mobSpawnRadius(island);
        int minChunkX = Math.floorDiv((int) Math.floor(island.centerX() - radius), 16);
        int maxChunkX = Math.floorDiv((int) Math.ceil(island.centerX() + radius), 16);
        int minChunkZ = Math.floorDiv((int) Math.floor(island.centerZ() - radius), 16);
        int maxChunkZ = Math.floorDiv((int) Math.ceil(island.centerZ() + radius), 16);
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                if (!world.isChunkLoaded(chunkX, chunkZ)) {
                    // Unloaded chunks are handled by EntitiesLoadEvent when they load.
                    continue;
                }
                int targetChunkX = chunkX;
                int targetChunkZ = chunkZ;
                Location location = new Location(world, chunkX * 16.0 + 8.0, world.getMinHeight(),
                        chunkZ * 16.0 + 8.0);
                try {
                    plugin.getServer().getRegionScheduler().run(plugin, location, task -> {
                        if (!world.isChunkLoaded(targetChunkX, targetChunkZ)) {
                            return;
                        }
                        for (Entity entity : world.getChunkAt(targetChunkX, targetChunkZ).getEntities()) {
                            if (entity instanceof Enemy && isInMobZone(entity.getLocation(), island)) {
                                entity.remove();
                            }
                        }
                    });
                } catch (RuntimeException exception) {
                    plugin.getLogger().log(Level.SEVERE,
                            "Could not schedule hostile mob cleanup for island " + island.index() + ".",
                            exception);
                }
            }
        }
    }

    public void applyPersonalEnvironment(Player player, IslandSettings settings) {
        if (settings == null) {
            player.resetPlayerTime();
            player.resetPlayerWeather();
            return;
        }
        if (settings.alwaysDay()) {
            player.setPlayerTime(1000L, false);
        } else if (settings.alwaysNoon()) {
            player.setPlayerTime(6000L, false);
        } else if (settings.alwaysNight()) {
            player.setPlayerTime(13000L, false);
        } else if (settings.alwaysMidnight()) {
            player.setPlayerTime(18000L, false);
        } else {
            player.resetPlayerTime();
        }
        if (settings.alwaysSunny() || !settings.rainCycle()) {
            player.setPlayerWeather(WeatherType.CLEAR);
        } else if (settings.alwaysRainy() || settings.alwaysThunderstorm() || !settings.thunderCycle()) {
            player.setPlayerWeather(WeatherType.DOWNFALL);
        } else {
            player.resetPlayerWeather();
        }
    }

    public Optional<IslandData> islandForMember(UUID playerId) {
        return repository.forPlayer(playerId);
    }

    public List<IslandData> allIslands() {
        return repository.all();
    }

    public boolean hasPermission(IslandData island, UUID playerId, IslandPermission permission) {
        return island.hasPermission(playerId, permission);
    }

    public boolean setPermissionMinimum(
            Player actor, IslandData island, IslandPermission permission, IslandRank rank) {
        try {
            IslandData updated = island.withPermissionMinimum(permission, rank);
            repository.replace(updated);
            refreshFlightForIslandMembers(updated, permission);
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not update " + permission.configKey() + " permission for island '"
                    + island.name() + "': " + exception.getMessage());
            messages.send(actor, "data-save-failed");
            return false;
        }
        logPermissionChange(actor, island, "island-permission-audit-minimum", Map.of(
                "permission", messages.text("permission-" + permission.configKey()),
                "rank", messages.legacy(rank.messageKey())));
        return true;
    }

    public boolean setPermissionOverride(
            Player actor, IslandData island, UUID target, IslandPermission permission, boolean enabled) {
        try {
            IslandData updated = island.withPermissionOverride(target, permission, enabled);
            repository.replace(updated);
            if (permission == IslandPermission.FLY) {
                refreshFlightForPlayer(target);
            }
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not update an individual permission for island '"
                    + island.name() + "': " + exception.getMessage());
            messages.send(actor, "data-save-failed");
            return false;
        }
        logPermissionChange(actor, island, "island-permission-audit-user", Map.of(
                "permission", messages.text("permission-" + permission.configKey()),
                "target", playerName(target),
                "status", messages.text(enabled ? "permission-enabled" : "permission-disabled")));
        return true;
    }

    public boolean setAllPermissionsOverride(
            Player actor, IslandData island, UUID target, boolean enabled) {
        try {
            IslandData updated = island.withAllPermissions(target, enabled);
            repository.replace(updated);
            refreshFlightForPlayer(target);
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not update all individual permissions for island '"
                    + island.name() + "': " + exception.getMessage());
            messages.send(actor, "data-save-failed");
            return false;
        }
        logPermissionChange(actor, island, "island-permission-audit-all", Map.of(
                "target", playerName(target),
                "status", messages.text(enabled ? "permission-enabled" : "permission-disabled")));
        return true;
    }

    private void refreshFlightForIslandMembers(IslandData island, IslandPermission permission) {
        if (permission != IslandPermission.FLY) {
            return;
        }
        island.members().keySet().forEach(this::refreshFlightForPlayer);
    }

    private void refreshFlightForPlayer(UUID playerId) {
        Player target = Bukkit.getPlayer(playerId);
        if (target == null) {
            return;
        }
        target.getScheduler().run(plugin, task -> refreshIslandFlight(target), null);
    }

    private void logPermissionChange(
            Player actor, IslandData island, String auditKey, Map<String, String> replacements) {
        if (actor.getUniqueId().equals(island.owner())) {
            return;
        }
        Player owner = Bukkit.getPlayer(island.owner());
        if (owner != null) {
            Map<String, String> auditReplacements = new HashMap<>(replacements);
            auditReplacements.put("user", actor.getName());
            messages.sendWithoutPrefix(owner, auditKey, auditReplacements);
        }
    }

    public boolean setSpawn(Player actor, IslandData island) {
        if (islandAt(actor.getLocation())
                .filter(current -> current.owner().equals(island.owner()))
                .isEmpty()) {
            messages.send(actor, "island-spawn-must-be-on-island");
            return false;
        }
        try {
            repository.replace(island.withSpawn(IslandSpawn.from(actor.getLocation())));
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not set spawn for island '" + island.name() + "': "
                    + exception.getMessage());
            messages.send(actor, "data-save-failed");
            return false;
        }
        messages.send(actor, "island-spawn-set");
        return true;
    }

    /**
     * Resolves the location a player returns to for the given island: its custom island
     * spawn when one is set, otherwise the island center with the default height.
     */
    public Location homeLocation(IslandData island) {
        if (island == null) {
            return null;
        }
        return island.spawn() == null
                ? new Location(world, island.centerX() + 0.5, 102, island.centerZ() + 0.5)
                : island.spawn().toLocation(world);
    }

    public boolean teleportHome(Player player, IslandData island) {
        if (isDeleting(island.owner())) {
            return false;
        }
        Location destination = homeLocation(island);
        boolean teleported = player.teleport(destination);
        if (teleported) {
            applyBorder(player, island);
        }
        return teleported;
    }

    public boolean renameIsland(Player actor, IslandData island, String name) {
        if (!name.matches("[A-Za-z0-9_]{3,16}")) {
            messages.send(actor, "invalid-island-name");
            return false;
        }
        if (!island.name().equalsIgnoreCase(name) && repository.byName(name).isPresent()) {
            messages.send(actor, "island-name-taken");
            return false;
        }
        try {
            repository.replace(island.withName(name));
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not rename island '" + island.name() + "': "
                    + exception.getMessage());
            messages.send(actor, "data-save-failed");
            return false;
        }
        messages.send(actor, "island-renamed", Map.of("name", name));
        broadcastIslandMessage(island.withName(name), actor.getUniqueId(), "island-renamed-broadcast",
                Map.of("actor", actor.getName(), "name", name));
        return true;
    }

    public void broadcastIslandMessage(
            IslandData island, UUID excludedPlayer, String messageKey, Map<String, String> replacements) {
        Set<UUID> recipients = new HashSet<>(island.members().keySet());
        recipients.add(island.owner());
        recipients.remove(excludedPlayer);
        for (UUID recipientId : recipients) {
            Player recipient = Bukkit.getPlayer(recipientId);
            if (recipient != null) {
                messages.send(recipient, messageKey, replacements);
            }
        }
    }

    public boolean transferOwnership(Player actor, IslandData island, UUID newOwnerId) {
        if (!island.owner().equals(actor.getUniqueId()) || !island.members().containsKey(newOwnerId)
                || island.owner().equals(newOwnerId)) {
            messages.send(actor, "transfer-invalid-target");
            return false;
        }
        return transferOwnership(actor, island, newOwnerId, false);
    }

    public boolean transferOwnershipAdmin(Player actor, IslandData island, UUID newOwnerId) {
        if (!actor.hasPermission("thecore.admin") || island.owner().equals(newOwnerId)
                || island.bannedPlayers().contains(newOwnerId)) {
            messages.send(actor, "transfer-invalid-target");
            return false;
        }
        return transferOwnership(actor, island, newOwnerId, true);
    }

    private boolean transferOwnership(Player actor, IslandData island, UUID newOwnerId, boolean allowNonMember) {
        if (!allowNonMember && (!island.owner().equals(actor.getUniqueId())
                || !island.members().containsKey(newOwnerId)) || island.owner().equals(newOwnerId)) {
            messages.send(actor, "transfer-invalid-target");
            return false;
        }
        IslandData transferable = island.members().containsKey(newOwnerId)
                ? island
                : island.withMember(newOwnerId, true, System.currentTimeMillis());
        IslandData updated = transferable.withOwner(newOwnerId, System.currentTimeMillis());
        try {
            repository.transferOwnership(island.owner(), updated);
        } catch (IOException | IllegalStateException exception) {
            plugin.getLogger().severe("Could not transfer island '" + island.name() + "' to "
                    + newOwnerId + ": " + exception.getMessage());
            messages.send(actor, "data-save-failed");
            return false;
        }
        cancelInvitesForIsland(island.owner());
        Player newOwner = Bukkit.getPlayer(newOwnerId);
        String oldOwnerName = playerName(island.owner());
        if (newOwner != null) {
            messages.send(newOwner, "island-transfer-received", Map.of("name", oldOwnerName));
        }
        Map<String, String> transferNotice = Map.of(
                "name", playerName(newOwnerId),
                "rank", messages.text(IslandRank.ADMINISTRATOR.messageKey()));
        Player previousOwner = Bukkit.getPlayer(island.owner());
        if (previousOwner != null) {
            messages.send(previousOwner, "island-transfer-sent", transferNotice);
        }
        if (!actor.getUniqueId().equals(island.owner())) {
            messages.send(actor, "admin-transfer-success", Map.of(
                    "player", playerName(newOwnerId), "island", island.name()));
        }
        return true;
    }

    public boolean changeMemberRank(Player actor, IslandData island, UUID targetId, boolean promote) {
        if (targetId.equals(island.owner()) || !island.members().containsKey(targetId)) {
            messages.send(actor, "member-not-found");
            return false;
        }
        IslandRank actorRank = island.rank(actor.getUniqueId());
        IslandRank targetRank = island.rank(targetId);
        if (actorRank.level() <= targetRank.level()) {
            messages.send(actor, "rank-action-higher-only");
            return false;
        }
        if (promote && targetRank.level() >= IslandRank.ADMINISTRATOR.level()) {
            messages.send(actor, "rank-already-highest");
            return false;
        }
        if (!promote && targetRank == IslandRank.MEMBER) {
            messages.send(actor, "rank-already-lowest");
            return false;
        }
        IslandRank updatedRank = IslandRank.values()[targetRank.ordinal() + (promote ? 1 : -1)];
        try {
            repository.replace(island.withRank(targetId, updatedRank));
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not change rank of " + playerName(targetId) + " on island '"
                    + island.name() + "': " + exception.getMessage());
            messages.send(actor, "data-save-failed");
            return false;
        }
        String userName = playerName(targetId);
        for (UUID memberId : island.members().keySet()) {
            Player recipient = Bukkit.getPlayer(memberId);
            if (recipient != null) {
                messages.send(recipient, "island-member-rank-changed", Map.of(
                        "actor", actor.getName(),
                        "user", userName,
                        "rank", messages.legacy(updatedRank.messageKey())));
            }
        }
        Player owner = Bukkit.getPlayer(island.owner());
        if (owner != null) {
            messages.send(owner, "island-member-rank-changed", Map.of(
                    "actor", actor.getName(),
                    "user", userName,
                    "rank", messages.legacy(updatedRank.messageKey())));
        }
        return true;
    }

    private String playerName(UUID playerId) {
        return Optional.ofNullable(Bukkit.getOfflinePlayer(playerId).getName())
                .orElse(playerId.toString());
    }

    public boolean toggleIslandChat(Player player) {
        UUID playerId = player.getUniqueId();
        Optional<IslandData> found = repository.forPlayer(playerId);
        if (found.isEmpty()) {
            messages.send(player, "island-not-created");
            return false;
        }
        if (!islandChats.add(playerId)) {
            islandChats.remove(playerId);
            messages.send(player, "island-chat-disabled");
            return false;
        }
        messages.send(player, "island-chat-enabled");
        return true;
    }

    public void clearIslandChat(UUID playerId) {
        islandChats.remove(playerId);
    }

    public boolean isIslandChatEnabled(UUID playerId) {
        return islandChats.contains(playerId);
    }

    public void sendIslandChat(UUID senderId, Component message) {
        Player sender = Bukkit.getPlayer(senderId);
        IslandData island = repository.forPlayer(senderId).orElse(null);
        if (sender == null || island == null
                || (!island.owner().equals(senderId) && !island.members().containsKey(senderId))) {
            islandChats.remove(senderId);
            return;
        }
        Component formatted = messages.format("island-chat-format", Map.of(
                "rank", messages.component(island.rank(senderId).messageKey()),
                "username", Component.text(sender.getName()),
                "message", message));
        Set<UUID> recipients = new HashSet<>(island.members().keySet());
        recipients.add(island.owner());
        recipients.stream()
                .map(Bukkit::getPlayer)
                .filter(java.util.Objects::nonNull)
                .forEach(recipient -> recipient.sendMessage(formatted));
    }

    public boolean isDeleting(UUID islandOwner) {
        return deletingIslands.contains(islandOwner);
    }

    public void clearBypass(UUID playerId) {
        islandBypass.remove(playerId);
    }

    public void invite(Player inviter, Player target, IslandData island) {
        island = repository.byOwner(island.owner()).orElse(island);
        if (isDeleting(island.owner())) {
            messages.send(inviter, "island-being-deleted");
            return;
        }
        UUID targetId = target.getUniqueId();
        if (targetId.equals(island.owner()) || island.members().containsKey(targetId)) {
            messages.send(inviter, "invite-already-member");
            return;
        }
        if (island.bannedPlayers().contains(targetId)) {
            messages.send(inviter, "invite-banned");
            return;
        }
        if (repository.forPlayer(targetId).isPresent()) {
            messages.send(inviter, "invite-has-island");
            return;
        }
        if (island.members().size() >= memberCapacity(island)) {
            messages.send(inviter, "island-member-capacity-reached");
            return;
        }
        IslandInvite previous = invites.remove(targetId);
        if (previous != null) {
            previous.expiry().cancel();
        }
        ScheduledTask expiry = plugin.getServer().getGlobalRegionScheduler().runDelayed(plugin, task -> {
            IslandInvite expired = invites.remove(targetId);
            if (expired == null) {
                return;
            }
            Player invited = Bukkit.getPlayer(targetId);
            if (invited != null) {
                messages.send(invited, "invite-expired-target", Map.of("name", expired.islandName()));
            }
            Player owner = Bukkit.getPlayer(expired.inviter());
            if (owner != null) {
                messages.send(owner, "invite-expired-owner", Map.of("name", invited == null
                        ? target.getName()
                        : invited.getName()));
            }
        }, 6000L);
        invites.put(targetId, new IslandInvite(inviter.getUniqueId(), island.owner(), island.name(), expiry));
        messages.send(inviter, "invite-sent", Map.of("name", target.getName()));
        messages.send(target, "invite-received", Map.of("name", inviter.getName()));
        sounds.play(target, "sounds.invite-received");
    }

    public boolean acceptInvite(Player player, String inviterName) {
        IslandInvite invite = invites.get(player.getUniqueId());
        if (invite == null || !invite.islandName().equalsIgnoreCase(inviterName)
                && !Optional.ofNullable(Bukkit.getOfflinePlayer(invite.islandOwner()).getName())
                        .map(name -> name.equalsIgnoreCase(inviterName)).orElse(false)) {
            messages.send(player, "invite-not-found");
            return false;
        }
        if (repository.forPlayer(player.getUniqueId()).isPresent()) {
            messages.send(player, repository.byMember(player.getUniqueId()).isPresent()
                    ? "already-island-member"
                    : "already-has-island");
            return false;
        }
        Optional<IslandData> found = repository.byOwner(invite.islandOwner());
        if (found.isEmpty() || isDeleting(invite.islandOwner())
                || found.get().bannedPlayers().contains(player.getUniqueId())) {
            invites.remove(player.getUniqueId());
            invite.expiry().cancel();
            messages.send(player, "invite-no-longer-valid");
            return false;
        }
        IslandData island = found.get();
        try {
            synchronized (repository.mutationLock(island.owner())) {
                IslandData current = repository.byOwner(island.owner()).orElse(null);
                if (current == null || isDeleting(island.owner())
                        || current.bannedPlayers().contains(player.getUniqueId())) {
                    invites.remove(player.getUniqueId());
                    invite.expiry().cancel();
                    messages.send(player, "invite-no-longer-valid");
                    return false;
                }
                if (current.members().size() >= memberCapacity(current)) {
                    messages.send(player, "island-member-capacity-reached");
                    return false;
                }
                island = current.withMember(
                        player.getUniqueId(), true, System.currentTimeMillis());
                repository.replace(island);
            }
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not add " + player.getName() + " to island '" + island.name()
                    + "': " + exception.getMessage());
            messages.send(player, "data-save-failed");
            return false;
        }
        invites.remove(player.getUniqueId());
        invite.expiry().cancel();
        messages.send(player, "invite-accepted", Map.of("name", island.name()));
        Player inviter = Bukkit.getPlayer(invite.inviter());
        if (inviter != null) {
            messages.send(inviter, "invite-accepted-owner", Map.of("name", player.getName()));
        }
        if (!teleportHome(player, island)) {
            plugin.getLogger().warning("Could not teleport " + player.getName()
                    + " to island '" + island.name() + "' after accepting an invite.");
            messages.send(player, "teleport-failed");
        } else {
            sounds.play(player, "sounds.member-joined");
        }
        return true;
    }

    public List<String> pendingInviterNames(UUID playerId) {
        IslandInvite invite = invites.get(playerId);
        if (invite == null) {
            return List.of();
        }
        String inviterName = Optional.ofNullable(Bukkit.getOfflinePlayer(invite.inviter()).getName())
                .orElse(invite.islandName());
        return List.of(inviterName);
    }

    public boolean leaveIsland(Player player) {
        UUID playerId = player.getUniqueId();
        Optional<IslandData> found = repository.forPlayer(playerId);
        if (found.isEmpty()) {
            messages.send(player, "island-not-created");
            return false;
        }
        IslandData island = found.get();
        if (island.owner().equals(playerId)) {
            messages.send(player, "leave-owner-only");
            return false;
        }
        try {
            repository.replace(island.withMember(playerId, false, 0));
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not remove " + player.getName() + " from island '"
                    + island.name() + "': " + exception.getMessage());
            messages.send(player, "data-save-failed");
            return false;
        }
        clearIslandChat(playerId);
        Map<UUID, Player> recipients = new HashMap<>();
        Player owner = Bukkit.getPlayer(island.owner());
        if (owner != null) {
            recipients.put(owner.getUniqueId(), owner);
        }
        island.members().keySet().stream()
                .filter(memberId -> !memberId.equals(playerId))
                .map(Bukkit::getPlayer)
                .filter(java.util.Objects::nonNull)
                .forEach(member -> recipients.put(member.getUniqueId(), member));
        recipients.values().forEach(recipient ->
                messages.send(recipient, "island-member-left", Map.of("user", player.getName())));
        ejectFromIsland(player, island, "island-left");
        return true;
    }

    public void cancelInvite(UUID playerId) {
        IslandInvite invite = invites.remove(playerId);
        if (invite != null) {
            invite.expiry().cancel();
        }
    }

    public void cancelInvite(UUID playerId, UUID islandOwner) {
        IslandInvite invite = invites.get(playerId);
        if (invite != null && invite.islandOwner().equals(islandOwner)) {
            invites.remove(playerId);
            invite.expiry().cancel();
            Player target = Bukkit.getPlayer(playerId);
            if (target != null) {
                messages.send(target, "invite-no-longer-valid");
            }
        }
    }

    private void cancelInvitesForIsland(UUID islandOwner) {
        List<UUID> invitedPlayers = invites.entrySet().stream()
                .filter(entry -> entry.getValue().islandOwner().equals(islandOwner))
                .map(entry -> entry.getKey())
                .toList();
        for (UUID invitedPlayer : invitedPlayers) {
            cancelInvite(invitedPlayer, islandOwner);
        }
    }

    public boolean isBannedFromIsland(UUID playerId, IslandData island) {
        return island.bannedPlayers().contains(playerId);
    }

    public void ejectFromIsland(Player player, IslandData island, String messageKey) {
        ejectFromIsland(player, island, messageKey, Map.of());
    }

    public void ejectFromIsland(
            Player player, IslandData island, String messageKey, Map<String, String> replacements) {
        player.getScheduler().run(plugin,
                task -> ejectFromIslandNow(player, island, messageKey, replacements), null);
    }

    private void ejectFromIslandNow(
            Player player, IslandData island, String messageKey, Map<String, String> replacements) {
        Optional<IslandData> home = repository.byOwner(player.getUniqueId())
                .filter(homeIsland -> !homeIsland.owner().equals(island.owner()));
        boolean teleported = home.isPresent() && teleportHome(player, home.get());
        if (!teleported) {
            teleported = spawnService.teleport(player);
        }
        if (!teleported) {
            World spawnWorld = Bukkit.getWorlds().stream()
                    .filter(candidate -> !candidate.getUID().equals(world.getUID()))
                    .findFirst()
                    .orElse(world);
            teleported = player.teleport(spawnWorld.getSpawnLocation());
            if (teleported) {
                player.setWorldBorder(null);
            }
        }
        if (teleported) {
            messages.send(player, messageKey, replacements);
        } else {
            plugin.getLogger().warning("Could not eject " + player.getName() + " from island '" + island.name() + "'.");
            messages.send(player, "teleport-failed");
        }
    }

    public void deleteIsland(IslandData island, Consumer<Boolean> completion) {
        if (!deletingIslands.add(island.owner())) {
            completion.accept(false);
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.getScheduler().run(plugin, task -> islandAt(player.getLocation())
                    .filter(current -> current.owner().equals(island.owner()))
                    .ifPresent(current -> ejectFromIslandNow(
                            player, current, "island-deleted-ejected", Map.of())), null);
        }

        com.sk89q.worldedit.world.World editWorld = BukkitAdapter.adapt(world);
        int radius = (int) Math.ceil(plugin.getConfig().getDouble("world.island-radius", 35));
        BlockVector3 minimum = BlockVector3.at(
                Math.toIntExact(island.centerX() - radius), world.getMinHeight(),
                Math.toIntExact(island.centerZ() - radius));
        BlockVector3 maximum = BlockVector3.at(
                Math.toIntExact(island.centerX() + radius), world.getMaxHeight() - 1,
                Math.toIntExact(island.centerZ() + radius));
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            try (EditSession editSession = WorldEdit.getInstance().newEditSession(editWorld)) {
                editSession.setBlocks(new CuboidRegion(editWorld, minimum, maximum),
                        java.util.Objects.requireNonNull(BlockTypes.AIR, "WorldEdit AIR block type is unavailable.")
                                .getDefaultState());
                plugin.getServer().getGlobalRegionScheduler().run(plugin, regionTask -> {
                    try {
                        repository.remove(island.owner());
                        cancelInvitesForIsland(island.owner());
                        completion.accept(true);
                    } catch (IOException exception) {
                        plugin.getLogger().severe("Could not delete island '" + island.name() + "': "
                                + exception.getMessage());
                        completion.accept(false);
                    } finally {
                        deletingIslands.remove(island.owner());
                    }
                });
            } catch (WorldEditException | RuntimeException exception) {
                plugin.getLogger().log(Level.SEVERE, "Could not clear island '" + island.name() + "'.", exception);
                plugin.getServer().getGlobalRegionScheduler().run(plugin, regionTask -> {
                    deletingIslands.remove(island.owner());
                    completion.accept(false);
                });
            }
        });
    }

    public void ejectVisitors(IslandData island) {
        for (Player visitor : Bukkit.getOnlinePlayers()) {
            visitor.getScheduler().run(plugin, task -> {
                if (island.owner().equals(visitor.getUniqueId())
                        || island.members().containsKey(visitor.getUniqueId())
                        || island.coops().contains(visitor.getUniqueId())
                        || hasBypass(visitor.getUniqueId())
                        || islandAt(visitor.getLocation())
                                .filter(current -> current.owner().equals(island.owner()))
                                .isEmpty()) {
                    return;
                }
                Optional<IslandData> home = repository.byOwner(visitor.getUniqueId());
                boolean teleported = home.isPresent() && teleportHome(visitor, home.get());
                if (!teleported) {
                    teleported = spawnService.teleport(visitor);
                }
                if (!teleported) {
                    World spawnWorld = Bukkit.getWorlds().stream()
                            .filter(candidate -> !candidate.getUID().equals(world.getUID()))
                            .findFirst()
                            .orElse(world);
                    teleported = visitor.teleport(spawnWorld.getSpawnLocation());
                    if (teleported) {
                        visitor.setWorldBorder(null);
                    }
                }
                if (teleported) {
                    messages.send(visitor, "island-visitor-ejected");
                } else {
                    plugin.getLogger().warning("Could not eject visitor " + visitor.getName()
                            + " from closed island '" + island.name() + "'.");
                    messages.send(visitor, "teleport-failed");
                }
            }, null);
        }
    }

    public boolean teleport(Player player, IslandData island) {
        if (isDeleting(island.owner())) {
            return false;
        }
        boolean teleported = player.teleport(new Location(world, island.centerX() + 0.5, 102, island.centerZ() + 0.5));
        if (!teleported) {
            return false;
        }
        applyBorder(player, island);
        return true;
    }

    public void updateBorder(Player player) {
        updateBorder(player, player.getLocation());
    }

    public void updateBorder(Player player, Location location) {
        updateBorder(player, location, false);
    }

    public void refreshBorder(Player player) {
        updateBorder(player, player.getLocation(), true);
    }

    private void updateBorder(Player player, Location location, boolean force) {
        if (location.getWorld() == null || !location.getWorld().getUID().equals(world.getUID())) {
            if (player.getWorldBorder() != null) {
                player.setWorldBorder(null);
            }
            return;
        }

        WorldBorder currentBorder = player.getWorldBorder();
        Optional<IslandData> island = islandWithinBorder(location);
        if (island.isEmpty()) {
            // Keep the island border active at its edge; it is what prevents leaving the island.
            return;
        }

        IslandData currentIsland = island.get();
        double centerX = currentIsland.centerX() + 0.5;
        double centerZ = currentIsland.centerZ() + 0.5;
        double size = islandRadius(currentIsland) * 2;
        if (!force && currentBorder != null
                && Math.abs(currentBorder.getCenter().getX() - centerX) < 0.01
                && Math.abs(currentBorder.getCenter().getZ() - centerZ) < 0.01
                && Math.abs(currentBorder.getSize() - size) < 0.01) {
            return;
        }
        applyBorder(player, currentIsland);
    }

    private Optional<IslandData> islandWithinBorder(Location location) {
        return islandAt(location);
    }

    public World islandWorld() {
        return world;
    }

    private void applyBorder(Player player, IslandData island) {
        WorldBorder border = Bukkit.createWorldBorder();
        border.setCenter(island.centerX() + 0.5, island.centerZ() + 0.5);
        border.setSize(islandRadius(island) * 2);
        player.setWorldBorder(border);
    }
}
