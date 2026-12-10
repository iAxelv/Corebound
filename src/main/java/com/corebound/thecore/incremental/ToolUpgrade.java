package com.corebound.thecore.incremental;

import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;

public enum ToolUpgrade {
    EFFICIENCY("efficiency", "efficiency"),
    DURABILITY("durability", "unbreaking"),
    MENDING("mending", "mending"),
    SILK_TOUCH("silk-touch", "silk_touch"),
    LUMBERJACK("lumberjack", null),
    TELEKINESIS("telekinesis", null),
    EXTRA_DROP("extra-drop", null);

    private final String path;
    private final String enchantmentKey;

    ToolUpgrade(String path, String enchantmentKey) {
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
        return enchantmentKey == null ? null : Registry.ENCHANTMENT.get(NamespacedKey.minecraft(enchantmentKey));
    }
}
