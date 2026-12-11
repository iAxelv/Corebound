package com.corebound.thecore.island;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Mineral block families that contribute to an island's constructed level. */
public enum IslandLevelBlock {
    COAL("coal", List.of("COAL_BLOCK"), 1),
    IRON("iron", List.of("IRON_BLOCK", "RAW_IRON_BLOCK"), 2),
    COPPER("copper", List.of(
            "COPPER_BLOCK", "EXPOSED_COPPER", "WEATHERED_COPPER", "OXIDIZED_COPPER",
            "WAXED_COPPER_BLOCK", "WAXED_EXPOSED_COPPER", "WAXED_WEATHERED_COPPER",
            "WAXED_OXIDIZED_COPPER", "RAW_COPPER_BLOCK"), 2),
    DIAMOND("diamond", List.of("DIAMOND_BLOCK"), 5),
    REDSTONE("redstone", List.of("REDSTONE_BLOCK"), 4),
    LAPIS("lapis", List.of("LAPIS_BLOCK"), 3),
    GOLD("gold", List.of("GOLD_BLOCK", "RAW_GOLD_BLOCK"), 3),
    AMETHYST("amethyst", List.of("AMETHYST_BLOCK", "BUDDING_AMETHYST"), 3),
    NETHERITE("netherite", List.of("NETHERITE_BLOCK"), 10);

    private final String key;
    private final List<String> materials;
    private final long defaultWeight;

    IslandLevelBlock(String key, List<String> materials, long defaultWeight) {
        this.key = key;
        this.materials = materials;
        this.defaultWeight = defaultWeight;
    }

    public String key() {
        return key;
    }

    public List<String> materials() {
        return materials;
    }

    public long defaultWeight() {
        return defaultWeight;
    }

    public static Optional<IslandLevelBlock> fromMaterial(String material) {
        String normalized = material.toUpperCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(block -> block.materials.contains(normalized))
                .findFirst();
    }
}
