package com.corebound.thecore.listener;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IslandMobBoundaryPolicyTest {
    @Test
    void anIslandBoundMobCannotMoveOutsideItsIsland() {
        assertTrue(IslandMobBoundaryPolicy.shouldCancelMove(12L, null));
        assertTrue(IslandMobBoundaryPolicy.shouldCancelMove(12L, 13L));
        assertFalse(IslandMobBoundaryPolicy.shouldCancelMove(12L, 12L));
    }

    @Test
    void unboundMobsAreNotRestrictedUntilTheyEnterAnIsland() {
        assertFalse(IslandMobBoundaryPolicy.shouldCancelMove(null, null));
        assertFalse(IslandMobBoundaryPolicy.shouldCancelMove(null, 12L));
    }

    @Test
    void hostileMobsCannotEnterAnIslandWhenHostilesAreDisabled() {
        assertTrue(IslandMobBoundaryPolicy.shouldCancelMove(null, null, 12L, true, false));
        assertTrue(IslandMobBoundaryPolicy.shouldCancelMove(null, 11L, 12L, true, false));
    }

    @Test
    void hostileMobsCanMoveWithinAnIslandWhenHostilesAreDisabled() {
        assertFalse(IslandMobBoundaryPolicy.shouldCancelMove(12L, 12L, 12L, true, false));
        assertFalse(IslandMobBoundaryPolicy.shouldCancelMove(null, 12L, 12L, true, false));
    }

    @Test
    void passiveMobsMayEnterAnIslandWhenHostilesAreDisabled() {
        assertFalse(IslandMobBoundaryPolicy.shouldCancelMove(null, null, 12L, false, false));
    }

    @Test
    void hostileMobsMayEnterAnIslandWhenHostilesAreEnabled() {
        assertFalse(IslandMobBoundaryPolicy.shouldCancelMove(null, null, 12L, true, true));
    }
}
