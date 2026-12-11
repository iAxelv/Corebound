package com.corebound.thecore.incremental;

import java.util.Map;
import java.util.Set;

/** Pure armor-mastery slot and level rules. */
public final class ArmorMasteryMath {
    private ArmorMasteryMath() {
    }

    public static final Set<ArmorUpgrade> HELMET = Set.of(
            ArmorUpgrade.PROTECTION, ArmorUpgrade.RESPIRATION, ArmorUpgrade.AQUA_AFFINITY,
            ArmorUpgrade.THORNS, ArmorUpgrade.UNBREAKING, ArmorUpgrade.MENDING);
    public static final Set<ArmorUpgrade> CHESTPLATE = Set.of(
            ArmorUpgrade.PROTECTION, ArmorUpgrade.THORNS, ArmorUpgrade.UNBREAKING, ArmorUpgrade.MENDING);
    public static final Set<ArmorUpgrade> LEGGINGS = Set.of(
            ArmorUpgrade.PROTECTION, ArmorUpgrade.SWIFT_SNEAK, ArmorUpgrade.THORNS,
            ArmorUpgrade.UNBREAKING, ArmorUpgrade.MENDING);
    public static final Set<ArmorUpgrade> BOOTS = Set.of(
            ArmorUpgrade.PROTECTION, ArmorUpgrade.FEATHER_FALLING, ArmorUpgrade.DEPTH_STRIDER,
            ArmorUpgrade.SOUL_SPEED, ArmorUpgrade.THORNS, ArmorUpgrade.MENDING);

    private static final Map<ArmorUpgrade, Integer> MAX_LEVELS = Map.ofEntries(
            Map.entry(ArmorUpgrade.PROTECTION, 10),
            Map.entry(ArmorUpgrade.RESPIRATION, 10),
            Map.entry(ArmorUpgrade.AQUA_AFFINITY, 10),
            Map.entry(ArmorUpgrade.THORNS, 10),
            Map.entry(ArmorUpgrade.UNBREAKING, 10),
            Map.entry(ArmorUpgrade.MENDING, 1),
            Map.entry(ArmorUpgrade.SWIFT_SNEAK, 5),
            Map.entry(ArmorUpgrade.FEATHER_FALLING, 10),
            Map.entry(ArmorUpgrade.DEPTH_STRIDER, 10),
            Map.entry(ArmorUpgrade.SOUL_SPEED, 10));

    public static int maxLevel(ArmorUpgrade upgrade) {
        return MAX_LEVELS.getOrDefault(upgrade, 0);
    }

    public static boolean supports(String armorName, ArmorUpgrade upgrade) {
        if (armorName == null) {
            return false;
        }
        if (armorName.endsWith("_HELMET") || armorName.equals("HELMET")) {
            return HELMET.contains(upgrade);
        }
        if (armorName.endsWith("_CHESTPLATE") || armorName.equals("CHESTPLATE")) {
            return CHESTPLATE.contains(upgrade);
        }
        if (armorName.endsWith("_LEGGINGS") || armorName.equals("LEGGINGS")) {
            return LEGGINGS.contains(upgrade);
        }
        if (armorName.endsWith("_BOOTS") || armorName.equals("BOOTS")) {
            return BOOTS.contains(upgrade);
        }
        return false;
    }
}
