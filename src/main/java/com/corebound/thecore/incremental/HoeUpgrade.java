package com.corebound.thecore.incremental;

import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;

public enum HoeUpgrade {
    EFFICIENCY("efficiency", null),
    REPAIR("repair", "mending"),
    DURABILITY("durability", "unbreaking"),
    TELEKINESIS("telekinesis", null),
    AREA("area", null),
    EXTRA_DROP("extra-drop", null);

    private final String path;
    private final String enchantmentKey;

    HoeUpgrade(String path, String enchantmentKey) {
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
        if (enchantmentKey == null) {
            return null;
        }
        return Registry.ENCHANTMENT.get(NamespacedKey.minecraft(enchantmentKey));
    }
}
