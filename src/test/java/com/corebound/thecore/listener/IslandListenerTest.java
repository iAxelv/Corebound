package com.corebound.thecore.listener;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Material;
import org.bukkit.event.block.Action;
import org.junit.jupiter.api.Test;

class IslandListenerTest {
    @Test
    void onlyRightClickingAnEnchantingTableIsBlockedByTheBlockInteractionGuard() {
        assertTrue(IslandListener.isEnchantingTableInteraction(Material.ENCHANTING_TABLE, Action.RIGHT_CLICK_BLOCK));
        assertFalse(IslandListener.isEnchantingTableInteraction(Material.ENCHANTING_TABLE, Action.LEFT_CLICK_BLOCK));
        assertFalse(IslandListener.isEnchantingTableInteraction(Material.STONE, Action.RIGHT_CLICK_BLOCK));
    }

}
