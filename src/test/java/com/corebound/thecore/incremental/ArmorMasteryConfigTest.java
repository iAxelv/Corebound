package com.corebound.thecore.incremental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ArmorMasteryConfigTest {
    private static final Map<String, Set<String>> EXPECTED_UPGRADES = Map.of(
            "helmet", Set.of("protection", "respiration", "aqua-affinity", "thorns", "unbreaking", "mending"),
            "chestplate", Set.of("protection", "thorns", "unbreaking", "mending"),
            "leggings", Set.of("protection", "thorns", "unbreaking", "mending", "swift-sneak"),
            "boots", Set.of("protection", "thorns", "mending", "feather-falling", "depth-strider", "soul-speed"));
    private static final Map<String, Map<String, Integer>> EXPECTED_SLOTS = Map.of(
            "helmet", Map.of(
                    "protection", 21, "respiration", 30, "aqua-affinity", 32,
                    "thorns", 22, "unbreaking", 23, "mending", 31),
            "chestplate", Map.of(
                    "protection", 31, "thorns", 21, "unbreaking", 22, "mending", 23),
            "leggings", Map.of(
                    "protection", 21, "thorns", 22, "unbreaking", 23,
                    "mending", 30, "swift-sneak", 32),
            "boots", Map.of(
                    "protection", 21, "thorns", 22, "mending", 23,
                    "feather-falling", 30, "depth-strider", 31, "soul-speed", 32));

    @Test
    void eachArmorResourceContainsSupportedUpgradesInUniqueInteriorSlots() {
        for (Map.Entry<String, Set<String>> entry : EXPECTED_UPGRADES.entrySet()) {
            String resource = "mastery/armor/" + entry.getKey() + ".yml";
            YamlConfiguration config = load(resource);
            assertEquals(49, config.getInt("menu.back-slot"), resource);
            assertEquals(entry.getValue(), config.getConfigurationSection("items").getKeys(false), resource);
            String costText = config.getString("menu.status.cost", "");
            assertFalse(costText.contains("%vegetal%") || costText.contains("%arboreal%"), resource);
            Set<Integer> usedSlots = new HashSet<>();
            for (String upgrade : entry.getValue()) {
                assertFalse(config.contains("items." + upgrade + ".base-vegetal-cost"), resource + " " + upgrade);
                assertFalse(config.contains("items." + upgrade + ".base-arboreal-cost"), resource + " " + upgrade);
                int slot = config.getInt("items." + upgrade + ".slot");
                assertEquals(EXPECTED_SLOTS.get(entry.getKey()).get(upgrade), slot, resource + " items." + upgrade);
                assertTrue(slot != 49 && slot % 9 != 0 && slot % 9 != 8 && slot >= 9 && slot < 45,
                        resource + " slot must be in the GUI interior");
                assertTrue(usedSlots.add(slot), resource + " has duplicate slot " + slot);
            }
        }
    }

    private YamlConfiguration load(String resource) {
        InputStream input = getClass().getClassLoader().getResourceAsStream(resource);
        assertNotNull(input, "Missing resource " + resource);
        try (InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        } catch (java.io.IOException exception) {
            throw new AssertionError("Could not read " + resource, exception);
        }
    }
}
