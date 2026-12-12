package com.corebound.thecore.home;

import com.corebound.thecore.config.ConfigFiles;
import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Persists player homes in {@code data/homes.yml}.
 *
 * <p>Each player owns an ordered map of normalised home names. The file is small, so
 * every mutation writes the snapshot synchronously; {@link #flush()} exists for the
 * plugin shutdown path and for parity with the other repositories.</p>
 */
public final class HomeRepository {
    private static final String PLAYERS = "players";
    private static final String BLOCK_SEPARATOR = ".";

    private final File file;
    private final Map<UUID, LinkedHashMap<String, HomeLocation>> homes = new LinkedHashMap<>();
    private final Object writeLock = new Object();

    public HomeRepository(File file) {
        this.file = file;
        load();
    }

    /** Returns a copy of the player's homes, preserving the order they were created in. */
    public synchronized LinkedHashMap<String, HomeLocation> homes(UUID playerId) {
        if (playerId == null) {
            return new LinkedHashMap<>();
        }
        LinkedHashMap<String, HomeLocation> stored = homes.get(playerId);
        return stored == null ? new LinkedHashMap<>() : new LinkedHashMap<>(stored);
    }

    public synchronized Optional<HomeLocation> home(UUID playerId, String name) {
        if (playerId == null || name == null) {
            return Optional.empty();
        }
        LinkedHashMap<String, HomeLocation> stored = homes.get(playerId);
        return stored == null ? Optional.empty() : Optional.ofNullable(stored.get(name));
    }

    public synchronized boolean exists(UUID playerId, String name) {
        return home(playerId, name).isPresent();
    }

    /** Creates or overwrites {@code name}, then writes the file. */
    public synchronized void setHome(UUID playerId, String name, HomeLocation location) throws IOException {
        if (playerId == null || name == null || name.isBlank() || location == null) {
            throw new IllegalArgumentException("playerId, name and location are required");
        }
        LinkedHashMap<String, HomeLocation> stored = homes.computeIfAbsent(playerId, ignored -> new LinkedHashMap<>());
        HomeLocation previous = stored.put(name, location);
        try {
            save();
        } catch (IOException exception) {
            if (previous == null) {
                stored.remove(name);
                if (stored.isEmpty()) {
                    homes.remove(playerId);
                }
            } else {
                stored.put(name, previous);
            }
            throw exception;
        }
    }

    /** Deletes {@code name}, returning {@code true} when a home was removed. */
    public synchronized boolean remove(UUID playerId, String name) throws IOException {
        if (playerId == null || name == null) {
            return false;
        }
        LinkedHashMap<String, HomeLocation> stored = homes.get(playerId);
        if (stored == null) {
            return false;
        }
        HomeLocation previous = stored.remove(name);
        if (previous == null) {
            return false;
        }
        if (stored.isEmpty()) {
            homes.remove(playerId);
        }
        try {
            save();
        } catch (IOException exception) {
            homes.computeIfAbsent(playerId, ignored -> new LinkedHashMap<>()).put(name, previous);
            throw exception;
        }
        return true;
    }

    public void flush() throws IOException {
        save();
    }

    public synchronized void save() throws IOException {
        synchronized (writeLock) {
            YamlConfiguration yaml = new YamlConfiguration();
            homes.forEach((playerId, stored) -> stored.forEach((name, location) -> {
                String path = PLAYERS + BLOCK_SEPARATOR + playerId + BLOCK_SEPARATOR + name;
                yaml.set(path + ".world", location.worldName());
                yaml.set(path + ".x", location.x());
                yaml.set(path + ".y", location.y());
                yaml.set(path + ".z", location.z());
                yaml.set(path + ".yaw", (double) location.yaw());
                yaml.set(path + ".pitch", (double) location.pitch());
            }));

            Path target = file.toPath();
            Files.createDirectories(target.getParent());
            Path temporary = Files.createTempFile(target.getParent(), "homes-", ".yml.tmp");
            try {
                Files.writeString(temporary, yaml.saveToString());
                try {
                    Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException exception) {
                    Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
    }

    private synchronized void load() {
        if (!file.isFile()) {
            return;
        }
        YamlConfiguration yaml = ConfigFiles.load(file);
        ConfigurationSection players = yaml.getConfigurationSection(PLAYERS);
        if (players == null) {
            return;
        }
        for (String playerKey : players.getKeys(false)) {
            ConfigurationSection playerSection = players.getConfigurationSection(playerKey);
            if (playerSection == null) {
                continue;
            }
            UUID playerId;
            try {
                playerId = UUID.fromString(playerKey);
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            LinkedHashMap<String, HomeLocation> stored = new LinkedHashMap<>();
            for (String name : playerSection.getKeys(false)) {
                ConfigurationSection homeSection = playerSection.getConfigurationSection(name);
                if (homeSection == null) {
                    continue;
                }
                String worldName = homeSection.getString("world");
                if (worldName == null || worldName.isBlank()) {
                    continue;
                }
                stored.put(name, new HomeLocation(
                        worldName,
                        homeSection.getDouble("x"),
                        homeSection.getDouble("y"),
                        homeSection.getDouble("z"),
                        (float) homeSection.getDouble("yaw"),
                        (float) homeSection.getDouble("pitch")));
            }
            if (!stored.isEmpty()) {
                homes.put(playerId, stored);
            }
        }
    }
}
