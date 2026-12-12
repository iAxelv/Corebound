package com.corebound.thecore.gui;

import com.corebound.thecore.clan.ClanData;
import com.corebound.thecore.clan.ClanRank;
import com.corebound.thecore.clan.ClanService;
import com.corebound.thecore.message.Messages;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Item GUIs for {@code /clan info} and {@code /clan members}, plus the /is-style
 * confirmation dialog used by {@code /clan delete}.
 */
public final class ClanMenuManager implements Listener {
    private enum MenuType {
        INFO,
        MEMBERS
    }

    private static final DateTimeFormatter JOIN_DATE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT).withZone(ZoneId.systemDefault());
    private static final int MEMBER_SLOTS = 45;

    private final JavaPlugin plugin;
    private final ClanService clanService;
    private final Messages messages;

    private static final class MenuHolder implements InventoryHolder {
        private final MenuType type;
        private final UUID clanId;
        private final int page;
        private Inventory inventory;

        private MenuHolder(MenuType type, UUID clanId, int page) {
            this.type = type;
            this.clanId = clanId;
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public ClanMenuManager(JavaPlugin plugin, ClanService clanService, Messages messages) {
        this.plugin = plugin;
        this.clanService = clanService;
        this.messages = messages;
    }

    public void reload() {
        // Clan menus are built from localized message keys; nothing else to cache.
    }

    public void openInfo(Player player, ClanData clan) {
        MenuHolder holder = new MenuHolder(MenuType.INFO, clan.id(), 0);
        holder.inventory = Bukkit.createInventory(holder, 27,
                messages.parseComponent(messages.formatText("clan-info-title", Map.of("clan", clan.name()))));
        holder.inventory.setItem(4, item(Material.NAME_TAG,
                messages.formatText("clan-info-item-name", Map.of(
                        "tag", clan.tag().isEmpty() ? "" : clan.tag() + " ",
                        "clan", clan.name())),
                List.of(
                        messages.formatText("clan-info-leader", Map.of(
                                "leader", clanService.playerName(clan.leader()))),
                        messages.formatText("clan-info-pvp", Map.of(
                                "status", messages.text(clan.pvp() ? "clan-info-enabled" : "clan-info-disabled"))))));
        holder.inventory.setItem(10, item(Material.EXPERIENCE_BOTTLE,
                messages.formatText("clan-info-level-name", Map.of()),
                List.of(messages.formatText("clan-info-level", Map.of(
                        "level", Integer.toString(clan.level()),
                        "max", Integer.toString(clanService.levels().maxLevel()))))));
        holder.inventory.setItem(12, item(Material.PLAYER_HEAD,
                messages.formatText("clan-info-members-name", Map.of()),
                List.of(messages.formatText("clan-info-members", Map.of(
                        "members", Integer.toString(clan.memberCount()),
                        "max", Integer.toString(clanService.maxMembers(clan)))))));
        holder.inventory.setItem(14, item(Material.NETHER_STAR,
                messages.formatText("clan-info-points-name", Map.of()),
                List.of(clanService.isMaxLevel(clan)
                        ? messages.formatText("clan-info-points-max", Map.of(
                                "points", Integer.toString(clan.points())))
                        : messages.formatText("clan-info-points", Map.of(
                                "points", Integer.toString(clan.points()),
                                "required", Integer.toString(clanService.requiredPoints(clan)))))));
        holder.inventory.setItem(16, item(Material.ENDER_EYE,
                messages.formatText("clan-info-alliances-name", Map.of()),
                allianceLore(clan)));
        player.openInventory(holder.inventory);
    }

    private List<String> allianceLore(ClanData clan) {
        List<String> names = clanService.allianceNames(clan);
        List<String> lore = new ArrayList<>();
        lore.add(messages.formatText("clan-info-alliances", Map.of(
                "count", Integer.toString(names.size()))));
        for (String name : names) {
            lore.add(messages.formatText("clan-info-alliance-entry", Map.of("clan", name)));
        }
        return lore;
    }

    public void openMembers(Player player, ClanData clan, int page) {
        List<MemberEntry> entries = new ArrayList<>();
        entries.add(new MemberEntry(clan.leader(), clan.createdAt(), ClanRank.LEADER));
        clan.members().forEach((id, joinedAt) ->
                entries.add(new MemberEntry(id, joinedAt, clan.rank(id))));
        entries.sort(Comparator.comparingInt((MemberEntry entry) -> entry.rank().level()).reversed()
                .thenComparingLong(MemberEntry::joinedAt));
        int pageSize = MEMBER_SLOTS;
        int lastPage = Math.max(0, (entries.size() - 1) / pageSize);
        int safePage = Math.min(Math.max(page, 0), lastPage);
        MenuHolder holder = new MenuHolder(MenuType.MEMBERS, clan.id(), safePage);
        holder.inventory = Bukkit.createInventory(holder, 54,
                messages.parseComponent(messages.formatText("clan-members-title", Map.of("clan", clan.name()))));
        int start = safePage * pageSize;
        for (int index = 0; index < pageSize && start + index < entries.size(); index++) {
            MemberEntry entry = entries.get(start + index);
            OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(entry.playerId());
            String name = offlinePlayer.getName() == null
                    ? entry.playerId().toString() : offlinePlayer.getName();
            String joined = entry.joinedAt() <= 0
                    ? messages.text("clan-members-unknown-time")
                    : JOIN_DATE.format(Instant.ofEpochMilli(entry.joinedAt()));
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            Player online = Bukkit.getPlayer(entry.playerId());
            if (online != null) {
                meta.setPlayerProfile(online.getPlayerProfile());
            }
            meta.displayName(messages.parseComponent(
                    messages.formatText("clan-members-name", Map.of("player", name))));
            meta.lore(List.of(
                    messages.parseComponent(messages.formatText("clan-members-rank", Map.of(
                            "rank", messages.legacy(entry.rank().messageKey())))),
                    messages.parseComponent(messages.formatText("clan-members-joined", Map.of("date", joined)))));
            head.setItemMeta(meta);
            holder.inventory.setItem(index, head);
        }
        if (safePage > 0) {
            holder.inventory.setItem(45, item(Material.ARROW,
                    messages.formatText("clan-members-previous", Map.of()), List.of()));
        } else {
            holder.inventory.setItem(45, item(Material.GRAY_STAINED_GLASS_PANE,
                    messages.formatText("clan-members-previous-disabled", Map.of()), List.of()));
        }
        if (safePage < lastPage) {
            holder.inventory.setItem(53, item(Material.ARROW,
                    messages.formatText("clan-members-next", Map.of()), List.of()));
        } else {
            holder.inventory.setItem(53, item(Material.GRAY_STAINED_GLASS_PANE,
                    messages.formatText("clan-members-next-disabled", Map.of()), List.of()));
        }
        player.openInventory(holder.inventory);
    }

    public void openDeleteConfirmation(Player player, ClanData clan) {
        if (!clan.leader().equals(player.getUniqueId())) {
            messages.send(player, "clan-leader-only");
            return;
        }
        ActionButton yesButton = ActionButton.builder(messageComponent("clan-delete-yes"))
                .action(DialogAction.customClick(
                        (response, audience) -> {
                            if (audience instanceof Player clicker) {
                                confirmDelete(clicker, clan.id());
                            }
                        },
                        ClickCallback.Options.builder()
                                .uses(1)
                                .lifetime(Duration.ofMinutes(5))
                                .build()))
                .build();
        ActionButton noButton = ActionButton.builder(messageComponent("clan-delete-no")).build();
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(messageComponent("clan-delete-title"))
                        .body(List.of(DialogBody.plainMessage(messageComponent("clan-delete-body"))))
                        .build())
                .type(DialogType.confirmation(yesButton, noButton)));
        player.showDialog(dialog);
        messages.send(player, "clan-delete-confirm-opened");
    }

    private void confirmDelete(Player player, UUID clanId) {
        ClanData clan = clanService.byId(clanId).orElse(null);
        if (clan == null) {
            messages.send(player, "clan-not-found");
            return;
        }
        if (!clan.leader().equals(player.getUniqueId())) {
            messages.send(player, "clan-leader-only");
            return;
        }
        player.getScheduler().run(plugin, task -> clanService.delete(clan), null);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof MenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getRawSlot() < 0
                || event.getRawSlot() >= event.getView().getTopInventory().getSize()) {
            return;
        }
        ClanData clan = clanService.byId(holder.clanId).orElse(null);
        if (clan == null) {
            player.closeInventory();
            return;
        }
        if (holder.type == MenuType.MEMBERS) {
            if (event.getRawSlot() == 45 && holder.page > 0) {
                openMembers(player, clan, holder.page - 1);
            } else if (event.getRawSlot() == 53) {
                openMembers(player, clan, holder.page + 1);
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof MenuHolder) {
            event.setCancelled(true);
        }
    }

    private ItemStack item(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(messages.parseComponent(name));
        meta.lore(lore.stream().map(messages::parseComponent).toList());
        item.setItemMeta(meta);
        return item;
    }

    private Component messageComponent(String key) {
        return messages.component(key);
    }

    private record MemberEntry(UUID playerId, long joinedAt, ClanRank rank) {
    }
}
