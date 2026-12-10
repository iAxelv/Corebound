package com.corebound.thecore.incremental;

import java.math.BigDecimal;
import java.util.Map;
import org.bukkit.Material;

/** Pure eligibility and reward calculations for harvest-based Vegetal Essence. */
public final class VegetalHarvestMath {
    private VegetalHarvestMath() {
    }

    public static boolean isHarvestSource(Material source) {
        String name = source.name();
        return source == Material.NETHER_WART
                || source == Material.MELON
                || source == Material.PUMPKIN
                || source == Material.BROWN_MUSHROOM
                || source == Material.RED_MUSHROOM
                || source == Material.BROWN_MUSHROOM_BLOCK
                || source == Material.RED_MUSHROOM_BLOCK
                || source == Material.MUSHROOM_STEM
                || source == Material.SWEET_BERRY_BUSH
                || source == Material.CAVE_VINES
                || source == Material.CAVE_VINES_PLANT
                || name.endsWith("_LEAVES");
    }

    public static boolean isMatureNetherWart(int age, int maximumAge) {
        return maximumAge > 0 && age >= maximumAge;
    }

    public static boolean isEligibleDrop(Material source, Material drop) {
        if (source == Material.NETHER_WART) {
            return drop == Material.NETHER_WART;
        }
        if (source == Material.MELON) {
            return drop == Material.MELON_SLICE;
        }
        if (source == Material.PUMPKIN) {
            return drop == Material.PUMPKIN;
        }
        if (source == Material.SWEET_BERRY_BUSH) {
            return drop == Material.SWEET_BERRIES;
        }
        if (source == Material.CAVE_VINES || source == Material.CAVE_VINES_PLANT) {
            return drop == Material.GLOW_BERRIES;
        }
        if (source == Material.BROWN_MUSHROOM || source == Material.BROWN_MUSHROOM_BLOCK
                || source == Material.RED_MUSHROOM || source == Material.RED_MUSHROOM_BLOCK
                || source == Material.MUSHROOM_STEM) {
            return drop == Material.BROWN_MUSHROOM || drop == Material.RED_MUSHROOM;
        }
        return source.name().endsWith("_LEAVES")
                && (drop.name().endsWith("_SAPLING") || drop == Material.MANGROVE_PROPAGULE)
                && drop != Material.BAMBOO_SAPLING;
    }

    public static BigDecimal reward(
            Material source,
            Map<Material, Integer> drops,
            Map<Material, BigDecimal> unitValues,
            boolean playerPlaced,
            boolean silkTouch) {
        if (!isHarvestSource(source) || playerPlaced || silkTouch) {
            return BigDecimal.ZERO;
        }
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<Material, Integer> entry : drops.entrySet()) {
            int amount = entry.getValue() == null ? 0 : entry.getValue();
            BigDecimal value = unitValues.get(entry.getKey());
            if (amount > 0 && value != null && value.signum() > 0
                    && isEligibleDrop(source, entry.getKey())) {
                total = total.add(value.multiply(BigDecimal.valueOf(amount)));
            }
        }
        return total;
    }
}
