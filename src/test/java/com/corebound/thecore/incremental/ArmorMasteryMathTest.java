package com.corebound.thecore.incremental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ArmorMasteryMathTest {
    @Test
    void appliesOnlyTheRequestedUpgradesToEachArmorSlot() {
        assertTrue(ArmorMasteryMath.supports("NETHERITE_HELMET", ArmorUpgrade.PROTECTION));
        assertTrue(ArmorMasteryMath.supports("DIAMOND_HELMET", ArmorUpgrade.RESPIRATION));
        assertTrue(ArmorMasteryMath.supports("IRON_CHESTPLATE", ArmorUpgrade.THORNS));
        assertTrue(ArmorMasteryMath.supports("LEATHER_LEGGINGS", ArmorUpgrade.SWIFT_SNEAK));
        assertTrue(ArmorMasteryMath.supports("CHAINMAIL_BOOTS", ArmorUpgrade.SOUL_SPEED));

        assertFalse(ArmorMasteryMath.supports("NETHERITE_HELMET", ArmorUpgrade.SWIFT_SNEAK));
        assertFalse(ArmorMasteryMath.supports("DIAMOND_CHESTPLATE", ArmorUpgrade.DEPTH_STRIDER));
        assertFalse(ArmorMasteryMath.supports("LEATHER_LEGGINGS", ArmorUpgrade.FEATHER_FALLING));
        assertFalse(ArmorMasteryMath.supports("CHAINMAIL_BOOTS", ArmorUpgrade.AQUA_AFFINITY));
    }

    @Test
    void usesTheConfiguredMaximumLevelPerUpgrade() {
        assertEquals(10, ArmorMasteryMath.maxLevel(ArmorUpgrade.PROTECTION));
        assertEquals(10, ArmorMasteryMath.maxLevel(ArmorUpgrade.UNBREAKING));
        assertEquals(5, ArmorMasteryMath.maxLevel(ArmorUpgrade.SWIFT_SNEAK));
        assertEquals(1, ArmorMasteryMath.maxLevel(ArmorUpgrade.MENDING));
    }
}
