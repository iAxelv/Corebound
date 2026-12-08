package com.corebound.thecore.gui;

import com.corebound.thecore.island.IslandData;
import com.corebound.thecore.island.IslandPermission;
import com.corebound.thecore.island.IslandRepository;
import com.corebound.thecore.island.IslandUpgradeService;
import com.corebound.thecore.island.IslandUpgradeService.Info;
import com.corebound.thecore.island.IslandUpgradeService.Type;
import com.corebound.thecore.message.Messages;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

public final class IslandUpgradeMenu implements Listener {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final int SIZE = 27;

    private static final class Holder implements InventoryHolder {
        private final UUID islandOwner;
        private Inventory inventory;

        private Holder(UUID islandOwner) {
            this.islandOwner = islandOwner;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final JavaPlugin plugin;
    private final IslandRepository repository;
    private final IslandUpgradeService upgrades;
    private final Messages messages;

    public IslandUpgradeMenu(
            JavaPlugin plugin,
            IslandRepository repository,
            IslandUpgradeService upgrades,
            Messages messages) {
        this.plugin = plugin;
        this.repository = repository;
        this.upgrades = upgrades;
        this.messages = messages;
    }

    public void open(Player player, IslandData island) {
        IslandData current = repository.byOwner(island.owner()).orElse(null);
        if (current == null) {
            messages.send(player, "island-not-created");
            return;
        }
        if (!current.hasPermission(player.getUniqueId(), IslandPermission.MANAGE_UPGRADES)) {
            messages.send(player, "island-permission-denied");
            return;
        }
        if (!current.upgrades().hopperCountInitialized()) {
            messages.send(player, "island-hopper-counting");
            upgrades.ensureHopperCount(current, successful -> player.getScheduler().run(plugin, task -> {
                if (!successful) {
                    messages.send(player, "island-hopper-count-failed");
                    return;
                }
                repository.byOwner(current.owner()).ifPresent(updated -> open(player, updated));
            }, null));
            return;
        }

        Holder holder = new Holder(current.owner());
        holder.inventory = Bukkit.createInventory(holder, SIZE, LEGACY.deserialize(messages.legacy("island-upgrades-title")));
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta fillerMeta = filler.getItemMeta();
        fillerMeta.displayName(Component.text(" "));
        filler.setItemMeta(fillerMeta);
        for (int slot = 0; slot < SIZE; slot++) {
            holder.inventory.setItem(slot, filler);
        }

        setUpgradeItem(holder.inventory, current, Type.RADIUS, 11, Material.BARRIER);
        setUpgradeItem(holder.inventory, current, Type.MEMBERS, 13, Material.OAK_DOOR);
        setUpgradeItem(holder.inventory, current, Type.HOPPERS, 15, Material.HOPPER);
        player.openInventory(holder.inventory);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof Holder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)
                || event.getRawSlot() < 0
                || event.getRawSlot() >= event.getView().getTopInventory().getSize()) {
            return;
        }
        Type type = typeAt(event.getRawSlot());
        if (type == null) {
            return;
        }
        IslandData island = repository.byOwner(holder.islandOwner).orElse(null);
        if (island == null) {
            player.closeInventory();
            messages.send(player, "island-not-created");
            return;
        }
        upgrades.purchase(player, island, type);
        if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Holder) {
            open(player, repository.byOwner(holder.islandOwner).orElse(island));
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof Holder) {
            event.setCancelled(true);
        }
    }

    private void setUpgradeItem(Inventory inventory, IslandData island, Type type, int slot, Material material) {
        Info info = upgrades.info(island, type);
        String key = type.name().toLowerCase(Locale.ROOT);
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(LEGACY.deserialize(messages.legacy("island-upgrade-name-" + key)
                .replace("%level%", Integer.toString(info.level()))
                .replace("%max%", Integer.toString(info.maxLevel()))));

        List<String> lore = new ArrayList<>();
        lore.add(messages.legacy("island-upgrade-current")
                .replace("%value%", formatLimit(type, info.currentLimit())));
        if (info.maxed()) {
            lore.add(messages.legacy("island-upgrade-max-lore"));
        } else {
            lore.add(messages.legacy("island-upgrade-next")
                    .replace("%value%", formatLimit(type, info.nextLimit())));
            lore.add(messages.legacy("island-upgrade-cost")
                    .replace("%mineral%", info.mineralCost().stripTrailingZeros().toPlainString())
                    .replace("%vegetal%", info.vegetalCost().stripTrailingZeros().toPlainString()));
            lore.add(messages.legacy("island-upgrade-click"));
        }
        meta.lore(lore.stream().map(LEGACY::deserialize).toList());
        item.setItemMeta(meta);
        inventory.setItem(slot, item);
    }

    private String formatLimit(Type type, double value) {
        String formatted = value == Math.rint(value)
                ? Long.toString((long) value)
                : java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
        return switch (type) {
            case RADIUS -> messages.legacy("island-upgrade-radius-value")
                    .replace("%radius%", formatted)
                    .replace("%diameter%", formatNumber(value * 2));
            case MEMBERS -> messages.legacy("island-upgrade-members-value").replace("%value%", formatted);
            case HOPPERS -> messages.legacy("island-upgrade-hoppers-value").replace("%value%", formatted);
        };
    }

    private String formatNumber(double value) {
        return value == Math.rint(value)
                ? Long.toString((long) value)
                : java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private Type typeAt(int slot) {
        return switch (slot) {
            case 11 -> Type.RADIUS;
            case 13 -> Type.MEMBERS;
            case 15 -> Type.HOPPERS;
            default -> null;
        };
    }
}
