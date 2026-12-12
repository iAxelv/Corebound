package com.corebound.thecore.clan;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Immutable view of the {@code clans.levels.*} table in config.yml. Levels are indexed
 * from 0 (new clans) to {@code max-level}; each row defines the points needed to rank up,
 * the member capacity at that level and the points awarded per kill.
 */
public final class ClanLevels {
    private final int maxLevel;
    private final int nameMaxLength;
    private final int tagMaxLength;
    private final int dissolvePoints;
    private final int killBlacklistSeconds;
    private final int inviteSeconds;
    private final List<ClanLevel> levels;

    private ClanLevels(
            int maxLevel,
            int nameMaxLength,
            int tagMaxLength,
            int dissolvePoints,
            int killBlacklistSeconds,
            int inviteSeconds,
            List<ClanLevel> levels) {
        this.maxLevel = maxLevel;
        this.nameMaxLength = nameMaxLength;
        this.tagMaxLength = tagMaxLength;
        this.dissolvePoints = dissolvePoints;
        this.killBlacklistSeconds = killBlacklistSeconds;
        this.inviteSeconds = inviteSeconds;
        this.levels = List.copyOf(levels);
    }

    public static ClanLevels defaults() {
        return new ClanLevels(5, 12, 4, -25, 300, 300, List.of(
                new ClanLevel(0, 25, 4, 1),
                new ClanLevel(1, 50, 6, 2),
                new ClanLevel(2, 100, 8, 3),
                new ClanLevel(3, 175, 10, 4),
                new ClanLevel(4, 275, 12, 5),
                new ClanLevel(5, 0, 15, 6)));
    }

    public static ClanLevels load(FileConfiguration config) {
        ClanLevels defaults = defaults();
        int maxLevel = config.getInt("clans.max-level", defaults.maxLevel);
        int nameMaxLength = config.getInt("clans.name-max-length", defaults.nameMaxLength);
        int tagMaxLength = config.getInt("clans.tag-max-length", defaults.tagMaxLength);
        int dissolvePoints = config.getInt("clans.dissolve-points", defaults.dissolvePoints);
        int killBlacklistSeconds = config.getInt(
                "clans.kill-blacklist-seconds", defaults.killBlacklistSeconds);
        int inviteSeconds = config.getInt("clans.invite-seconds", defaults.inviteSeconds);
        if (maxLevel < 0) {
            throw new IllegalArgumentException("clans.max-level must be zero or positive.");
        }
        if (nameMaxLength < 1 || tagMaxLength < 1 || tagMaxLength > 16) {
            throw new IllegalArgumentException("clans name/tag maximum lengths are invalid.");
        }
        if (dissolvePoints >= 0) {
            throw new IllegalArgumentException("clans.dissolve-points must be negative.");
        }
        if (killBlacklistSeconds < 0) {
            throw new IllegalArgumentException("clans.kill-blacklist-seconds cannot be negative.");
        }
        if (inviteSeconds < 1) {
            throw new IllegalArgumentException("clans.invite-seconds must be positive.");
        }

        ConfigurationSection section = config.getConfigurationSection("clans.levels");
        List<ClanLevel> levels = new ArrayList<>();
        for (int level = 0; level <= maxLevel; level++) {
            ClanLevel fallback = level < defaults.levels.size()
                    ? defaults.levels.get(level)
                    : defaults.levels.get(defaults.levels.size() - 1);
            ConfigurationSection row = section == null ? null : section.getConfigurationSection(
                    Integer.toString(level));
            int requiredPoints = row == null
                    ? fallback.requiredPoints()
                    : row.getInt("required-points", fallback.requiredPoints());
            int maxMembers = row == null
                    ? fallback.maxMembers()
                    : row.getInt("max-members", fallback.maxMembers());
            int pointsPerKill = row == null
                    ? fallback.pointsPerKill()
                    : row.getInt("points-per-kill", fallback.pointsPerKill());
            if (maxMembers < 1 || pointsPerKill < 0 || (level < maxLevel && requiredPoints < 1)) {
                throw new IllegalArgumentException("clans.levels." + level + " has invalid values.");
            }
            levels.add(new ClanLevel(level, level >= maxLevel ? 0 : requiredPoints,
                    maxMembers, pointsPerKill));
        }
        return new ClanLevels(maxLevel, nameMaxLength, tagMaxLength,
                dissolvePoints, killBlacklistSeconds, inviteSeconds, levels);
    }

    public int maxLevel() {
        return maxLevel;
    }

    public int nameMaxLength() {
        return nameMaxLength;
    }

    public int tagMaxLength() {
        return tagMaxLength;
    }

    public int dissolvePoints() {
        return dissolvePoints;
    }

    public int killBlacklistSeconds() {
        return killBlacklistSeconds;
    }

    public int inviteSeconds() {
        return inviteSeconds;
    }

    public ClanLevel at(int level) {
        return levels.get(Math.max(0, Math.min(level, levels.size() - 1)));
    }

    public int maxMembers(int level) {
        return at(level).maxMembers();
    }

    public int pointsPerKill(int level) {
        return at(level).pointsPerKill();
    }

    public int requiredPoints(int level) {
        return level >= maxLevel ? 0 : at(level).requiredPoints();
    }
}
