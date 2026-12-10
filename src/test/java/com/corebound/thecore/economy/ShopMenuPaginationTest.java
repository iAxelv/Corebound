package com.corebound.thecore.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ShopMenuPaginationTest {
    @Test
    void pagesAllItemsUsingOnlySlotsAboveTheReservedControlRow() {
        int contentSlots = 54 - 9;

        assertEquals(1, ShopMenu.pageCount(45, contentSlots));
        assertEquals(2, ShopMenu.pageCount(46, contentSlots));
        assertEquals(3, ShopMenu.pageCount(91, contentSlots));
    }

    @Test
    void regularPurchaseQuantityIsLimitedToOneStack() {
        assertEquals(1, ShopMenu.clampPurchaseQuantity(-5));
        assertEquals(1, ShopMenu.clampPurchaseQuantity(1));
        assertEquals(64, ShopMenu.clampPurchaseQuantity(64));
        assertEquals(64, ShopMenu.clampPurchaseQuantity(128));
    }
}
