package com.corebound.thecore.economy;

import com.corebound.thecore.config.ConfigFiles;
import com.corebound.thecore.message.Messages;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Pays configured small rewards through the registered currency-account API. */
public final class EconomyRewardService implements Listener {
    private final JavaPlugin plugin;
    private final Messages messages;
    private final File configFile;
    private final MiningPlacementStore miningPlacements;
    private final NamespacedKey mobDeathRewardedKey;
    private final AtomicBoolean missingAccountWarningLogged = new AtomicBoolean();
    private Map<RewardActivity, EconomyRewardMath.RewardRange> rewards = Map.of();

    public EconomyRewardService(JavaPlugin plugin, Messages messages, File configFile, File miningPlacementsFile) {
        this.plugin = plugin;
        this.messages = messages;
        this.configFile = configFile;
        miningPlacements = new MiningPlacementStore(miningPlacementsFile);
        mobDeathRewardedKey = new NamespacedKey(plugin, "mob_death_rewarded");
        reload();
    }

    public void reload() {
        InputStream defaultsStream = plugin.getResource("economy/rewards.yml");
        if (defaultsStream == null) {
            throw new IllegalArgumentException("Bundled economy/rewards.yml is missing.");
        }
        YamlConfiguration loaded = ConfigFiles.load(configFile);
        try (InputStreamReader reader = new InputStreamReader(defaultsStream, StandardCharsets.UTF_8)) {
            loaded.setDefaults(YamlConfiguration.loadConfiguration(reader));
            loaded.options().copyDefaults(true);
            loaded.save(configFile);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Could not load economy/rewards.yml defaults.", exception);
        }

        EnumMap<RewardActivity, EconomyRewardMath.RewardRange> candidate = new EnumMap<>(RewardActivity.class);
        for (RewardActivity activity : RewardActivity.values()) {
            String path = "rewards." + activity.path();
            ConfigurationSection section = loaded.getConfigurationSection(path);
            if (section == null) {
                throw new IllegalArgumentException("economy/rewards.yml is missing " + path + ".");
            }
            try {
                candidate.put(activity, new EconomyRewardMath.RewardRange(
                        section.getDouble("chance-percent", Double.NaN),
                        decimal(section, "minimum"),
                        decimal(section, "maximum")));
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException("Invalid economy/rewards.yml section " + path + ".", exception);
            }
        }
        rewards = Map.copyOf(candidate);
    }

    public void tryReward(RewardActivity activity, Player player) {
        EconomyRewardMath.RewardRange range = rewards.get(activity);
        if (range == null || !EconomyRewardMath.shouldReward(
                ThreadLocalRandom.current().nextDouble(100), range.chancePercent())) {
            return;
        }
        CurrencyAccount account = Bukkit.getServicesManager().load(CurrencyAccount.class);
        if (account == null) {
            if (missingAccountWarningLogged.compareAndSet(false, true)) {
                plugin.getLogger().warning(
                        "A reward was triggered but no CurrencyAccount service is registered; economy rewards are skipped.");
            }
            return;
        }
        BigDecimal amount = EconomyRewardMath.randomAmount(range);
        try {
            if (account.deposit(player.getUniqueId(), amount, activity.transactionType())) {
                messages.send(player, "economy-reward", Map.of(
                        "amount", formatAmount(amount),
                        "activity", messages.text("economy-activity." + activity.path())));
            }
        } catch (IOException | RuntimeException exception) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not deposit " + activity.path() + " reward for " + player.getUniqueId() + ".", exception);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRewardBlockPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (!EconomyRewardMath.isOreBlock(block.getType()) && !EconomyRewardMath.isLogBlock(block.getType())) {
            return;
        }
        try {
            miningPlacements.mark(block);
        } catch (IOException exception) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not persist player-placed reward block at " + describe(block) + ".", exception);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRewardBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (EconomyRewardMath.isOreBlock(block.getType())) {
            boolean playerPlaced = removePlacement(block);
            if (EconomyRewardMath.isRewardEligibleMiningBlock(block.getType(), playerPlaced)) {
                tryReward(RewardActivity.MINING, event.getPlayer());
            }
        } else if (EconomyRewardMath.isLogBlock(block.getType())) {
            onTreeLogBreak(block, event.getPlayer());
        }
    }

    /** Handles the origin log, whose synthetic lumberjack break event is intentionally cancelled. */
    public void onTreeLogBreak(Block block, Player player) {
        boolean playerPlaced = removePlacement(block);
        if (EconomyRewardMath.isRewardEligibleLogBlock(block.getType(), playerPlaced)) {
            tryReward(RewardActivity.LOGGING, player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMobDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        Player killer = entity.getKiller();
        boolean eligible = EconomyRewardMath.isEligibleMobKill(
                killer != null, entity instanceof Player, entity.getEntitySpawnReason());
        boolean alreadyRewarded = entity.getPersistentDataContainer()
                .has(mobDeathRewardedKey, PersistentDataType.BYTE);
        if (!EconomyRewardMath.shouldClaimMobKillReward(eligible, alreadyRewarded)) {
            return;
        }
        entity.getPersistentDataContainer().set(mobDeathRewardedKey, PersistentDataType.BYTE, (byte) 1);
        tryReward(RewardActivity.MOB_KILL, killer);
    }

    private boolean removePlacement(Block block) {
        boolean playerPlaced = miningPlacements.contains(block);
        try {
            miningPlacements.remove(block);
        } catch (IOException exception) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not update reward placement data at " + describe(block) + ".", exception);
        }
        return playerPlaced;
    }

    private BigDecimal decimal(ConfigurationSection section, String key) {
        Object raw = section.get(key);
        if (raw instanceof Number number) {
            return BigDecimal.valueOf(number.doubleValue());
        }
        if (raw instanceof String text) {
            return new BigDecimal(text);
        }
        throw new IllegalArgumentException("Missing numeric amount '" + key + "'.");
    }

    private String formatAmount(BigDecimal amount) {
        return EconomyFormat.format(amount);
    }

    private String describe(Block block) {
        return block.getWorld().getName() + "," + block.getX() + "," + block.getY() + "," + block.getZ();
    }
}
