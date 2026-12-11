package com.corebound.thecore.incremental;

import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;

public enum SwordUpgrade {
    SHARPNESS("sharpness", "sharpness"),
    FIRE_ASPECT("fire-aspect", "fire_aspect"),
    LOOTING("looting", "looting"),
    KNOCKBACK("knockback", "knockback"),
    MENDING("mending", "mending"),
    SWEEPING("sweeping", "sweeping_edge"),
    DURABILITY("durability", "unbreaking"),
    TELEKINESIS("telekinesis", null),
    EXTRA_DROP("extra-drop", null);

    private final String path;
    private final String enchantmentKey;

    SwordUpgrade(String path, String enchantmentKey) {
        this.path = path;
        this.enchantmentKey = enchantmentKey;
    }

    public String path() {
        return path;
    }

    public boolean isEnchantment() {
        return enchantmentKey != null;
    }

    public Enchantment enchantment() {
        return enchantmentKey == null ? null
                : Registry.ENCHANTMENT.get(NamespacedKey.minecraft(enchantmentKey));
    }
}
