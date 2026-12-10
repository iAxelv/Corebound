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
}
