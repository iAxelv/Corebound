package com.corebound.thecore.incremental;

import java.util.Set;
import org.bukkit.Material;

/** Pure hoe-mastery calculations that can be tested without bootstrapping a Paper server. */
public final class HoeMasteryMath {
    /** Damage value returned by {@link #nextDamage(int, int)} when the tool must break. */
    public static final int BROKEN = -1;

    private static final Set<Material> CROPS = Set.of(
            Material.WHEAT,
            Material.CARROTS,
            Material.POTATOES,
            Material.BEETROOTS,
            Material.NETHER_WART,
            Material.COCOA,
            Material.SWEET_BERRY_BUSH,
            Material.PUMPKIN_STEM,
            Material.MELON_STEM,
            Material.TORCHFLOWER_CROP,
            Material.PITCHER_CROP);

    private HoeMasteryMath() {
    }

    public static boolean isSupportedCrop(Material material) {
        return CROPS.contains(material);
    }

    public static boolean isMature(Material material, int age, int maximumAge) {
        return isSupportedCrop(material) && maximumAge >= 0 && age >= maximumAge;
    }

    public static int areaSize(int level) {
        int bounded = Math.max(0, Math.min(4, level));
        return bounded + 1;
    }

    public static int efficiencyChance(int level) {
        int bounded = Math.max(0, Math.min(10, level));
        return bounded == 0 ? 0 : 10 + (bounded - 1) * 5;
    }

    /**
     * Damage the tool should hold after one more harvest, or {@link #BROKEN} when that harvest breaks it.
     * A maximum durability of zero or less means the item cannot be damaged, so the damage is kept.
     */
    public static int nextDamage(int currentDamage, int maxDamage) {
        int current = Math.max(0, currentDamage);
        if (maxDamage <= 0) {
            return current;
        }
        int next = current + 1;
        return next >= maxDamage ? BROKEN : next;
    }

    public static String levelKeyName(HoeUpgrade upgrade) {
        return "hoe_" + upgrade.path();
    }

    public static String loreSizeKeyName() {
        return "hoe_lore_size";
    }
}
