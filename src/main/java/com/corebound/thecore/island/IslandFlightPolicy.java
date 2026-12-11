package com.corebound.thecore.island;

import java.util.UUID;

public final class IslandFlightPolicy {
    private IslandFlightPolicy() {
    }

    public static boolean canFly(boolean inIslandWorld, boolean insideIsland,
            boolean hasIslandPermission, boolean hasBypass) {
        return inIslandWorld && insideIsland && (hasIslandPermission || hasBypass);
    }

    public static boolean shouldDisableOutsideIsland(boolean inIslandWorld, boolean insideIsland) {
        return !inIslandWorld || !insideIsland;
    }

    public static boolean shouldDisableForIslandPermission(
            UUID playerId, UUID islandOwner, boolean member, boolean permissionEnabled, boolean bypass) {
        if (bypass) {
            return false;
        }
        if (playerId.equals(islandOwner)) {
            return false;
        }
        return member && !permissionEnabled;
    }
}
