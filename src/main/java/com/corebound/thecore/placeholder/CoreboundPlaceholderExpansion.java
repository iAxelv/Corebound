package com.corebound.thecore.placeholder;

import com.corebound.thecore.TheCorePlugin;
import com.corebound.thecore.economy.EconomyFormat;
import com.corebound.thecore.economy.EconomyService;
import com.corebound.thecore.incremental.BatteryService;
import com.corebound.thecore.incremental.CoreRepository;
import com.corebound.thecore.incremental.EssenceService;
import com.corebound.thecore.island.IslandData;
import com.corebound.thecore.island.IslandRepository;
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

    public CoreboundPlaceholderExpansion(
            TheCorePlugin plugin,
            IslandRepository islands,
            CoreRepository cores,
            BatteryService batteries,
            EssenceService essences,
            EconomyService economy) {
        this.plugin = plugin;
        this.islands = islands;
        this.cores = cores;
        this.batteries = batteries;
        this.essences = essences;
        this.economy = economy;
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
        if (player == null) {
            return "";
        }
        Optional<IslandData> island = islands.forPlayer(player.getUniqueId());
        return switch (PlaceholderParameter.normalize(params)) {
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
            case "mineral_essence" -> essences.balance(player.getUniqueId())
                    .mineral()
                    .stripTrailingZeros()
                    .toPlainString();
            case "vegetal_essence" -> essences.balance(player.getUniqueId())
                    .vegetal()
                    .stripTrailingZeros()
                    .toPlainString();
            case "hostile_essence" -> essences.balance(player.getUniqueId())
                    .hostile()
                    .stripTrailingZeros()
                    .toPlainString();
            case "arboreal_essence" -> essences.balance(player.getUniqueId())
                    .arboreal()
                    .stripTrailingZeros()
                    .toPlainString();
            case "balance" -> EconomyFormat.format(economyBalance(player));
            case "balance_compact" -> EconomyFormat.compact(economyBalance(player));
            case "core_hits" -> island
                    .map(data -> Long.toString(cores.topHits(data.index())))
                    .orElse("0");
            default -> null;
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
