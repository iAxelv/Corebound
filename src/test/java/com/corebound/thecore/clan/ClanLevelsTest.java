package com.corebound.thecore.clan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ClanLevelsTest {
    @Test
    void defaultsMatchTheDocumentedProgressionTable() {
        ClanLevels levels = ClanLevels.defaults();

        assertEquals(5, levels.maxLevel());
        assertEquals(25, levels.requiredPoints(0));
        assertEquals(275, levels.requiredPoints(4));
        assertEquals(0, levels.requiredPoints(5));
        assertEquals(4, levels.maxMembers(0));
        assertEquals(15, levels.maxMembers(5));
        assertEquals(1, levels.pointsPerKill(0));
        assertEquals(6, levels.pointsPerKill(5));
        assertEquals(-25, levels.dissolvePoints());
    }

    @Test
    void loadsCustomLevelTableAndTreatsMaxLevelAsTerminal() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("clans.max-level", 2);
        config.set("clans.levels.0.required-points", 10);
        config.set("clans.levels.0.max-members", 3);
        config.set("clans.levels.0.points-per-kill", 2);
        config.set("clans.levels.1.required-points", 40);
        config.set("clans.levels.1.max-members", 5);
        config.set("clans.levels.1.points-per-kill", 3);
        config.set("clans.levels.2.required-points", 999);
        config.set("clans.levels.2.max-members", 7);
        config.set("clans.levels.2.points-per-kill", 4);

        ClanLevels levels = ClanLevels.load(config);

        assertEquals(2, levels.maxLevel());
        assertEquals(new ClanLevel(0, 10, 3, 2), levels.at(0));
        assertEquals(new ClanLevel(1, 40, 5, 3), levels.at(1));
        assertEquals(new ClanLevel(2, 0, 7, 4), levels.at(2));
        assertEquals(10, levels.requiredPoints(0));
        assertEquals(40, levels.requiredPoints(1));
        assertEquals(0, levels.requiredPoints(2));
        assertEquals(3, levels.maxMembers(0));
        assertEquals(7, levels.maxMembers(2));
        assertEquals(2, levels.pointsPerKill(0));
        assertEquals(4, levels.pointsPerKill(2));
    }

    @Test
    void rejectsNonNegativeDissolvePoints() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("clans.dissolve-points", 5);

        assertThrows(IllegalArgumentException.class, () -> ClanLevels.load(config));
    }
}
