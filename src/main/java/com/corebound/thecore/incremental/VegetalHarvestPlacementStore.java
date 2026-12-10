package com.corebound.thecore.incremental;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;

/** Persists placed harvest sources so farming placed blocks cannot generate harvest rewards. */
final class VegetalHarvestPlacementStore {
    private final File file;
    private final Set<String> playerPlacedBlocks = new HashSet<>();

    VegetalHarvestPlacementStore(File file) {
        this.file = file;
        if (file.isFile()) {
            playerPlacedBlocks.addAll(YamlConfiguration.loadConfiguration(file).getStringList("blocks"));
        }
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

    private void save() throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("blocks", playerPlacedBlocks.stream().sorted().toList());
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Could not create vegetal harvest placement data directory.");
        }
        yaml.save(file);
    }

    private static String key(World world, int x, int y, int z) {
        UUID worldId = world.getUID();
        return worldId + ":" + x + ":" + y + ":" + z;
    }
}
