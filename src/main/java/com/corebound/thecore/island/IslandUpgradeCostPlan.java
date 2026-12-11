package com.corebound.thecore.island;

import java.util.EnumSet;
import java.util.Set;

/** Defines which essence types are required for each purchased island-upgrade level. */
public final class IslandUpgradeCostPlan {
    public enum Essence {
        MINERAL,
        VEGETAL,
        HOSTILE,
        ARBOREAL
    }

    private IslandUpgradeCostPlan() {
    }

    public static Set<Essence> forNextLevel(int nextLevel) {
        if (nextLevel < 1) {
            throw new IllegalArgumentException("The next upgrade level must be positive.");
        }
        return Set.copyOf(switch (nextLevel) {
            case 1 -> EnumSet.of(Essence.MINERAL, Essence.VEGETAL);
            case 2 -> EnumSet.of(Essence.MINERAL, Essence.ARBOREAL);
            case 3 -> EnumSet.of(Essence.MINERAL, Essence.HOSTILE);
            case 4 -> EnumSet.of(Essence.MINERAL, Essence.VEGETAL, Essence.ARBOREAL);
            default -> EnumSet.allOf(Essence.class);
        });
    }
}
