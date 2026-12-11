package com.corebound.thecore.island;

import com.corebound.thecore.TheCorePlugin;
import com.corebound.thecore.incremental.EssenceService;
import com.corebound.thecore.message.Messages;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;

public final class IslandUpgradeService {
    public enum Type {
        RADIUS,
        MEMBERS,
        HOPPERS
    }

    public record Info(
            int level,
            int maxLevel,
            double currentLimit,
            double nextLimit,
            BigDecimal mineralCost,
            BigDecimal vegetalCost,
            BigDecimal hostileCost,
            BigDecimal arborealCost) {
        public boolean maxed() {
            return level >= maxLevel;
        }
    }

    private record Settings(
            int maxLevel,
            int increasePerLevel,
            int baseCapacity,
            BigDecimal mineralBaseCost,
            BigDecimal vegetalBaseCost,
            BigDecimal hostileBaseCost,
            BigDecimal arborealBaseCost,
            BigDecimal costMultiplier) {
    }

    private final TheCorePlugin plugin;
    private final IslandRepository repository;
    private final IslandService islandService;
    private final EssenceService essenceService;
    private final Messages messages;
    private final Map<UUID, CompletableFuture<Boolean>> hopperScans = new ConcurrentHashMap<>();
    private Settings radiusSettings;
    private Settings memberSettings;
    private Settings hopperSettings;

    public IslandUpgradeService(
            TheCorePlugin plugin,
            IslandRepository repository,
            IslandService islandService,
            EssenceService essenceService,
            Messages messages) {
        this.plugin = plugin;
        this.repository = repository;
        this.islandService = islandService;
        this.essenceService = essenceService;
        this.messages = messages;
        reloadConfiguration();
    }

    public void reloadConfiguration() {
        radiusSettings = readSettings("island-upgrades.radius", 0);
        memberSettings = readSettings("island-upgrades.members", 2);
        hopperSettings = readSettings("island-upgrades.hoppers", 32);
    }

    public Info info(IslandData island, Type type) {
        Settings settings = settings(type);
        int level = level(island.upgrades(), type);
        double currentLimit = currentLimit(island, type);
        double nextLimit = currentLimit + settings.increasePerLevel();
        boolean maxed = level >= settings.maxLevel();
        if (maxed) {
            return new Info(level, settings.maxLevel(), currentLimit, currentLimit,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }

        var required = IslandUpgradeCostPlan.forNextLevel(level + 1);
        return new Info(
                level,
                settings.maxLevel(),
                currentLimit,
                nextLimit,
                plannedCost(required, IslandUpgradeCostPlan.Essence.MINERAL,
                        settings.mineralBaseCost(), settings, level),
                plannedCost(required, IslandUpgradeCostPlan.Essence.VEGETAL,
                        settings.vegetalBaseCost(), settings, level),
                plannedCost(required, IslandUpgradeCostPlan.Essence.HOSTILE,
                        settings.hostileBaseCost(), settings, level),
                plannedCost(required, IslandUpgradeCostPlan.Essence.ARBOREAL,
                        settings.arborealBaseCost(), settings, level));
    }

    public int hopperCapacity(IslandData island) {
        return (int) currentLimit(island, Type.HOPPERS);
    }

    public void ensureHopperCount(IslandData island, Consumer<Boolean> completion) {
        if (island.upgrades().hopperCountInitialized()) {
            completion.accept(true);
            return;
        }
        CompletableFuture<Boolean> created = new CompletableFuture<>();
        CompletableFuture<Boolean> existing = hopperScans.putIfAbsent(island.owner(), created);
        CompletableFuture<Boolean> scan;
        if (existing == null) {
            scan = created;
            startHopperScan(island, created);
        } else {
            scan = existing;
        }
        scan.whenComplete((successful, exception) ->
                completion.accept(exception == null && Boolean.TRUE.equals(successful)));
    }

    public boolean purchase(Player player, IslandData island, Type type) {
        Object lock = repository.mutationLock(island.owner());
        synchronized (lock) {
            IslandData current = repository.byOwner(island.owner()).orElse(null);
            if (current == null) {
                player.closeInventory();
                messages.send(player, "island-not-created");
                return false;
            }
            if (!current.hasPermission(player.getUniqueId(), IslandPermission.MANAGE_UPGRADES)) {
                player.closeInventory();
                messages.send(player, "island-permission-denied");
                return false;
            }

            Info info = info(current, type);
            if (info.maxed()) {
                messages.send(player, "island-upgrade-max-level");
                return false;
            }
            try {
                if (!essenceService.spend(player.getUniqueId(), info.mineralCost(), info.vegetalCost(),
                        info.hostileCost(), info.arborealCost())) {
                    messages.send(player, "island-upgrade-insufficient", Map.of(
                            "costs", formatCosts(info)));
                    return false;
                }
            } catch (IOException exception) {
                plugin.getLogger().log(Level.SEVERE,
                        "Could not withdraw essence for an island upgrade by " + player.getUniqueId() + ".", exception);
                messages.send(player, "island-upgrade-save-failed");
                return false;
            }

            IslandData updated = current.withUpgrades(increment(current.upgrades(), type));
            try {
                repository.replace(updated);
                repository.flush();
            } catch (IOException exception) {
                rollbackPurchase(player, current, info, exception);
                return false;
            }

            if (type == Type.RADIUS) {
                islandService.refreshIslandBorder(updated);
            }
            messages.send(player, "island-upgrade-purchased-"
                    + type.name().toLowerCase(Locale.ROOT),
                    Map.of("level", Integer.toString(info.level() + 1)));
            player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.3f);
            return true;
        }
    }

    public boolean reserveHopper(Player player, IslandData island) {
        Object lock = repository.mutationLock(island.owner());
        synchronized (lock) {
            IslandData current = repository.byOwner(island.owner()).orElse(null);
            if (current == null) {
                return false;
            }
            if (!current.upgrades().hopperCountInitialized()) {
                ensureHopperCount(current, successful -> {
                    if (!successful) {
                        plugin.getLogger().warning(
                                "Could not initialize the hopper count on island '" + current.name() + "'.");
                    }
                });
                messages.send(player, "island-hopper-counting");
                return false;
            }
            int capacity = hopperCapacity(current);
            if (current.upgrades().placedHoppers() >= capacity) {
                messages.send(player, "island-hopper-limit-reached", Map.of(
                        "placed", Integer.toString(current.upgrades().placedHoppers()),
                        "capacity", Integer.toString(capacity)));
                return false;
            }
            try {
                IslandUpgrades upgrades = current.upgrades()
                        .withPlacedHoppers(current.upgrades().placedHoppers() + 1);
                repository.replace(current.withUpgrades(upgrades));
                return true;
            } catch (IOException exception) {
                plugin.getLogger().log(Level.SEVERE,
                        "Could not record a hopper placement on island '" + current.name() + "'.", exception);
                messages.send(player, "data-save-failed");
                return false;
            }
        }
    }

    public void cancelHopperReservation(UUID islandOwner) {
        changeHopperCount(islandOwner, -1);
    }

    public void recordHopperBreak(UUID islandOwner) {
        changeHopperCount(islandOwner, -1);
    }

    public void recordHopperBreaks(Map<UUID, Integer> removedByIsland) {
        removedByIsland.forEach((owner, count) -> changeHopperCount(owner, -count));
    }

    private void changeHopperCount(UUID islandOwner, int amount) {
        Object lock = repository.mutationLock(islandOwner);
        synchronized (lock) {
            IslandData current = repository.byOwner(islandOwner).orElse(null);
            if (current == null) {
                return;
            }
            if (!current.upgrades().hopperCountInitialized()) {
                return;
            }
            int count = Math.max(0, current.upgrades().placedHoppers() + amount);
            if (count == current.upgrades().placedHoppers()) {
                return;
            }
            try {
                repository.replace(current.withUpgrades(current.upgrades().withPlacedHoppers(count)));
            } catch (IOException exception) {
                plugin.getLogger().log(Level.SEVERE,
                        "Could not update the hopper count on island '" + current.name() + "'.", exception);
            }
        }
    }

    private void startHopperScan(IslandData island, CompletableFuture<Boolean> completion) {
        World world = islandService.islandWorld();
        double radius = islandService.islandRadius(island);
        int minChunkX = Math.floorDiv((int) Math.floor(island.centerX() - radius), 16);
        int maxChunkX = Math.floorDiv((int) Math.ceil(island.centerX() + radius), 16);
        int minChunkZ = Math.floorDiv((int) Math.floor(island.centerZ() - radius), 16);
        int maxChunkZ = Math.floorDiv((int) Math.ceil(island.centerZ() + radius), 16);
        List<Location> chunks = new ArrayList<>();
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                chunks.add(new Location(world, chunkX * 16.0 + 8.0, world.getMinHeight(),
                        chunkZ * 16.0 + 8.0));
            }
        }
        AtomicInteger remaining = new AtomicInteger(chunks.size());
        AtomicInteger hopperCount = new AtomicInteger();
        AtomicBoolean successful = new AtomicBoolean(true);
        if (chunks.isEmpty()) {
            finishHopperScan(island, 0, true, completion);
            return;
        }
        for (Location location : chunks) {
            try {
                plugin.getServer().getRegionScheduler().run(plugin, location, task -> {
                    try {
                        for (BlockState block : world.getChunkAt(location).getTileEntities()) {
                            if (block.getType() == Material.HOPPER
                                    && Math.abs(block.getX() - island.centerX()) <= radius
                                    && Math.abs(block.getZ() - island.centerZ()) <= radius) {
                                hopperCount.incrementAndGet();
                            }
                        }
                    } catch (RuntimeException exception) {
                        successful.set(false);
                        plugin.getLogger().log(Level.SEVERE,
                                "Could not scan hoppers in chunk "
                                        + Math.floorDiv(location.getBlockX(), 16) + ","
                                        + Math.floorDiv(location.getBlockZ(), 16)
                                        + " for island '" + island.name() + "'.",
                                exception);
                    }
                    finishHopperScanChunk(island, hopperCount, successful, remaining, completion);
                });
            } catch (RuntimeException exception) {
                successful.set(false);
                plugin.getLogger().log(Level.SEVERE,
                        "Could not schedule a hopper scan for island '" + island.name() + "'.", exception);
                finishHopperScanChunk(island, hopperCount, successful, remaining, completion);
            }
        }
    }

    private void finishHopperScanChunk(
            IslandData island,
            AtomicInteger hopperCount,
            AtomicBoolean successful,
            AtomicInteger remaining,
            CompletableFuture<Boolean> completion) {
        if (remaining.decrementAndGet() != 0) {
            return;
        }
        finishHopperScan(island, hopperCount.get(), successful.get(), completion);
    }

    private void finishHopperScan(
            IslandData island, int hopperCount, boolean successful, CompletableFuture<Boolean> completion) {
        try {
            plugin.getServer().getGlobalRegionScheduler().run(plugin, task -> {
                boolean saved = successful;
                if (saved) {
                    Object lock = repository.mutationLock(island.owner());
                    synchronized (lock) {
                        IslandData current = repository.byOwner(island.owner()).orElse(null);
                        if (current == null) {
                            saved = false;
                        } else if (!current.upgrades().hopperCountInitialized()) {
                            try {
                                repository.replace(current.withUpgrades(
                                        current.upgrades().withInitializedHopperCount(hopperCount)));
                            } catch (IOException | RuntimeException exception) {
                                saved = false;
                                plugin.getLogger().log(Level.SEVERE,
                                        "Could not save the scanned hopper count for island '"
                                                + current.name() + "'.",
                                        exception);
                            }
                        }
                    }
                }
                hopperScans.remove(island.owner(), completion);
                completion.complete(saved);
            });
        } catch (RuntimeException exception) {
            plugin.getLogger().log(Level.SEVERE,
                    "Could not finalize the hopper scan for island '" + island.name() + "'.", exception);
            hopperScans.remove(island.owner(), completion);
            completion.complete(false);
        }
    }

    private void rollbackPurchase(Player player, IslandData original, Info info, IOException exception) {
        plugin.getLogger().log(Level.SEVERE,
                "Could not persist an island upgrade for '" + original.name() + "'.", exception);
        try {
            repository.replace(original);
            repository.flush();
        } catch (IOException rollbackException) {
            exception.addSuppressed(rollbackException);
            plugin.getLogger().log(Level.SEVERE,
                    "Could not roll back island upgrade data for '" + original.name() + "'.", rollbackException);
        }
        try {
            essenceService.deposit(player.getUniqueId(), info.mineralCost(), info.vegetalCost(),
                    info.hostileCost(), info.arborealCost());
        } catch (IOException refundException) {
            exception.addSuppressed(refundException);
            plugin.getLogger().log(Level.SEVERE,
                    "Could not refund essence after an island upgrade failed for " + player.getUniqueId() + ".",
                    refundException);
        }
        messages.send(player, "island-upgrade-save-failed");
    }

    private Settings readSettings(String path, int defaultCapacity) {
        int maxLevel = plugin.getConfig().getInt(path + ".max-level", 5);
        int increase = plugin.getConfig().getInt(path + ".increase-per-level", 1);
        int baseCapacity = plugin.getConfig().getInt(path + ".base-capacity", defaultCapacity);
        BigDecimal mineralCost = decimal(path + ".mineral-base-cost");
        BigDecimal vegetalCost = decimal(path + ".vegetal-base-cost");
        BigDecimal hostileCost = decimal(path + ".hostile-base-cost", vegetalCost);
        BigDecimal arborealCost = decimal(path + ".arboreal-base-cost", vegetalCost);
        BigDecimal multiplier = decimal(path + ".cost-multiplier");
        if (maxLevel < 0 || increase < 1 || baseCapacity < 0
                || mineralCost.signum() <= 0 || vegetalCost.signum() <= 0
                || hostileCost.signum() <= 0 || arborealCost.signum() <= 0
                || multiplier.compareTo(BigDecimal.ONE) < 0) {
            throw new IllegalArgumentException("Invalid island upgrade settings at " + path + ".");
        }
        return new Settings(maxLevel, increase, baseCapacity, mineralCost, vegetalCost,
                hostileCost, arborealCost, multiplier);
    }

    private BigDecimal decimal(String path) {
        try {
            String value = plugin.getConfig().getString(path);
            return new BigDecimal(value == null ? "" : value);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("config.yml " + path + " must be a decimal number.", exception);
        }
    }

    private BigDecimal decimal(String path, BigDecimal defaultValue) {
        String value = plugin.getConfig().getString(path);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("config.yml " + path + " must be a decimal number.", exception);
        }
    }

    private Settings settings(Type type) {
        return switch (type) {
            case RADIUS -> radiusSettings;
            case MEMBERS -> memberSettings;
            case HOPPERS -> hopperSettings;
        };
    }

    private int level(IslandUpgrades upgrades, Type type) {
        return switch (type) {
            case RADIUS -> upgrades.radiusLevel();
            case MEMBERS -> upgrades.memberCapacityLevel();
            case HOPPERS -> upgrades.hopperCapacityLevel();
        };
    }

    private double currentLimit(IslandData island, Type type) {
        Settings settings = settings(type);
        return switch (type) {
            case RADIUS -> islandService.islandRadius(island);
            case MEMBERS -> settings.baseCapacity()
                    + island.upgrades().memberCapacityLevel() * settings.increasePerLevel();
            case HOPPERS -> settings.baseCapacity()
                    + island.upgrades().hopperCapacityLevel() * settings.increasePerLevel();
        };
    }

    private BigDecimal cost(BigDecimal base, BigDecimal multiplier, int currentLevel) {
        return base.multiply(multiplier.pow(currentLevel)).setScale(2, RoundingMode.CEILING);
    }

    private BigDecimal plannedCost(
            Set<IslandUpgradeCostPlan.Essence> required,
            IslandUpgradeCostPlan.Essence essence,
            BigDecimal base,
            Settings settings,
            int currentLevel) {
        return required.contains(essence) ? cost(base, settings.costMultiplier(), currentLevel) : BigDecimal.ZERO;
    }

    public String formatCosts(Info info) {
        List<String> costs = new ArrayList<>();
        appendCost(costs, info.mineralCost(), "essence.mineral-name");
        appendCost(costs, info.vegetalCost(), "essence.vegetal-name");
        appendCost(costs, info.hostileCost(), "essence.hostile-name");
        appendCost(costs, info.arborealCost(), "essence.arboreal-name");
        return String.join(messages.legacy("island-upgrade-cost-separator"), costs);
    }

    private void appendCost(List<String> costs, BigDecimal amount, String essenceNameKey) {
        if (amount.signum() <= 0) {
            return;
        }
        costs.add(messages.legacy("island-upgrade-cost-part")
                .replace("%amount%", essenceService.format(amount))
                .replace("%essence%", messages.legacy(essenceNameKey)));
    }

    private IslandUpgrades increment(IslandUpgrades upgrades, Type type) {
        return switch (type) {
            case RADIUS -> upgrades.withRadiusLevel(upgrades.radiusLevel() + 1);
            case MEMBERS -> upgrades.withMemberCapacityLevel(upgrades.memberCapacityLevel() + 1);
            case HOPPERS -> upgrades.withHopperCapacityLevel(upgrades.hopperCapacityLevel() + 1);
        };
    }
}
