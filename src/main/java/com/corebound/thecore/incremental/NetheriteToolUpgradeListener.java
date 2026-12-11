package com.corebound.thecore.incremental;

import com.corebound.thecore.message.Messages;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Handles the shared inventory action for upgrading eligible equipment to netherite. */
public final class NetheriteToolUpgradeListener implements Listener {
    private record Upgrade(Material netheriteMaterial, String messageKey) {}

    private static final Map<Material, Upgrade> UPGRADES = Map.ofEntries(
            Map.entry(Material.DIAMOND_PICKAXE, new Upgrade(Material.NETHERITE_PICKAXE, "pickaxe-netherite-upgraded")),
            Map.entry(Material.DIAMOND_HOE, new Upgrade(Material.NETHERITE_HOE, "hoe-netherite-upgraded")),
            Map.entry(Material.DIAMOND_SWORD, new Upgrade(Material.NETHERITE_SWORD, "sword-netherite-upgraded")),
            Map.entry(Material.DIAMOND_AXE, new Upgrade(Material.NETHERITE_AXE, "axe-netherite-upgraded")),
            Map.entry(Material.DIAMOND_SHOVEL, new Upgrade(Material.NETHERITE_SHOVEL, "shovel-netherite-upgraded")),
            Map.entry(Material.LEATHER_HELMET, armorUpgrade(Material.NETHERITE_HELMET)),
            Map.entry(Material.LEATHER_CHESTPLATE, armorUpgrade(Material.NETHERITE_CHESTPLATE)),
            Map.entry(Material.LEATHER_LEGGINGS, armorUpgrade(Material.NETHERITE_LEGGINGS)),
            Map.entry(Material.LEATHER_BOOTS, armorUpgrade(Material.NETHERITE_BOOTS)),
            Map.entry(Material.CHAINMAIL_HELMET, armorUpgrade(Material.NETHERITE_HELMET)),
            Map.entry(Material.CHAINMAIL_CHESTPLATE, armorUpgrade(Material.NETHERITE_CHESTPLATE)),
            Map.entry(Material.CHAINMAIL_LEGGINGS, armorUpgrade(Material.NETHERITE_LEGGINGS)),
            Map.entry(Material.CHAINMAIL_BOOTS, armorUpgrade(Material.NETHERITE_BOOTS)),
            Map.entry(Material.IRON_HELMET, armorUpgrade(Material.NETHERITE_HELMET)),
            Map.entry(Material.IRON_CHESTPLATE, armorUpgrade(Material.NETHERITE_CHESTPLATE)),
            Map.entry(Material.IRON_LEGGINGS, armorUpgrade(Material.NETHERITE_LEGGINGS)),
            Map.entry(Material.IRON_BOOTS, armorUpgrade(Material.NETHERITE_BOOTS)),
            Map.entry(Material.GOLDEN_HELMET, armorUpgrade(Material.NETHERITE_HELMET)),
            Map.entry(Material.GOLDEN_CHESTPLATE, armorUpgrade(Material.NETHERITE_CHESTPLATE)),
            Map.entry(Material.GOLDEN_LEGGINGS, armorUpgrade(Material.NETHERITE_LEGGINGS)),
            Map.entry(Material.GOLDEN_BOOTS, armorUpgrade(Material.NETHERITE_BOOTS)),
            Map.entry(Material.DIAMOND_HELMET, armorUpgrade(Material.NETHERITE_HELMET)),
            Map.entry(Material.DIAMOND_CHESTPLATE, armorUpgrade(Material.NETHERITE_CHESTPLATE)),
            Map.entry(Material.DIAMOND_LEGGINGS, armorUpgrade(Material.NETHERITE_LEGGINGS)),
            Map.entry(Material.DIAMOND_BOOTS, armorUpgrade(Material.NETHERITE_BOOTS)),
            Map.entry(Material.TURTLE_HELMET, armorUpgrade(Material.NETHERITE_HELMET)));

    private static Upgrade armorUpgrade(Material material) {
        return new Upgrade(material, "armor-netherite-upgraded");
    }

    private final Messages messages;

    public NetheriteToolUpgradeListener(Messages messages) {
        this.messages = messages;
    }

    @EventHandler(ignoreCancelled = true)
    public void onNetheriteToolUpgrade(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getClickedInventory() instanceof PlayerInventory inventory)
                || event.getView().getTopInventory().getType() != InventoryType.CRAFTING
                || (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT)) {
            return;
        }

        ItemStack ingot = event.getCursor();
        ItemStack target = event.getCurrentItem();
        if (ingot == null || ingot.getType() != Material.NETHERITE_INGOT || target == null) {
            return;
        }
        Upgrade upgrade = UPGRADES.get(target.getType());
        if (upgrade == null) {
            return;
        }

        ItemMeta meta = target.getItemMeta();
        ItemStack upgraded = target.clone();
        upgraded.setType(upgrade.netheriteMaterial());
        if (meta != null) {
            upgraded.setItemMeta(meta);
        }

        event.setCancelled(true);
        inventory.setItem(event.getSlot(), upgraded);
        if (ingot.getAmount() == 1) {
            event.getView().setCursor(null);
        } else {
            ItemStack remaining = ingot.clone();
            remaining.setAmount(ingot.getAmount() - 1);
            event.getView().setCursor(remaining);
        }
        player.playSound(player.getLocation(), Sound.BLOCK_SMITHING_TABLE_USE, 0.8f, 1.0f);
        messages.send(player, upgrade.messageKey());
    }

    static Material netheriteMaterial(Material diamondMaterial) {
        Upgrade upgrade = UPGRADES.get(diamondMaterial);
        return upgrade == null ? null : upgrade.netheriteMaterial();
    }
}
