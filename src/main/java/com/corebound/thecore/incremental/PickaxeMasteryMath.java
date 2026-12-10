package com.corebound.thecore.incremental;

import org.bukkit.configuration.file.YamlConfiguration;

/** Pure pickaxe-mastery config and level rules. */
final class PickaxeMasteryMath {
    private PickaxeMasteryMath() {
    }

    static int maxLevel(PickaxeUpgrade upgrade) {
        return switch (upgrade) {
            case TELEKINESIS, REPAIR -> 1;
            case EXTRA_DROP -> 3;
            default -> 10;
        };
    }

    static void enforceSingleLevelRepair(YamlConfiguration config) {
        config.set("items.repair.max-level", maxLevel(PickaxeUpgrade.REPAIR));
    }

    static int effectiveLevel(int storedLevel, int maxLevel) {
        return Math.max(0, Math.min(maxLevel, storedLevel));
    }
}
