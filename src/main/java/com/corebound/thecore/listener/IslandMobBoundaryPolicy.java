package com.corebound.thecore.listener;

final class IslandMobBoundaryPolicy {
    private IslandMobBoundaryPolicy() {
    }

    static boolean shouldCancelMove(Long assignedIsland, Long destinationIsland) {
        return assignedIsland != null && !assignedIsland.equals(destinationIsland);
    }
}
