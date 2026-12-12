package com.corebound.thecore.world;

import com.corebound.thecore.TheCorePlugin;
import java.io.File;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/**
 * Resolves and updates the global spawn stored in config.yml under {@code spawn}.
 *
 * <p>A blank {@code spawn.world} means the spawn is not configured. When the configured
 * world does not exist or is not loaded, {@link #location()} returns {@code null} and a
 * warning is logged once per missing world.</p>
 */
public final class SpawnService {
    private static final String WARNING_MISSING_WORLD =
            "Spawn world '%s' is not loaded; the global spawn is unavailable.";

    private final TheCorePlugin plugin;
    private String warnedWorld;

    public SpawnService(TheCorePlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public boolean isConfigured() {
        return !configuredWorldName().isEmpty();
    }

    /**
     * Returns the configured spawn location, or {@code null} when the spawn is not
     * configured or its world is unavailable.
     */
    public Location location() {
        String worldName = configuredWorldName();
        if (worldName.isEmpty()) {
            return null;
        }
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            warnMissingWorld(worldName);
            return null;
        }
        warnedWorld = null;

        FileConfiguration config = plugin.getConfig();
        ConfigurationSection spawn = config.getConfigurationSection("spawn");
        double x = spawn == null ? 0.0 : spawn.getDouble("x", 0.0);
        double y = spawn == null ? 0.0 : spawn.getDouble("y", 0.0);
        double z = spawn == null ? 0.0 : spawn.getDouble("z", 0.0);
        float yaw = spawn == null ? 0.0f : (float) spawn.getDouble("yaw", 0.0);
        float pitch = spawn == null ? 0.0f : (float) spawn.getDouble("pitch", 0.0);
        return new Location(world, x, y, z, yaw, pitch);
    }

    /**
     * Teleports the player to the global spawn. Must be called on the player's main thread.
     *
     * @return {@code true} when the teleport succeeded.
     */
    public boolean teleport(Player player) {
        Location destination = location();
        if (destination == null) {
            return false;
        }
        boolean teleported = player.teleport(destination);
        if (teleported) {
            player.setWorldBorder(null);
        }
        return teleported;
    }

    /**
     * Persists the given location as the global spawn and mirrors it to the world spawn
     * point used by vanilla respawns.
     */
    public void set(Location location) {
        if (location == null || location.getWorld() == null) {
            throw new IllegalArgumentException("A spawn location requires a loaded world.");
        }
        FileConfiguration config = plugin.getConfig();
        config.set("spawn.world", location.getWorld().getName());
        config.set("spawn.x", location.getX());
        config.set("spawn.y", location.getY());
        config.set("spawn.z", location.getZ());
        config.set("spawn.yaw", (double) location.getYaw());
        config.set("spawn.pitch", (double) location.getPitch());
        plugin.saveConfig();
        verifyPersisted(location.getWorld().getName());

        location.getWorld().setSpawnLocation(location.clone());
        warnedWorld = null;
    }

    /** Revalidates the configured spawn after {@code /core reload} and logs its state. */
    public void reload() {
        warnedWorld = null;
        String worldName = configuredWorldName();
        if (worldName.isEmpty()) {
            plugin.getLogger().info("The global spawn is not configured.");
            return;
        }
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            warnMissingWorld(worldName);
            return;
        }
        plugin.getLogger().info("The global spawn is configured in world '" + worldName + "'.");
    }

    private String configuredWorldName() {
        String worldName = plugin.getConfig().getString("spawn.world", "");
        return worldName == null ? "" : worldName.trim();
    }

    private void verifyPersisted(String worldName) {
        YamlConfiguration persisted = YamlConfiguration.loadConfiguration(
                new File(plugin.getDataFolder(), "config.yml"));
        if (!worldName.equals(persisted.getString("spawn.world"))) {
            throw new IllegalStateException("config.yml did not persist the global spawn.");
        }
    }

    private void warnMissingWorld(String worldName) {
        if (worldName.equals(warnedWorld)) {
            return;
        }
        warnedWorld = worldName;
        plugin.getLogger().warning(String.format(WARNING_MISSING_WORLD, worldName));
    }
}
