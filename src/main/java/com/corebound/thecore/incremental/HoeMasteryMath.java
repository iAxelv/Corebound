package com.corebound.thecore.incremental;

import java.util.Set;
import org.bukkit.Material;

/** Pure hoe-mastery calculations that can be tested without bootstrapping a Paper server. */
public final class HoeMasteryMath {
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

    public static String levelKeyName(HoeUpgrade upgrade) {
        return "hoe_" + upgrade.path();
    }

    public static String loreSizeKeyName() {
        return "hoe_lore_size";
    }
}
