package com.corebound.thecore.incremental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Map;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class VegetalHarvestMathTest {
    @Test
    void onlyConfiguredHarvestProductsMatchTheirHarvestSources() {
        assertTrue(VegetalHarvestMath.isEligibleDrop(Material.NETHER_WART, Material.NETHER_WART));
        assertTrue(VegetalHarvestMath.isEligibleDrop(Material.MELON, Material.MELON_SLICE));
        assertFalse(VegetalHarvestMath.isEligibleDrop(Material.MELON, Material.MELON));
        assertTrue(VegetalHarvestMath.isEligibleDrop(Material.PUMPKIN, Material.PUMPKIN));
        assertFalse(VegetalHarvestMath.isEligibleDrop(Material.PUMPKIN, Material.CARVED_PUMPKIN));
        assertTrue(VegetalHarvestMath.isEligibleDrop(Material.SWEET_BERRY_BUSH, Material.SWEET_BERRIES));
        assertTrue(VegetalHarvestMath.isEligibleDrop(Material.CAVE_VINES, Material.GLOW_BERRIES));
        assertTrue(VegetalHarvestMath.isEligibleDrop(Material.BROWN_MUSHROOM_BLOCK, Material.BROWN_MUSHROOM));
        assertTrue(VegetalHarvestMath.isEligibleDrop(Material.OAK_LEAVES, Material.OAK_SAPLING));
        assertTrue(VegetalHarvestMath.isEligibleDrop(Material.MANGROVE_LEAVES, Material.MANGROVE_PROPAGULE));
        assertFalse(VegetalHarvestMath.isEligibleDrop(Material.OAK_LEAVES, Material.OAK_LEAVES));
    }

    @Test
    void directlyPlantedNetherWartOnlyRewardsAfterItMatures() {
        assertFalse(VegetalHarvestMath.isMatureNetherWart(2, 3));
        assertTrue(VegetalHarvestMath.isMatureNetherWart(3, 3));
    }

    @Test
    void rewardsUseActualMatchingDropCountsAndConfiguredUnitPrices() {
        BigDecimal reward = VegetalHarvestMath.reward(
                Material.MELON,
                Map.of(Material.MELON_SLICE, 7, Material.MELON, 1, Material.PUMPKIN, 2),
                Map.of(Material.MELON_SLICE, new BigDecimal("0.05"), Material.PUMPKIN, new BigDecimal("0.5")),
                false,
                false);

        assertEquals(new BigDecimal("0.35"), reward);
    }

    @Test
    void placedBlocksSilkTouchAndNonHarvestSourcesNeverReward() {
        Map<Material, Integer> drops = Map.of(Material.NETHER_WART, 3);
        Map<Material, BigDecimal> values = Map.of(Material.NETHER_WART, new BigDecimal("0.7"));

        assertEquals(BigDecimal.ZERO,
                VegetalHarvestMath.reward(Material.NETHER_WART, drops, values, true, false));
        assertEquals(BigDecimal.ZERO,
                VegetalHarvestMath.reward(Material.NETHER_WART, drops, values, false, true));
        assertEquals(BigDecimal.ZERO,
                VegetalHarvestMath.reward(Material.WHEAT, drops, values, false, false));
    }

    @Test
    void nonPositiveOrMissingPricesAndDropCountsAreIgnored() {
        BigDecimal reward = VegetalHarvestMath.reward(
                Material.SWEET_BERRY_BUSH,
                Map.of(Material.SWEET_BERRIES, 4),
                Map.of(Material.SWEET_BERRIES, BigDecimal.ZERO),
                false,
                false);

        assertEquals(BigDecimal.ZERO, reward);
        assertFalse(VegetalHarvestMath.isHarvestSource(Material.CARROTS));
    }
}
