package com.corebound.thecore.incremental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class HoeMasteryMathTest {
    @Test
    void supportsOnlyTheConfiguredCropMaterialsAndRequiresMaximumAge() {
        Set<Material> crops = Set.of(
                Material.WHEAT,
                Material.CARROTS,
                Material.POTATOES,
                Material.BEETROOTS,
                Material.NETHER_WART,
                Material.COCOA,
                Material.SWEET_BERRY_BUSH,
                Material.PUMPKIN_STEM,
                Material.MELON_STEM,
                Material.TORCHFLOWER_CROP,
                Material.PITCHER_CROP);

        for (Material crop : crops) {
            assertTrue(HoeMasteryMath.isSupportedCrop(crop), crop.name());
            assertTrue(HoeMasteryMath.isMature(crop, 7, 7), crop.name());
            assertFalse(HoeMasteryMath.isMature(crop, 6, 7), crop.name());
        }
        assertFalse(HoeMasteryMath.isSupportedCrop(Material.WHEAT_SEEDS));
        assertFalse(HoeMasteryMath.isMature(Material.WHEAT_SEEDS, 7, 7));
        assertFalse(HoeMasteryMath.isMature(Material.WHEAT, 0, -1));
    }

    @Test
    void areaLevelsMapToOneThroughFiveSquareAreasAndClamp() {
        assertEquals(java.util.List.of(1, 2, 3, 4, 5), IntStream.rangeClosed(0, 4)
                .map(HoeMasteryMath::areaSize).boxed().toList());
        assertEquals(1, HoeMasteryMath.areaSize(-1));
        assertEquals(5, HoeMasteryMath.areaSize(5));
    }

    @Test
    void efficiencyChanceHasExpectedBoundaries() {
        assertEquals(0, HoeMasteryMath.efficiencyChance(0));
        assertEquals(10, HoeMasteryMath.efficiencyChance(1));
        assertEquals(55, HoeMasteryMath.efficiencyChance(10));
        assertEquals(55, HoeMasteryMath.efficiencyChance(11));
        assertEquals(0, HoeMasteryMath.efficiencyChance(-1));
        assertEquals(java.util.List.of(10, 15, 20, 25, 30, 35, 40, 45, 50, 55),
                IntStream.rangeClosed(1, 10).map(HoeMasteryMath::efficiencyChance).boxed().toList());
    }

    @Test
    void nextDamageIncrementsUntilTheToolBreaksExactlyOnce() {
        assertEquals(1, HoeMasteryMath.nextDamage(0, 59));
        assertEquals(58, HoeMasteryMath.nextDamage(57, 59));
        assertEquals(HoeMasteryMath.BROKEN, HoeMasteryMath.nextDamage(58, 59));
        assertEquals(HoeMasteryMath.BROKEN, HoeMasteryMath.nextDamage(59, 59));
        assertEquals(HoeMasteryMath.BROKEN, HoeMasteryMath.nextDamage(1560, 1561));
    }

    @Test
    void nextDamageKeepsToolsWithoutMaxDurabilityUntouched() {
        assertEquals(0, HoeMasteryMath.nextDamage(0, 0));
        assertEquals(0, HoeMasteryMath.nextDamage(-5, 0));
        assertEquals(7, HoeMasteryMath.nextDamage(7, -1));
    }

    @Test
    void pdcKeyNamesAreSeparatedFromPickaxeMastery() {
        Set<String> hoeKeys = java.util.Arrays.stream(HoeUpgrade.values())
                .map(HoeMasteryMath::levelKeyName)
                .collect(Collectors.toSet());
        assertEquals(HoeUpgrade.values().length, hoeKeys.size());
        assertTrue(hoeKeys.stream().allMatch(key -> key.startsWith("hoe_")));
        assertTrue(hoeKeys.stream().noneMatch(key -> key.startsWith("pickaxe_")));
        assertEquals("hoe_lore_size", HoeMasteryMath.loreSizeKeyName());
    }
}
