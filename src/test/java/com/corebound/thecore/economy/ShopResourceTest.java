package com.corebound.thecore.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class ShopResourceTest {
    private static final Set<String> MOB_MATERIALS = Set.of(
            "GUNPOWDER", "FEATHER", "ENDER_PEARL", "ROTTEN_FLESH", "ARROW", "BONE", "BLAZE_ROD",
            "BREEZE_ROD", "LEATHER", "RABBIT_HIDE", "EGG", "INK_SAC", "SLIME_BALL", "MAGMA_CREAM",
            "GHAST_TEAR", "SPIDER_EYE", "PHANTOM_MEMBRANE", "NETHER_STAR", "SHULKER_SHELL");

    @Test
    void mobsSectionContainsUniqueValidBuyAndSellItems() throws Exception {
        YamlConfiguration sections = load("/shop/sections.yml");
        YamlConfiguration mobs = load("/shop/items/mobs.yml");
        ConfigurationSection mobSection = sections.getConfigurationSection("sections.mobs");
        ConfigurationSection items = mobs.getConfigurationSection("items");

        assertNotNull(mobSection);
        assertNotNull(items);
        assertEquals("ROTTEN_FLESH", mobSection.getString("material"));
        assertEquals(MOB_MATERIALS.size(), items.getKeys(false).size());

        Set<String> materials = new HashSet<>();
        Set<Integer> slots = new HashSet<>();
        for (String id : items.getKeys(false)) {
            ConfigurationSection item = items.getConfigurationSection(id);
            assertNotNull(item, id);
            String materialName = item.getString("material");
            Material material = Material.matchMaterial(materialName);
            assertNotNull(material, "Unknown material for " + id);
            assertTrue(materials.add(materialName), "Duplicate material: " + materialName);
            assertTrue(slots.add(item.getInt("slot")), "Duplicate slot for " + id);
            assertTrue(new BigDecimal(item.getString("price")).signum() > 0, "Missing price for " + id);
        }
        assertEquals(MOB_MATERIALS, materials);
    }

    @Test
    void foodItemsKeepBuyPricesWithoutLegacySaleCounters() throws Exception {
        YamlConfiguration food = load("/shop/items/food.yml");
        ConfigurationSection items = food.getConfigurationSection("items");
        assertNotNull(items);
        assertTrue(items.getKeys(false).size() > 0);
        for (String id : items.getKeys(false)) {
            ConfigurationSection item = items.getConfigurationSection(id);
            assertNotNull(item, id);
            assertTrue(new BigDecimal(item.getString("price")).signum() > 0, "Missing buy price for " + id);
            assertFalse(item.contains("sell-price"), "Food must not define a sell price: " + id);
            assertFalse(item.contains("sales"), "Food must not seed sale counters: " + id);
        }
    }

    @Test
    void formerDecorationItemsAreInBlocksWithNonOverlappingSlots() throws Exception {
        YamlConfiguration blocks = load("/shop/items/blocks.yml");
        ConfigurationSection items = blocks.getConfigurationSection("items");
        assertNotNull(items);

        Set<Integer> slots = new HashSet<>();
        for (String id : items.getKeys(false)) {
            ConfigurationSection item = items.getConfigurationSection(id);
            assertNotNull(item, id);
            assertTrue(slots.add(item.getInt("slot")), "Duplicate slot for " + id);
        }
        assertEquals(120, items.getKeys(false).size());
        assertEquals(75, items.getInt("oak_leaves.slot"));
        assertEquals("4.00", items.getString("oak_leaves.price"));
        assertEquals(118, items.getInt("orange_glazed_terracotta.slot"));
        assertEquals(119, items.getInt("light_blue_glazed_terracotta.slot"));
    }

    private static YamlConfiguration load(String resource) throws Exception {
        try (InputStream input = ShopResourceTest.class.getResourceAsStream(resource)) {
            assertNotNull(input, resource);
            return YamlConfiguration.loadConfiguration(new InputStreamReader(input, StandardCharsets.UTF_8));
        }
    }
}
