package com.corebound.thecore.placeholder;

import com.corebound.thecore.TheCorePlugin;
import com.corebound.thecore.clan.ClanData;
import com.corebound.thecore.clan.ClanService;
import com.corebound.thecore.economy.EconomyFormat;
import com.corebound.thecore.economy.EconomyService;
import com.corebound.thecore.format.DisplayNumberFormat;
import com.corebound.thecore.incremental.BatteryService;
import com.corebound.thecore.incremental.CoreRepository;
import com.corebound.thecore.incremental.EssenceService;
import com.corebound.thecore.island.IslandData;
import com.corebound.thecore.island.IslandRepository;
import com.corebound.thecore.message.Messages;
import java.util.List;
import java.util.Optional;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class CoreboundPlaceholderExpansion extends PlaceholderExpansion {
    private final TheCorePlugin plugin;
    private final IslandRepository islands;
    private final CoreRepository cores;
    private final BatteryService batteries;
    private final EssenceService essences;
    private final EconomyService economy;
    private final ClanService clans;
    private final Messages messages;

    public CoreboundPlaceholderExpansion(
            TheCorePlugin plugin,
            IslandRepository islands,
            CoreRepository cores,
            BatteryService batteries,
            EssenceService essences,
            EconomyService economy,
            ClanService clans,
            Messages messages) {
        this.plugin = plugin;
        this.islands = islands;
        this.cores = cores;
        this.batteries = batteries;
        this.essences = essences;
        this.economy = economy;
        this.clans = clans;
        this.messages = messages;
    }

    @Override
    @NotNull
    public String getAuthor() {
        return String.join(", ", plugin.getDescription().getAuthors());
    }

    @Override
    @NotNull
    public String getIdentifier() {
        return "thecore";
    }

    @Override
    @NotNull
    public String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    @Nullable
    public String onRequest(@Nullable OfflinePlayer player, @NotNull String params) {
        String parameter = PlaceholderParameter.normalize(params);
        if (parameter.startsWith("top_")) {
            return clanTop(parameter.substring(4));
        }
        if (player == null) {
            return "";
        }
        Optional<IslandData> island = islands.forPlayer(player.getUniqueId());
        Optional<ClanData> clan = clans.clanOf(player.getUniqueId());
        return switch (parameter) {
            case "clan_name" -> clan.map(ClanData::name)
                    .orElseGet(() -> messages.text("clan-placeholder-none"));
            case "clan_tag" -> clan.map(this::clanTag).orElse("");
            case "clan_points" -> clan.map(data -> clans.formatPoints(data.points())).orElse("0");
            case "clan_level" -> clan.map(data -> Integer.toString(data.level())).orElse("0");
            case "island_name" -> island.map(IslandData::name).orElse("");
            case "core_energy" -> island
                    .map(data -> cores.core(data.index()))
                    .map(core -> PlaceholderEnergyFormat.format(core.energy()))
                    .orElse("0");
            case "island_energy_collected" -> island
                    .map(data -> PlaceholderEnergyFormat.format(cores.generatedEnergy(data.index())))
                    .orElse("0");
            case "battery_energy" -> island
                    .map(data -> PlaceholderEnergyFormat.format(batteries.totalEnergy(data.index())))
                    .orElse("0");
            case "battery_capacity" -> island
                    .map(data -> PlaceholderEnergyFormat.format(batteries.totalCapacity(data.index())))
                    .orElse("0");
            case "mineral_essence" -> DisplayNumberFormat.format(
                    essences.balance(player.getUniqueId()).mineral());
            case "vegetal_essence" -> DisplayNumberFormat.format(
                    essences.balance(player.getUniqueId()).vegetal());
            case "hostile_essence" -> DisplayNumberFormat.format(
                    essences.balance(player.getUniqueId()).hostile());
            case "arboreal_essence" -> DisplayNumberFormat.format(
                    essences.balance(player.getUniqueId()).arboreal());
            case "balance" -> EconomyFormat.format(economyBalance(player));
            case "balance_compact" -> EconomyFormat.compact(economyBalance(player));
            case "core_hits" -> island
                    .map(data -> Long.toString(cores.topHits(data.index())))
                    .orElse("0");
            default -> null;
        };
    }

    private String clanTag(ClanData clan) {
        return clan.tag().isBlank() ? "" : clans.tagLegacy(clan);
    }

    /**
     * {@code top_<n>} renders the clan tag plus name; suffixes expose individual fields.
     * {@code top_<n>_leader} exists so hologram/NPC plugins can take the leader's skin.
     */
    private String clanTop(String key) {
        String[] parts = key.split("_", 2);
        int rank;
        try {
            rank = Integer.parseInt(parts[0]);
        } catch (NumberFormatException exception) {
            return "";
        }
        List<ClanData> top = clans.topByPoints(rank);
        if (rank < 1 || top.size() < rank) {
            return "";
        }
        ClanData clan = top.get(rank - 1);
        String field = parts.length > 1 ? parts[1] : "";
        return switch (field) {
            case "" -> clan.tag().isBlank()
                    ? clan.name()
                    : clanTag(clan) + " " + clan.name();
            case "name" -> clan.name();
            case "tag" -> clanTag(clan);
            case "points" -> clans.formatPoints(clan.points());
            case "members" -> Integer.toString(clan.memberCount());
            case "leader" -> clans.playerName(clan.leader());
            default -> "";
        };
    }

    private java.math.BigDecimal economyBalance(OfflinePlayer player) {
        try {
            return economy.balance(player.getUniqueId());
        } catch (java.io.IOException exception) {
            plugin.getLogger().warning("Could not load balance placeholder for " + player.getUniqueId() + ".");
            return java.math.BigDecimal.ZERO;
        }
    }
}
