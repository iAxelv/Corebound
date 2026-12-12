package com.corebound.thecore.player;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Persists per-player preferences in {@code data/preferences.yml}.
 *
 * <p>Only settings that differ from their default are stored. Missing players are
 * treated as having teleport requests enabled, which keeps the file small and lets
 * new players start with the default behaviour.</p>
 */
public final class PlayerPreferencesRepository {
    private static final String PLAYERS = "players";
    private static final String TPA_ENABLED = "tpa-enabled";

    private final File file;
    private final JavaPlugin plugin;
    private final Map<UUID, Boolean> tpaEnabled = new ConcurrentHashMap<>();
    private final Object writeLock = new Object();
    private final AtomicLong writeVersion = new AtomicLong();

    public PlayerPreferencesRepository(File file, JavaPlugin plugin) {
        this.file = file;
        this.plugin = plugin;
        load();
    }

    /** Returns whether the player accepts incoming teleport requests; defaults to {@code true}. */
    public boolean isTpaEnabled(UUID playerId) {
        if (playerId == null) {
            return true;
        }
        return tpaEnabled.getOrDefault(playerId, true);
    }

    public void setTpaEnabled(UUID playerId, boolean enabled) {
        if (playerId == null) {
            return;
        }
        if (enabled) {
            tpaEnabled.put(playerId, true);
        } else {
            tpaEnabled.put(playerId, false);
        }
        saveAsync();
    }

    public void flush() throws IOException {
        Map<UUID, Boolean> snapshot = Map.copyOf(tpaEnabled);
        writeSnapshot(snapshot, writeVersion.incrementAndGet());
    }

    private void saveAsync() {
        Map<UUID, Boolean> snapshot = Map.copyOf(tpaEnabled);
        long version = writeVersion.incrementAndGet();
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            try {
                writeSnapshot(snapshot, version);
            } catch (IOException exception) {
                plugin.getLogger().log(Level.SEVERE, "Could not save player preferences.", exception);
            }
        });
    }

    private void writeSnapshot(Map<UUID, Boolean> snapshot, long version) throws IOException {
        synchronized (writeLock) {
            if (version < writeVersion.get()) {
                return;
            }
            YamlConfiguration yaml = new YamlConfiguration();
            for (Map.Entry<UUID, Boolean> entry : snapshot.entrySet()) {
                yaml.set(PLAYERS + "." + entry.getKey() + "." + TPA_ENABLED, entry.getValue());
            }
            Path target = file.toPath();
            Files.createDirectories(target.getParent());
            Path temporary = Files.createTempFile(target.getParent(), "preferences-", ".yml.tmp");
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

    private void load() {
        if (!file.isFile()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection players = yaml.getConfigurationSection(PLAYERS);
        if (players == null) {
            return;
        }
        for (String key : players.getKeys(false)) {
            ConfigurationSection section = players.getConfigurationSection(key);
            if (section == null) {
                continue;
            }
            try {
                tpaEnabled.put(UUID.fromString(key), section.getBoolean(TPA_ENABLED, true));
            } catch (IllegalArgumentException ignored) {
                // Ignore malformed UUIDs so valid preferences remain available.
            }
        }
    }
}
