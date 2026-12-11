package com.corebound.thecore.listener;

final class IslandMobBoundaryPolicy {
    private IslandMobBoundaryPolicy() {
    }

    static boolean shouldCancelMove(Long assignedIsland, Long destinationIsland) {
        return assignedIsland != null && !assignedIsland.equals(destinationIsland);
    }

    static boolean shouldCancelMove(
            Long assignedIsland,
            Long originIsland,
            Long destinationIsland,
            boolean hostile,
            boolean hostileMobsEnabled) {
        boolean enteringDestination = destinationIsland != null
                && !destinationIsland.equals(assignedIsland)
                && !destinationIsland.equals(originIsland);
        if (hostile && enteringDestination && !hostileMobsEnabled) {
            return true;
        }
        return shouldCancelMove(assignedIsland, destinationIsland);
    }
}
