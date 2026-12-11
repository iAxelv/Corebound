package com.corebound.thecore.economy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** Shared inventory matching rules for shop sales and /sell. */
final class ShopInventory {
    record Sale(EconomyService.ShopItem item, int amount) { }
    record Stack(Material material, int amount, boolean hasItemMeta) { }

    private ShopInventory() { }

    static List<Sale> sellable(List<EconomyService.ShopItem> items, ItemStack[] contents) {
        List<Stack> stacks = new ArrayList<>();
        for (ItemStack stack : contents) {
            if (stack != null && !stack.getType().isAir()) {
                stacks.add(new Stack(stack.getType(), stack.getAmount(), stack.hasItemMeta()));
            }
        }
        return sellable(items, stacks);
    }

    static List<Sale> sellable(List<EconomyService.ShopItem> items, List<Stack> contents) {
        List<Sale> sales = new ArrayList<>();
        Set<Material> handledMaterials = new HashSet<>();
        items.stream().sorted(Comparator.comparing(EconomyService.ShopItem::id)).forEach(item -> {
            if (!EconomyService.canSell(item) || !handledMaterials.add(item.material())) return;
            int amount = count(contents, item.material());
            if (amount > 0) sales.add(new Sale(item, amount));
        });
        return List.copyOf(sales);
    }

    static int count(ItemStack[] contents, Material material) {
        int count = 0;
        for (ItemStack stack : contents) {
            if (stack != null && !stack.getType().isAir()
                    && matches(stack.getType(), stack.hasItemMeta(), material)) {
                count += stack.getAmount();
            }
        }
        return count;
    }

    static int count(List<Stack> contents, Material material) {
        return contents.stream().filter(stack -> matches(stack.material(), stack.hasItemMeta(), material))
                .mapToInt(Stack::amount).sum();
    }

    static boolean matches(Material stackMaterial, boolean hasItemMeta, Material targetMaterial) {
        return stackMaterial == targetMaterial && !hasItemMeta;
    }

    static ItemStack[] remove(ItemStack[] contents, Material material, int amount) {
        if (amount < 1) throw new IllegalArgumentException("Removal amount must be positive.");
        ItemStack template = new ItemStack(material);
        ItemStack[] updated = contents.clone();
        int remaining = amount;
        for (int index = 0; index < updated.length && remaining > 0; index++) {
            ItemStack stack = updated[index];
            if (stack == null || !stack.isSimilar(template)) continue;
            stack = stack.clone();
            int removed = Math.min(remaining, stack.getAmount());
            stack.setAmount(stack.getAmount() - removed);
            updated[index] = stack.getAmount() <= 0 ? null : stack;
            remaining -= removed;
        }
        if (remaining > 0) throw new IllegalArgumentException("Cannot remove more items than are present.");
        return updated;
    }
}
