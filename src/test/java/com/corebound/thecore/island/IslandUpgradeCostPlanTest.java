package com.corebound.thecore.island;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Set;
import org.junit.jupiter.api.Test;

class IslandUpgradeCostPlanTest {
    @Test
    void rotatesSecondaryEssencesAndAddsMoreTypesAtHigherLevels() {
        assertEquals(Set.of(IslandUpgradeCostPlan.Essence.MINERAL, IslandUpgradeCostPlan.Essence.VEGETAL),
                IslandUpgradeCostPlan.forNextLevel(1));
        assertEquals(Set.of(IslandUpgradeCostPlan.Essence.MINERAL, IslandUpgradeCostPlan.Essence.ARBOREAL),
                IslandUpgradeCostPlan.forNextLevel(2));
        assertEquals(Set.of(IslandUpgradeCostPlan.Essence.MINERAL, IslandUpgradeCostPlan.Essence.HOSTILE),
                IslandUpgradeCostPlan.forNextLevel(3));
        assertEquals(Set.of(IslandUpgradeCostPlan.Essence.MINERAL, IslandUpgradeCostPlan.Essence.VEGETAL,
                IslandUpgradeCostPlan.Essence.ARBOREAL), IslandUpgradeCostPlan.forNextLevel(4));
        assertEquals(Set.of(IslandUpgradeCostPlan.Essence.MINERAL, IslandUpgradeCostPlan.Essence.VEGETAL,
                IslandUpgradeCostPlan.Essence.HOSTILE, IslandUpgradeCostPlan.Essence.ARBOREAL),
                IslandUpgradeCostPlan.forNextLevel(5));
        assertEquals(IslandUpgradeCostPlan.forNextLevel(5), IslandUpgradeCostPlan.forNextLevel(6));
    }

    @Test
    void rejectsInvalidLevels() {
        assertThrows(IllegalArgumentException.class, () -> IslandUpgradeCostPlan.forNextLevel(0));
    }
}
