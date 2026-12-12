package com.corebound.thecore.clan;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * YAML snapshot store for clans ({@code data/clans.yml}). Mirrors IslandRepository's
 * atomic-write and flush semantics; writes are asynchronous when a plugin is supplied.
 */
public final class ClanRepository {
    private final File file;
    private final Map<UUID, ClanData> clans = new LinkedHashMap<>();
    private final JavaPlugin plugin;
    private final boolean synchronousWrites;
    private final Object writeLock = new Object();
    private final AtomicLong writeVersion = new AtomicLong();

    public ClanRepository(File file) {
        this(file, null);
    }

    public ClanRepository(File file, JavaPlugin plugin) {
        this.file = file;
        this.plugin = plugin;
        this.synchronousWrites = plugin == null;
        load();
    }

    public synchronized Optional<ClanData> byId(UUID id) {
        return Optional.ofNullable(clans.get(id));
    }

    public synchronized Optional<ClanData> byName(String name) {
        String normalized = name.toLowerCase(Locale.ROOT);
        return clans.values().stream()
                .filter(clan -> clan.name().toLowerCase(Locale.ROOT).equals(normalized))
                .findFirst();
    }

    public synchronized Optional<ClanData> byMember(UUID playerId) {
        return clans.values().stream()
                .filter(clan -> clan.isMember(playerId))
                .findFirst();
    }

    public synchronized List<ClanData> all() {
        return List.copyOf(clans.values());
    }

    public synchronized void add(ClanData clan) throws IOException {
        if (clans.containsKey(clan.id())) {
            throw new IllegalStateException("Clan id is already registered.");
        }
        clans.put(clan.id(), clan);
        try {
            save();
        } catch (IOException exception) {
            clans.remove(clan.id());
            throw exception;
        }
    }

    public synchronized void replace(ClanData clan) throws IOException {
        ClanData previous = clans.put(clan.id(), clan);
        try {
            save();
        } catch (IOException exception) {
            if (previous == null) {
                clans.remove(clan.id());
            } else {
                clans.put(clan.id(), previous);
            }
            throw exception;
        }
    }

    public synchronized void remove(UUID clanId) throws IOException {
        ClanData previous = clans.remove(clanId);
        if (previous == null) {
            return;
        }
        try {
            save();
        } catch (IOException exception) {
            clans.put(clanId, previous);
            throw exception;
        }
    }

    public synchronized void save() throws IOException {
        Snapshot snapshot = new Snapshot(new ArrayList<>(clans.values()));
        if (synchronousWrites) {
            writeSnapshot(snapshot, writeVersion.incrementAndGet());
            return;
        }
        long version = writeVersion.incrementAndGet();
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            try {
                writeSnapshot(snapshot, version);
            } catch (IOException exception) {
                plugin.getLogger().log(Level.SEVERE, "Could not asynchronously save clan data.", exception);
            }
        });
    }

    public synchronized void flush() throws IOException {
        writeSnapshot(new Snapshot(new ArrayList<>(clans.values())), writeVersion.incrementAndGet());
    }

    private void writeSnapshot(Snapshot snapshot, long version) throws IOException {
        synchronized (writeLock) {
            if (version < writeVersion.get()) {
                return;
            }
            writeSnapshot(snapshot);
        }
    }

    private void writeSnapshot(Snapshot snapshot) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        for (ClanData clan : snapshot.clans()) {
            String path = "clans." + clan.id();
            yaml.set(path + ".name", clan.name());
            yaml.set(path + ".tag", clan.tag());
            yaml.set(path + ".leader", clan.leader().toString());
            yaml.set(path + ".created-at", clan.createdAt());
            yaml.set(path + ".points", clan.points());
            yaml.set(path + ".level", clan.level());
            yaml.set(path + ".pvp", clan.pvp());
            yaml.set(path + ".members", null);
            clan.members().forEach((member, joinedAt) ->
                    yaml.set(path + ".members." + member, joinedAt));
            yaml.set(path + ".member-ranks", null);
            clan.memberRanks().forEach((member, rank) ->
                    yaml.set(path + ".member-ranks." + member, rank.configName()));
            yaml.set(path + ".alliances", clan.alliances().stream().map(UUID::toString).toList());
            yaml.set(path + ".alliance-pvp", clan.alliancePvp().stream().map(UUID::toString).toList());
        }

        Path target = file.toPath();
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "clans-", ".yml.tmp");
        try {
            Files.writeString(temporary, yaml.saveToString());
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private record Snapshot(List<ClanData> clans) {
        private Snapshot {
            clans = List.copyOf(clans);
        }
    }

    private void load() {
        if (!file.isFile()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = yaml.getConfigurationSection("clans");
        if (section == null) {
            return;
        }
        for (String idKey : section.getKeys(false)) {
            ConfigurationSection clanSection = section.getConfigurationSection(idKey);
            if (clanSection == null) {
                throw new IllegalStateException("Invalid clan data for id " + idKey + ".");
            }
            try {
                UUID id = UUID.fromString(idKey);
                Map<UUID, Long> members = new LinkedHashMap<>();
                ConfigurationSection membersSection = clanSection.getConfigurationSection("members");
                if (membersSection != null) {
                    for (String memberKey : membersSection.getKeys(false)) {
                        members.put(UUID.fromString(memberKey), membersSection.getLong(memberKey));
                    }
                }
                Map<UUID, ClanRank> ranks = new LinkedHashMap<>();
                members.keySet().forEach(member -> ranks.put(member, ClanRank.MEMBER));
                ConfigurationSection ranksSection = clanSection.getConfigurationSection("member-ranks");
                if (ranksSection != null) {
                    for (String memberKey : ranksSection.getKeys(false)) {
                        UUID memberId = UUID.fromString(memberKey);
                        if (members.containsKey(memberId)) {
                            ranks.put(memberId, ClanRank.fromConfig(
                                    ranksSection.getString(memberKey), ClanRank.MEMBER));
                        }
                    }
                }
                ClanData clan = new ClanData(
                        id,
                        clanSection.getString("name", ""),
                        clanSection.getString("tag", ""),
                        UUID.fromString(clanSection.getString("leader", "")),
                        clanSection.getLong("created-at", 0L),
                        clanSection.getDouble("points", 0),
                        clanSection.getInt("level", 0),
                        clanSection.getBoolean("pvp", false),
                        members,
                        ranks,
                        readUuids(clanSection.getStringList("alliances")),
                        readUuids(clanSection.getStringList("alliance-pvp")));
                clans.put(id, clan);
            } catch (IllegalArgumentException exception) {
                throw new IllegalStateException("Invalid UUID in clan data for id " + idKey + ".", exception);
            }
        }
    }

    private Set<UUID> readUuids(List<String> values) {
        Set<UUID> ids = new HashSet<>();
        for (String value : values) {
            ids.add(UUID.fromString(value));
        }
        return ids;
    }
}
