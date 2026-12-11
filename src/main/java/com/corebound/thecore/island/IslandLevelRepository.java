package com.corebound.thecore.island;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Persists counts of currently placed island-level block families. */
public final class IslandLevelRepository {
    private final File file;
    private final JavaPlugin plugin;
    private final Map<Long, EnumMap<IslandLevelBlock, Long>> counts = new LinkedHashMap<>();
    private final Object writeLock = new Object();
    private final AtomicLong writeVersion = new AtomicLong();

    public IslandLevelRepository(File file, JavaPlugin plugin) {
        this.file = file;
        this.plugin = plugin;
        load();
    }

    public synchronized Map<IslandLevelBlock, Long> counts(long islandIndex) {
        EnumMap<IslandLevelBlock, Long> snapshot = new EnumMap<>(IslandLevelBlock.class);
        snapshot.putAll(counts.getOrDefault(islandIndex, new EnumMap<>(IslandLevelBlock.class)));
        return Map.copyOf(snapshot);
    }

    public synchronized long level(long islandIndex, Map<IslandLevelBlock, Long> weights) {
        return IslandLevelMath.level(counts(islandIndex), weights);
    }

    public void add(long islandIndex, IslandLevelBlock block, long amount) {
        if (amount == 0) {
            return;
        }
        synchronized (this) {
            EnumMap<IslandLevelBlock, Long> islandCounts = counts.computeIfAbsent(
                    islandIndex, ignored -> new EnumMap<>(IslandLevelBlock.class));
            long previous = islandCounts.getOrDefault(block, 0L);
            long updated = amount > 0 && previous > Long.MAX_VALUE - amount
                    ? Long.MAX_VALUE
                    : Math.max(0, previous + amount);
            if (updated == previous) {
                return;
            }
            if (updated == 0) {
                islandCounts.remove(block);
            } else {
                islandCounts.put(block, updated);
            }
            saveAsync();
        }
    }

    public void flush() throws IOException {
        Snapshot snapshot;
        synchronized (this) {
            snapshot = snapshot();
        }
        writeSnapshot(snapshot, writeVersion.incrementAndGet());
    }

    private void saveAsync() {
        Snapshot snapshot = snapshot();
        long version = writeVersion.incrementAndGet();
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            try {
                writeSnapshot(snapshot, version);
            } catch (IOException exception) {
                plugin.getLogger().log(Level.SEVERE, "Could not asynchronously save island level data.", exception);
            }
        });
    }

    private Snapshot snapshot() {
        Map<Long, Map<IslandLevelBlock, Long>> copy = new LinkedHashMap<>();
        for (Map.Entry<Long, EnumMap<IslandLevelBlock, Long>> entry : counts.entrySet()) {
            copy.put(entry.getKey(), Map.copyOf(entry.getValue()));
        }
        return new Snapshot(Map.copyOf(copy));
    }

    private void writeSnapshot(Snapshot snapshot, long version) throws IOException {
        synchronized (writeLock) {
            if (version < writeVersion.get()) {
                return;
            }
            YamlConfiguration yaml = new YamlConfiguration();
            for (Map.Entry<Long, Map<IslandLevelBlock, Long>> island : snapshot.counts().entrySet()) {
                for (Map.Entry<IslandLevelBlock, Long> block : island.getValue().entrySet()) {
                    yaml.set("islands." + island.getKey() + "." + block.getKey().key(), block.getValue());
                }
            }
            Path target = file.toPath();
            Files.createDirectories(target.getParent());
            Path temporary = Files.createTempFile(target.getParent(), "island-level-", ".yml.tmp");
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
        ConfigurationSection islands = yaml.getConfigurationSection("islands");
        if (islands == null) {
            return;
        }
        for (String indexKey : islands.getKeys(false)) {
            ConfigurationSection section = islands.getConfigurationSection(indexKey);
            if (section == null) {
                continue;
            }
            try {
                long index = Long.parseLong(indexKey);
                EnumMap<IslandLevelBlock, Long> islandCounts = new EnumMap<>(IslandLevelBlock.class);
                for (IslandLevelBlock block : IslandLevelBlock.values()) {
                    long count = section.getLong(block.key(), 0);
                    if (count > 0) {
                        islandCounts.put(block, count);
                    }
                }
                if (!islandCounts.isEmpty()) {
                    counts.put(index, islandCounts);
                }
            } catch (IllegalArgumentException ignored) {
                // Ignore malformed island indices so valid level records remain available.
            }
        }
    }

    private record Snapshot(Map<Long, Map<IslandLevelBlock, Long>> counts) {
    }
}
