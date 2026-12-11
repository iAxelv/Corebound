package com.corebound.thecore.incremental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class NetheriteToolUpgradeListenerTest {
    @Test
    void mapsEverySupportedDiamondToolToItsNetheriteMaterial() {
        assertEquals(Material.NETHERITE_PICKAXE,
                NetheriteToolUpgradeListener.netheriteMaterial(Material.DIAMOND_PICKAXE));
        assertEquals(Material.NETHERITE_HOE,
                NetheriteToolUpgradeListener.netheriteMaterial(Material.DIAMOND_HOE));
        assertEquals(Material.NETHERITE_SWORD,
                NetheriteToolUpgradeListener.netheriteMaterial(Material.DIAMOND_SWORD));
        assertEquals(Material.NETHERITE_AXE,
                NetheriteToolUpgradeListener.netheriteMaterial(Material.DIAMOND_AXE));
        assertEquals(Material.NETHERITE_SHOVEL,
                NetheriteToolUpgradeListener.netheriteMaterial(Material.DIAMOND_SHOVEL));
    }

    @Test
    void mapsArmorFromEverySupportedMaterialToTheMatchingNetheritePiece() {
        Material[] helmets = {
            Material.LEATHER_HELMET,
            Material.CHAINMAIL_HELMET,
            Material.IRON_HELMET,
            Material.GOLDEN_HELMET,
            Material.DIAMOND_HELMET,
            Material.TURTLE_HELMET
        };
        Material[] chestplates = {
            Material.LEATHER_CHESTPLATE,
            Material.CHAINMAIL_CHESTPLATE,
            Material.IRON_CHESTPLATE,
            Material.GOLDEN_CHESTPLATE,
            Material.DIAMOND_CHESTPLATE
        };
        Material[] leggings = {
            Material.LEATHER_LEGGINGS,
            Material.CHAINMAIL_LEGGINGS,
            Material.IRON_LEGGINGS,
            Material.GOLDEN_LEGGINGS,
            Material.DIAMOND_LEGGINGS
        };
        Material[] boots = {
            Material.LEATHER_BOOTS,
            Material.CHAINMAIL_BOOTS,
            Material.IRON_BOOTS,
            Material.GOLDEN_BOOTS,
            Material.DIAMOND_BOOTS
        };

        assertMapsTo(helmets, Material.NETHERITE_HELMET);
        assertMapsTo(chestplates, Material.NETHERITE_CHESTPLATE);
        assertMapsTo(leggings, Material.NETHERITE_LEGGINGS);
        assertMapsTo(boots, Material.NETHERITE_BOOTS);
    }

    @Test
    void leavesUnsupportedEquipmentAndOtherItemsUnsupported() {
        assertNull(NetheriteToolUpgradeListener.netheriteMaterial(Material.IRON_SWORD));
        assertNull(NetheriteToolUpgradeListener.netheriteMaterial(Material.NETHERITE_AXE));
        assertNull(NetheriteToolUpgradeListener.netheriteMaterial(Material.NETHERITE_HELMET));
        assertNull(NetheriteToolUpgradeListener.netheriteMaterial(Material.NETHERITE_INGOT));
    }

    private static void assertMapsTo(Material[] sourceMaterials, Material netheriteMaterial) {
        for (Material sourceMaterial : sourceMaterials) {
            assertEquals(netheriteMaterial, NetheriteToolUpgradeListener.netheriteMaterial(sourceMaterial));
        }
    }
}
