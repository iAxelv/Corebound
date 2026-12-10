package com.corebound.thecore.economy;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;

/** Persists ore/mineral block placements so they cannot be mined repeatedly for rewards. */
final class MiningPlacementStore {
    private final File file;
    private final Set<String> playerPlacedBlocks = new HashSet<>();

    MiningPlacementStore(File file) {
        this.file = file;
        load();
    }

    synchronized boolean contains(Block block) {
        return playerPlacedBlocks.contains(key(block.getWorld(), block.getX(), block.getY(), block.getZ()));
    }

    synchronized void mark(Block block) throws IOException {
        if (playerPlacedBlocks.add(key(block.getWorld(), block.getX(), block.getY(), block.getZ()))) {
            save();
        }
    }

    synchronized void remove(Block block) throws IOException {
        if (playerPlacedBlocks.remove(key(block.getWorld(), block.getX(), block.getY(), block.getZ()))) {
            save();
        }
    }

    private void load() {
        if (!file.isFile()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        playerPlacedBlocks.addAll(yaml.getStringList("blocks"));
    }

    private void save() throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("blocks", playerPlacedBlocks.stream().sorted().toList());
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Could not create mining placement data directory.");
        }
        yaml.save(file);
    }

    private static String key(World world, int x, int y, int z) {
        return world.getUID() + ":" + x + ":" + y + ":" + z;
    }
}
