package com.corebound.thecore.incremental;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CoreMenuPurchaseStateTest {
    @Test
    void levelLockedTakesPriorityOverEnergy() {
        assertEquals(CoreMenu.PurchaseState.LEVEL_LOCKED, CoreMenu.purchaseState(false, 5000, 500));
    }

    @Test
    void unlockedWithoutEnoughEnergyIsUnpaid() {
        assertEquals(CoreMenu.PurchaseState.UNPAID, CoreMenu.purchaseState(true, 999.9, 1000));
        assertEquals(CoreMenu.PurchaseState.UNPAID, CoreMenu.purchaseState(true, 0, 500));
    }

    @Test
    void unlockedWithExactCostIsAvailable() {
        assertEquals(CoreMenu.PurchaseState.AVAILABLE, CoreMenu.purchaseState(true, 1000, 1000));
    }

    @Test
    void unlockedWithMoreEnergyIsAvailable() {
        assertEquals(CoreMenu.PurchaseState.AVAILABLE, CoreMenu.purchaseState(true, 1_000_000, 500));
    }
}
