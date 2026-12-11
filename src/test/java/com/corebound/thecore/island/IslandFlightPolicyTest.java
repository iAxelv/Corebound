package com.corebound.thecore.island;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class IslandFlightPolicyTest {
    @Test
    void flightRequiresTheIslandWorldAndAnIslandLocation() {
        assertTrue(IslandFlightPolicy.canFly(true, true, true, false));
        assertTrue(IslandFlightPolicy.canFly(true, true, false, true));
        assertFalse(IslandFlightPolicy.canFly(false, true, true, true));
        assertFalse(IslandFlightPolicy.canFly(true, false, true, true));
    }

    @Test
    void permissionsAndBypassControlMembersAndVisitors() {
        UUID owner = UUID.randomUUID();
        UUID member = UUID.randomUUID();

        assertFalse(IslandFlightPolicy.shouldDisableForIslandPermission(owner, owner, true, false, false));
        assertTrue(IslandFlightPolicy.shouldDisableForIslandPermission(member, owner, true, false, false));
        assertFalse(IslandFlightPolicy.shouldDisableForIslandPermission(member, owner, true, false, true));
    }
}
