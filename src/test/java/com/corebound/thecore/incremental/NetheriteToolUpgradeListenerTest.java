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
    void leavesNonDiamondToolsAndOtherItemsUnsupported() {
        assertNull(NetheriteToolUpgradeListener.netheriteMaterial(Material.IRON_SWORD));
        assertNull(NetheriteToolUpgradeListener.netheriteMaterial(Material.NETHERITE_AXE));
        assertNull(NetheriteToolUpgradeListener.netheriteMaterial(Material.NETHERITE_INGOT));
    }
}
