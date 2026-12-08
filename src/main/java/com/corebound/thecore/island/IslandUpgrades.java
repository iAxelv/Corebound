package com.corebound.thecore.island;

public record IslandUpgrades(
        int radiusLevel,
        int memberCapacityLevel,
        int hopperCapacityLevel,
        int placedHoppers,
        boolean hopperCountInitialized) {

    public IslandUpgrades {
        if (radiusLevel < 0 || memberCapacityLevel < 0 || hopperCapacityLevel < 0 || placedHoppers < 0) {
            throw new IllegalArgumentException("Island upgrade levels and hopper count must not be negative.");
        }
    }

    public static IslandUpgrades initial() {
        return new IslandUpgrades(0, 0, 0, 0, false);
    }

    public IslandUpgrades withRadiusLevel(int level) {
        return new IslandUpgrades(level, memberCapacityLevel, hopperCapacityLevel, placedHoppers,
                hopperCountInitialized);
    }

    public IslandUpgrades withMemberCapacityLevel(int level) {
        return new IslandUpgrades(radiusLevel, level, hopperCapacityLevel, placedHoppers,
                hopperCountInitialized);
    }

    public IslandUpgrades withHopperCapacityLevel(int level) {
        return new IslandUpgrades(radiusLevel, memberCapacityLevel, level, placedHoppers,
                hopperCountInitialized);
    }

    public IslandUpgrades withPlacedHoppers(int count) {
        return new IslandUpgrades(radiusLevel, memberCapacityLevel, hopperCapacityLevel, count,
                hopperCountInitialized);
    }

    public IslandUpgrades withInitializedHopperCount(int count) {
        return new IslandUpgrades(radiusLevel, memberCapacityLevel, hopperCapacityLevel, count, true);
    }
}
