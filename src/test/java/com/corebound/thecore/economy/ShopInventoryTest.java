package com.corebound.thecore.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class ShopInventoryTest {
    @Test
    void plansConfiguredPlainItemsOnceAndExcludesUnconfiguredOrMetadataItems() {
        List<ShopInventory.Stack> inventory = List.of(
                new ShopInventory.Stack(Material.STONE, 32, false),
                new ShopInventory.Stack(Material.DIRT, 16, false),
                new ShopInventory.Stack(Material.STONE, 5, false),
                new ShopInventory.Stack(Material.STONE, 12, true));
        EconomyService.ShopItem stone = item("blocks.stone", Material.STONE);
        EconomyService.ShopItem duplicateStone = item("misc.stone", Material.STONE);

        List<ShopInventory.Sale> sales = ShopInventory.sellable(
                List.of(duplicateStone, stone), inventory);

        assertEquals(1, sales.size());
        assertEquals("blocks.stone", sales.getFirst().item().id());
        assertEquals(37, sales.getFirst().amount());
    }

    @Test
    void excludesFoodEvenWhenItsRuntimeItemHasABuyPrice() {
        EconomyService.ShopItem food = item("food.cooked_beef", Material.COOKED_BEEF);
        EconomyService.ShopItem blocks = item("blocks.stone", Material.STONE);
        List<ShopInventory.Stack> inventory = List.of(
                new ShopInventory.Stack(Material.COOKED_BEEF, 16, false),
                new ShopInventory.Stack(Material.STONE, 32, false));

        List<ShopInventory.Sale> sales = ShopInventory.sellable(List.of(food, blocks), inventory);

        assertEquals(1, sales.size());
        assertEquals("blocks.stone", sales.getFirst().item().id());
        assertEquals(32, sales.getFirst().amount());
        assertFalse(EconomyService.canSell(food));
        assertTrue(EconomyService.canSell(blocks));
    }

    @Test
    void onlyCountsStacksWithoutMetadataOfTheConfiguredMaterial() {
        List<ShopInventory.Stack> inventory = List.of(
                new ShopInventory.Stack(Material.STONE, 32, false),
                new ShopInventory.Stack(Material.STONE, 12, true),
                new ShopInventory.Stack(Material.DIRT, 16, false));

        assertEquals(32, ShopInventory.count(inventory, Material.STONE));
    }

    private static EconomyService.ShopItem item(String id, Material material) {
        return new EconomyService.ShopItem(id, id.substring(0, id.indexOf('.')), material,
                0, "", List.of(), new BigDecimal("1.00"), 64, 0);
    }
}
