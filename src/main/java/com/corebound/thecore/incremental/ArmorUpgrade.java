package com.corebound.thecore.incremental;

import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;

/** One armor-mastery upgrade and its vanilla enchantment. */
public enum ArmorUpgrade {
    PROTECTION("protection", "protection"),
    RESPIRATION("respiration", "respiration"),
    AQUA_AFFINITY("aqua-affinity", "aqua_affinity"),
    THORNS("thorns", "thorns"),
    UNBREAKING("unbreaking", "unbreaking"),
    MENDING("mending", "mending"),
    SWIFT_SNEAK("swift-sneak", "swift_sneak"),
    FEATHER_FALLING("feather-falling", "feather_falling"),
    DEPTH_STRIDER("depth-strider", "depth_strider"),
    SOUL_SPEED("soul-speed", "soul_speed");

    private final String path;
    private final String enchantmentKey;

    ArmorUpgrade(String path, String enchantmentKey) {
        this.path = path;
        this.enchantmentKey = enchantmentKey;
    }

    public String path() {
        return path;
    }

    public Enchantment enchantment() {
        return Registry.ENCHANTMENT.get(NamespacedKey.minecraft(enchantmentKey));
    }
}
