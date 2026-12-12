package com.corebound.thecore.incremental;

import com.corebound.thecore.TheCorePlugin;
import com.corebound.thecore.config.ConfigFiles;
import com.corebound.thecore.economy.EconomyRewardService;
import com.corebound.thecore.economy.RewardActivity;
import com.corebound.thecore.island.IslandData;
import com.corebound.thecore.island.IslandService;
import com.corebound.thecore.message.Messages;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import java.time.Duration;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class CoreService {
    private final TheCorePlugin plugin;
    private final IslandService islandService;
    private final CoreRepository repository;
    private final Messages messages;
    private final File configFile;
    private YamlConfiguration config;
    private final NamespacedKey coreItemKey = new NamespacedKey("thecore", "core_item");
    private final NamespacedKey coreEntityKey;
    private final NamespacedKey islandIndexKey;
    private Material displayMaterial;
    private float displayScale;
    private float interactionWidth;
    private float interactionHeight;
    private double displayHeightOffset;
    private double textOffset;
    private int textLineWidth;
    private int rotationSpeedTicks;
    private long comboWindowMillis;
    private long minimumHitIntervalMillis;
    private double coreHitExhaustionChance;
    private float actionExhaustionCost;
    private Sound hitSound;
    private float hitSoundVolume;
    private boolean shepardSoundEnabled;
    private int shepardSoundSteps;
    private final Map<Long, Integer> shepardSteps = new ConcurrentHashMap<>();
    private final Map<Long, Integer> upgradeReadyLevels = new ConcurrentHashMap<>();
    private final Set<UUID> itemDeliveries = ConcurrentHashMap.newKeySet();
    private final Set<UUID> rotatingDisplays = ConcurrentHashMap.newKeySet();
    private final Map<UUID, DisplayAnimation> displayAnimations = new ConcurrentHashMap<>();
    private final Map<Long, io.papermc.paper.threadedregions.scheduler.ScheduledTask> hydroPulseTasks =
            new ConcurrentHashMap<>();
    private final Map<Long, HydroPulseState> hydroPulses = new ConcurrentHashMap<>();
    private final Map<Long, Map<UUID, BossBar>> hydroPulseBossBars = new ConcurrentHashMap<>();
    private final CoreMenu coreMenu;
    private final CoreUpgradesMenu coreUpgradesMenu;
    private final AstralTreeMenu astralTreeMenu;
    private PylonService pylonService;
    private CondenserService condenserService;
    private CropGeneratorService cropGeneratorService;
    private BatteryService batteryService;
    private EconomyRewardService economyRewards;

    private static final class DisplayAnimation {
        private float yaw;
        private float currentScale;
        private float targetScale;
        private int scaleTransitionTicks;

        private DisplayAnimation(float scale) {
            currentScale = scale;
            targetScale = scale;
        }
    }

    private static final class HydroPulseState {
        private volatile long hydroPulseUntil;
        private volatile long nextHydroPulseAllowedAt;
    }

    public CoreService(
            TheCorePlugin plugin,
            IslandService islandService,
            CoreRepository repository,
            Messages messages,
            File configFile) {
        this.plugin = plugin;
        this.islandService = islandService;
        this.repository = repository;
        this.messages = messages;
        this.configFile = configFile;
        YamlConfiguration initialConfig = loadConfiguration(true);
        CoreItem.create(initialConfig, messages, coreItemKey, 1);
        applyConfiguration(initialConfig);
        coreEntityKey = new NamespacedKey(plugin, "core_entity");
        islandIndexKey = new NamespacedKey(plugin, "core_island_index");
        coreMenu = new CoreMenu(
                plugin,
                messages,
                this,
                new File(plugin.getDataFolder(), "core/core_menu.yml"));
        coreUpgradesMenu = new CoreUpgradesMenu(
                plugin,
                messages,
                this,
                new File(plugin.getDataFolder(), "core/core_upgrades.yml"));
        astralTreeMenu = new AstralTreeMenu(
                plugin,
                messages,
                this,
                new File(plugin.getDataFolder(), "core/astral_tree.yml"));
    }

    public void attachEconomyRewards(EconomyRewardService economyRewards) {
        this.economyRewards = economyRewards;
    }

    public void reloadConfiguration() {
        YamlConfiguration loaded = loadConfiguration(false);
        CoreItem.create(loaded, messages, coreItemKey, 1);
        applyConfiguration(loaded);
        coreMenu.reload();
        coreUpgradesMenu.reload();
        astralTreeMenu.reload();
    }

    private YamlConfiguration loadConfiguration(boolean saveDefaults) {
        YamlConfiguration loaded = ConfigFiles.load(configFile);
        InputStream defaultsStream = plugin.getResource("core/core.yml");
        if (defaultsStream == null) {
            throw new IllegalArgumentException("Bundled core/core.yml is missing.");
        }
        try (InputStreamReader reader = new InputStreamReader(defaultsStream, StandardCharsets.UTF_8)) {
            loaded.setDefaults(YamlConfiguration.loadConfiguration(reader));
            if (saveDefaults) {
                loaded.options().copyDefaults(true);
                loaded.save(configFile);
            }
        } catch (IOException exception) {
            throw new IllegalArgumentException("Could not load core/core.yml defaults.", exception);
        }
        messages.localize(loaded);
        return loaded;
    }

    private void applyConfiguration(YamlConfiguration loaded) {
        Material loadedDisplayMaterial = configuredBlock(loaded, "display.material", "CRYING_OBSIDIAN");
        float loadedDisplayScale = positiveFloat(loaded, "display.scale", 1.3f);
        float loadedInteractionWidth = positiveFloat(loaded, "interaction.width", 1.3f);
        float loadedInteractionHeight = positiveFloat(loaded, "interaction.height", 1.3f);
        double loadedDisplayHeightOffset = loaded.getDouble("display.height-offset", 1.8);
        double loadedTextOffset = loaded.getDouble("text-display.offset-y", 1.1);
        int loadedTextLineWidth = loaded.getInt("text-display.line-width", 200);
        int loadedRotationSpeedTicks = loaded.getInt("display.rotation-speed-ticks", 20);
        long loadedComboWindowMillis = loaded.getLong("combo.window-ms", 3000L);
        long loadedMinimumHitIntervalMillis = loaded.getLong("combo.minimum-hit-interval-ms", 250L);
        double loadedCoreHitExhaustionChance = plugin.getConfig().getDouble("exhaustion.core-hit-chance", 0.20);
        double loadedActionExhaustionCost = plugin.getConfig().getDouble("exhaustion.cost", 0.5);
        if (!validProbability(loadedCoreHitExhaustionChance)
                || !Double.isFinite(loadedActionExhaustionCost) || loadedActionExhaustionCost < 0.0
                || loadedActionExhaustionCost > Float.MAX_VALUE) {
            throw new IllegalArgumentException(
                    "config.yml exhaustion.core-hit-chance must be between 0 and 1 and exhaustion.cost must be finite and non-negative.");
        }
        if (loadedTextLineWidth <= 0 || loadedRotationSpeedTicks <= 0 || loadedComboWindowMillis <= 0
                || loadedMinimumHitIntervalMillis <= 0) {
            throw new IllegalArgumentException(
                    "core.yml display rotation speed, combo timing, and text line width must be positive.");
        }
        String soundKey = loaded.getString("sound.key", "minecraft:block.note_block.pling");
        NamespacedKey parsedSoundKey = soundKey == null ? null : NamespacedKey.fromString(soundKey);
        Sound loadedHitSound = parsedSoundKey == null ? null : Registry.SOUNDS.get(parsedSoundKey);
        if (loadedHitSound == null) {
            throw new IllegalArgumentException("core.yml sound.key must be a valid registered sound.");
        }
        double configuredVolume = loaded.getDouble("sound.volume", 1.0);
        if (!Double.isFinite(configuredVolume) || configuredVolume < 0 || configuredVolume > Float.MAX_VALUE) {
            throw new IllegalArgumentException("core.yml sound.volume must be a non-negative finite number.");
        }
        boolean loadedShepardEnabled = loaded.getBoolean("sound.shepard.enabled", true);
        int loadedShepardSteps = loaded.getInt("sound.shepard.steps", 12);
        if (loadedShepardSteps < 2 || loadedShepardSteps > 64) {
            throw new IllegalArgumentException("core.yml sound.shepard.steps must be between 2 and 64.");
        }
        config = loaded;
        displayMaterial = loadedDisplayMaterial;
        displayScale = loadedDisplayScale;
        interactionWidth = loadedInteractionWidth;
        interactionHeight = loadedInteractionHeight;
        displayHeightOffset = loadedDisplayHeightOffset;
        textOffset = loadedTextOffset;
        textLineWidth = loadedTextLineWidth;
        rotationSpeedTicks = loadedRotationSpeedTicks;
        comboWindowMillis = loadedComboWindowMillis;
        minimumHitIntervalMillis = loadedMinimumHitIntervalMillis;
        coreHitExhaustionChance = loadedCoreHitExhaustionChance;
        actionExhaustionCost = (float) loadedActionExhaustionCost;
        hitSound = loadedHitSound;
        hitSoundVolume = (float) configuredVolume;
        shepardSoundEnabled = loadedShepardEnabled;
        shepardSoundSteps = loadedShepardSteps;
    }

    private boolean validProbability(double probability) {
        return Double.isFinite(probability) && probability >= 0.0 && probability <= 1.0;
    }

    public void onIslandCreated(IslandCreatedEvent event) {
        UUID owner = event.island().owner();
        repository.markItemPending(owner);
        deliverPendingItem(owner);
    }

    public void onPlayerJoin(Player player) {
        deliverPendingItem(player.getUniqueId());
    }

    private void deliverPendingItem(UUID playerId) {
        if (!repository.hasPendingItem(playerId) || !itemDeliveries.add(playerId)) {
            return;
        }
        Player player = plugin.getServer().getPlayer(playerId);
        if (player == null) {
            itemDeliveries.remove(playerId);
            return;
        }
        player.getScheduler().run(plugin, task -> {
            try {
                if (!player.isOnline() || !repository.hasPendingItem(playerId)) {
                    return;
                }
                if (containsCoreItem(player)) {
                    repository.clearPendingItem(playerId);
                    return;
                }
                ItemStack coreItem = CoreItem.create(config, messages, coreItemKey, 1);
                Map<Integer, ItemStack> overflow = player.getInventory().addItem(coreItem);
                for (ItemStack leftover : overflow.values()) {
                    Item dropped = player.getWorld().dropItemNaturally(player.getLocation(), leftover);
                    dropped.setPersistent(true);
                }
                repository.clearPendingItem(playerId);
            } catch (RuntimeException exception) {
                plugin.getLogger().log(Level.SEVERE,
                        "Could not deliver the core item to " + playerId + ".", exception);
                messages.send(player, "core-item-delivery-failed");
            } finally {
                itemDeliveries.remove(playerId);
            }
        }, () -> itemDeliveries.remove(playerId));
    }

    private boolean containsCoreItem(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (CoreItem.isCoreItem(item, coreItemKey)) {
                return true;
            }
        }
        return CoreItem.isCoreItem(player.getInventory().getItemInOffHand(), coreItemKey);
    }

    public boolean isCoreItem(ItemStack item) {
        return CoreItem.isCoreItem(item, coreItemKey);
    }

    public boolean isCoreEntity(org.bukkit.entity.Entity entity) {
        return entity.getPersistentDataContainer().has(coreEntityKey, PersistentDataType.BYTE);
    }

    public CoreMenu menuListener() {
        return coreMenu;
    }

    public CoreUpgradesMenu upgradesMenuListener() {
        return coreUpgradesMenu;
    }

    public void attachPylonService(PylonService pylonService) {
        this.pylonService = pylonService;
        coreMenu.attachPylonService(pylonService);
    }

    public void attachCondenserService(CondenserService condenserService) {
        this.condenserService = condenserService;
        coreMenu.attachCondenserService(condenserService);
    }

    public void attachCropGeneratorService(CropGeneratorService cropGeneratorService) {
        this.cropGeneratorService = cropGeneratorService;
        coreMenu.attachCropGeneratorService(cropGeneratorService);
    }

    public void attachBatteryService(BatteryService batteryService) {
        this.batteryService = batteryService;
        coreMenu.attachBatteryService(batteryService);
    }

    public void attachEssenceService(EssenceService essenceService) {
        coreMenu.attachEssenceService(essenceService);
    }

    public void openCoreMenu(Player player, org.bukkit.entity.Entity entity) {
        Long islandIndex = entity.getPersistentDataContainer().get(islandIndexKey, PersistentDataType.LONG);
        if (islandIndex == null) {
            return;
        }
        openCoreMenu(player, islandIndex);
    }

    public void openCoreMenu(Player player, long islandIndex) {
        CoreRecord core = coreForPlayer(player, islandIndex);
        if (core != null) {
            coreMenu.open(player, core);
        }
    }

    public void openCoreUpgrades(Player player, long islandIndex) {
        coreUpgradesMenu.open(player, islandIndex);
    }

    public void openAstralTree(Player player, long islandIndex) {
        CoreRecord core = coreForPlayer(player, islandIndex);
        if (core != null) {
            astralTreeMenu.open(player, core);
        }
    }

    public AstralTreeMenu astralTreeMenuListener() {
        return astralTreeMenu;
    }

    public boolean upgradeAstralSkill(Player player, long islandIndex, AstralSkill skill) {
        CoreRecord current = coreForPlayer(player, islandIndex);
        if (current == null) {
            return false;
        }
        IslandData island = islandService.islandAt(player.getLocation()).orElse(null);
        if (island == null || !island.owner().equals(player.getUniqueId())) {
            messages.send(player, "astral-tree-owner-only");
            return false;
        }
        int nextLevel = current.astralSkillLevel(skill) + 1;
        if (nextLevel > skill.maxLevel()) {
            messages.send(player, "astral-skill-max-level");
            return false;
        }
        int requiredFracture = skill.fractureRequirement(nextLevel);
        if (current.prestigeCount() < requiredFracture) {
            messages.send(player, "astral-skill-fracture-required", Map.of(
                    "required", Integer.toString(requiredFracture)));
            return false;
        }
        int cost = skill.fragmentCost(nextLevel);
        if (current.coreFragments() < cost) {
            messages.send(player, "astral-skill-fragments-required", Map.of(
                    "cost", Integer.toString(cost)));
            return false;
        }
        CoreRecord upgraded = repository.upgradeAstralSkill(islandIndex, skill);
        if (upgraded == null) {
            messages.send(player, "astral-skill-upgrade-failed");
            return false;
        }
        messages.send(player, "astral-skill-upgraded", Map.of(
                "level", Integer.toString(upgraded.astralSkillLevel(skill)),
                "fragments", Integer.toString(upgraded.coreFragments())));
        return true;
    }

    public CoreRecord getCoreForMenu(Player player, long islandIndex) {
        return coreForPlayer(player, islandIndex);
    }

    public boolean upgradeEnhancement(
            Player player,
            long islandIndex,
            CoreEnhancement enhancement,
            double cost,
            int maxLevel,
            int requiredCoreLevel) {
        CoreRecord current = coreForPlayer(player, islandIndex);
        if (current == null) {
            return false;
        }
        if (current.enhancementLevel(enhancement) >= maxLevel) {
            messages.send(player, "core-enhancement-max-level");
            return false;
        }
        if (current.level() < requiredCoreLevel) {
            messages.send(player, "core-enhancement-level-required", Map.of(
                    "required_level", Integer.toString(requiredCoreLevel)));
            return false;
        }
        CoreRecord upgraded = repository.upgradeEnhancement(
                islandIndex, enhancement, cost, maxLevel, requiredCoreLevel);
        if (upgraded == null) {
            messages.send(player, "core-enhancement-insufficient-energy");
            return false;
        }
        updateCoreVisuals(upgraded, System.currentTimeMillis());
        if (upgraded.hits() > 0) {
            org.bukkit.World world = plugin.getServer().getWorld(upgraded.worldId());
            org.bukkit.entity.Entity entity = world == null ? null : world.getEntity(upgraded.interactionId());
            if (entity != null) {
                scheduleComboExpiration(entity, upgraded);
            }
        }
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.5f);
        messages.send(player, "core-enhancement-upgraded", Map.of(
                "level", Integer.toString(upgraded.enhancementLevel(enhancement)),
                "cost", formatEnergy(cost)));
        return true;
    }

    public boolean fractureCore(Player player, long islandIndex) {
        CoreRecord current = coreForPlayer(player, islandIndex);
        if (current == null) {
            return false;
        }
        IslandData island = islandService.islandAt(player.getLocation()).orElse(null);
        if (island == null || !island.owner().equals(player.getUniqueId())) {
            messages.send(player, "core-fracture-owner-only");
            return false;
        }
        if (current.level() < CoreRecord.MAX_LEVEL) {
            messages.send(player, "core-fracture-level-required",
                    Map.of("level", Integer.toString(CoreRecord.MAX_LEVEL)));
            return false;
        }
        if (pylonService != null && !pylonService.destroyPylons(player, islandIndex)) {
            return false;
        }
        if (condenserService != null && !condenserService.destroyForFracture(player, islandIndex)) {
            return false;
        }
        if (cropGeneratorService != null && !cropGeneratorService.destroyForFracture(player, islandIndex)) {
            return false;
        }
        if (batteryService != null && !batteryService.destroyForFracture(player, islandIndex)) {
            return false;
        }
        CoreRecord fractured = repository.fractureCore(islandIndex);
        if (fractured == null) {
            messages.send(player, "core-fracture-level-required",
                    Map.of("level", Integer.toString(CoreRecord.MAX_LEVEL)));
            return false;
        }
        hydroPulses.remove(islandIndex);
        clearHydroPulseBossBars(islandIndex);
        shepardSteps.remove(islandIndex);
        updateCoreVisuals(fractured, System.currentTimeMillis());
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
        messages.send(player, "core-fractured", Map.of(
                "prestige", Integer.toString(fractured.prestigeCount()),
                "fragments", Integer.toString(fractured.coreFragments()),
                "bonus", formatEnergy((fractured.prestigeMultiplier() - 1.0) * 100.0)));
        return true;
    }

    public double energyMultiplier(long islandIndex, long now) {
        HydroPulseState state = hydroPulses.get(islandIndex);
        return state != null && state.hydroPulseUntil > now ? 3.0 : 1.0;
    }

    public boolean upgradeCore(Player player, long islandIndex) {
        CoreRecord current = coreForPlayer(player, islandIndex);
        if (current == null) {
            return false;
        }
        if (current.level() >= CoreRecord.MAX_LEVEL) {
            messages.send(player, "core-max-level",
                    Map.of("level", Integer.toString(CoreRecord.MAX_LEVEL)));
            return true;
        }
        double cost = current.upgradeCost();
        if (current.energy() < cost) {
            messages.send(player, "core-upgrade-insufficient");
            return true;
        }
        CoreRecord upgraded = repository.upgradeCore(islandIndex, cost);
        if (upgraded == null) {
            messages.send(player, "core-upgrade-insufficient");
            return true;
        }
        if (pylonService != null) {
            pylonService.refreshIslandPulses(islandIndex);
        }
        updateCoreVisuals(upgraded, System.currentTimeMillis());
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.2f);
        messages.send(player, "core-upgrade-success", Map.of(
                "level", Integer.toString(upgraded.level()),
                "cost", formatEnergy(cost)));
        return true;
    }

    private CoreRecord coreForPlayer(Player player, long islandIndex) {
        IslandData island = islandService.islandAt(player.getLocation()).orElse(null);
        if (island == null || island.index() != islandIndex || !islandService.canBuild(island, player.getUniqueId())) {
            messages.send(player, "core-menu-access-denied");
            return null;
        }
        CoreRecord core = repository.core(islandIndex);
        if (core == null) {
            messages.send(player, "core-already-placed");
        }
        return core;
    }

    public void pickupCore(Player player, org.bukkit.entity.Entity clickedEntity) {
        Long islandIndex = clickedEntity.getPersistentDataContainer().get(islandIndexKey, PersistentDataType.LONG);
        if (islandIndex == null) {
            return;
        }
        IslandData island = islandService.islandAt(clickedEntity.getLocation()).orElse(null);
        if (island == null || island.index() != islandIndex || !island.owner().equals(player.getUniqueId())) {
            messages.send(player, "core-pickup-owner-only");
            return;
        }
        CoreRecord core = repository.core(islandIndex);
        if (core == null) {
            return;
        }
        returnStructuresForCoreRemoval(player, islandIndex);
        CoreRecord removed = repository.removeCore(islandIndex);
        if (removed == null) {
            return;
        }

        ItemStack coreItem = CoreItem.create(
                config,
                messages,
                coreItemKey,
                removed.level(),
                removed.energy(),
                removed.hits(),
                removed.lastHitAt(),
                removed.upgradeOvercharge(),
                removed.upgradeWindow(),
                removed.upgradeCritical(),
                removed.prestigeCount(),
                removed.coreFragments(),
                removed.astralResonance(),
                removed.astralPylonAttunement(),
                removed.upgradeCapacity(),
                removed.upgradeHitYield(),
                removed.upgradePylonYield(),
                removed.upgradeOfflineHours());
        try {
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(coreItem);
            for (ItemStack leftover : overflow.values()) {
                Location dropLocation = clickedEntity.getLocation().getBlock().getLocation().add(0.5, 0.5, 0.5);
                Item dropped = clickedEntity.getWorld().dropItem(dropLocation, leftover);
                dropped.setPersistent(true);
            }
            removeCoreEntities(removed);
            stopHydroPulseCycle(islandIndex);
            shepardSteps.remove(islandIndex);
            messages.send(player, "core-picked-up");
        } catch (RuntimeException exception) {
            repository.addCore(removed);
            throw exception;
        }
    }

    private void returnStructuresForCoreRemoval(Player player, long islandIndex) {
        if (pylonService != null) {
            pylonService.returnForCoreRemoval(player, islandIndex);
        }
        if (condenserService != null) {
            condenserService.returnForCoreRemoval(player, islandIndex);
        }
        if (cropGeneratorService != null) {
            cropGeneratorService.returnForCoreRemoval(player, islandIndex);
        }
        if (batteryService != null) {
            batteryService.returnForCoreRemoval(player, islandIndex);
        }
    }

    private void removeCoreEntities(CoreRecord core) {
        org.bukkit.World world = plugin.getServer().getWorld(core.worldId());
        if (world == null) {
            return;
        }
        for (UUID entityId : List.of(core.itemDisplayId(), core.interactionId(), core.textDisplayId())) {
            org.bukkit.entity.Entity entity = world.getEntity(entityId);
            if (entity != null) {
                entity.remove();
            }
        }
    }

    public boolean placeCore(Player player, org.bukkit.block.Block clickedBlock) {
        if (!clickedBlock.getType().isSolid()) {
            messages.send(player, "core-needs-solid-block");
            return false;
        }
        if (!clickedBlock.getRelative(org.bukkit.block.BlockFace.UP).getType().isAir()
                || !clickedBlock.getRelative(org.bukkit.block.BlockFace.UP, 2).getType().isAir()) {
            messages.send(player, "core-needs-clearance");
            return false;
        }
        IslandData island = islandService.islandAt(clickedBlock.getLocation()).orElse(null);
        if (island == null) {
            messages.send(player, "core-must-place-on-island");
            return false;
        }
        if (!island.owner().equals(player.getUniqueId())) {
            messages.send(player, "core-owner-only");
            return false;
        }
        if (repository.hasCore(island.index())) {
            messages.send(player, "core-already-placed");
            return false;
        }
        // Clear legacy or otherwise stale structures before placing a Core at a new location.
        returnStructuresForCoreRemoval(player, island.index());

        Location coreLocation = new Location(
                clickedBlock.getWorld(),
                clickedBlock.getX() + 0.5,
                clickedBlock.getY() + displayHeightOffset,
                clickedBlock.getZ() + 0.5);
        ItemDisplay itemDisplay = null;
        Interaction interaction = null;
        TextDisplay textDisplay = null;
        CoreItem.Progress progress = CoreItem.progress(player.getInventory().getItemInMainHand(), coreItemKey);
        try {
            itemDisplay = clickedBlock.getWorld().spawn(coreLocation, ItemDisplay.class, display -> {
                display.setItemStack(new ItemStack(displayMaterial));
                display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                display.setTransformation(new Transformation(
                        new Vector3f(),
                        new Quaternionf(),
                        new Vector3f(displayScale, displayScale, displayScale),
                        new Quaternionf()));
                display.setGravity(false);
                display.setInvulnerable(true);
                display.setPersistent(true);
                markCoreEntity(display, island.index());
            });
            Location interactionLocation = coreLocation.clone().subtract(0, interactionHeight / 2.0, 0);
            interaction = clickedBlock.getWorld().spawn(interactionLocation, Interaction.class, entity -> {
                entity.setInteractionWidth(interactionWidth);
                entity.setInteractionHeight(interactionHeight);
                entity.setResponsive(true);
                entity.setGravity(false);
                entity.setInvulnerable(false);
                entity.setPersistent(true);
                markCoreEntity(entity, island.index());
            });
            Location textLocation = coreLocation.clone().add(0, textOffset, 0);
            textDisplay = clickedBlock.getWorld().spawn(textLocation, TextDisplay.class, display -> {
                display.text(Component.empty());
                display.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                display.setAlignment(TextDisplay.TextAlignment.CENTER);
                display.setLineWidth(textLineWidth);
                display.setSeeThrough(true);
                display.setShadowed(true);
                display.setGravity(false);
                display.setInvulnerable(true);
                display.setPersistent(true);
                markCoreEntity(display, island.index());
            });
            repository.addCore(new CoreRecord(
                    island.index(),
                    coreLocation.getWorld().getUID(),
                    coreLocation.getX(),
                    coreLocation.getY(),
                    coreLocation.getZ(),
                    itemDisplay.getUniqueId(),
                    interaction.getUniqueId(),
                    textDisplay.getUniqueId(),
                    progress.level(),
                    progress.energy(),
                    progress.hits(),
                    progress.lastHitAt(),
                    progress.upgradeOvercharge(),
                    progress.upgradeWindow(),
                    progress.upgradeCritical(),
                    progress.prestigeCount(),
                    progress.coreFragments(),
                    progress.astralResonance(),
                    progress.astralPylonAttunement(),
                    progress.upgradeCapacity(),
                    progress.upgradeHitYield(),
                    progress.upgradePylonYield(),
                    progress.upgradeOfflineHours()));
        } catch (RuntimeException exception) {
            removeIfPresent(textDisplay);
            removeIfPresent(interaction);
            removeIfPresent(itemDisplay);
            plugin.getLogger().log(Level.SEVERE,
                    "Could not place the island core for island " + island.name() + ".", exception);
            messages.send(player, "core-placement-failed");
            return false;
        }

        ItemStack heldItem = player.getInventory().getItemInMainHand();
        if (heldItem.getAmount() <= 1) {
            player.getInventory().setItemInMainHand(null);
        } else {
            heldItem.setAmount(heldItem.getAmount() - 1);
        }
        startRotation(itemDisplay);
        startHydroPulseCycle(itemDisplay, island.index());
        updateHologram(textDisplay, repository.core(island.index()), System.currentTimeMillis());
        messages.send(player, "core-placed", Map.of("island", island.name()));
        return true;
    }

    public void onCoreHit(Player player, org.bukkit.entity.Entity entity) {
        Long islandIndex = entity.getPersistentDataContainer().get(islandIndexKey, PersistentDataType.LONG);
        if (islandIndex == null) {
            return;
        }
        IslandData island = islandService.islandAt(entity.getLocation()).orElse(null);
        if (island == null || island.index() != islandIndex) {
            return;
        }
        if (!islandService.canBuild(island, player.getUniqueId())) {
            messages.send(player, "core-hit-not-allowed");
            return;
        }
        long now = System.currentTimeMillis();
        CoreRecord previous = repository.core(islandIndex);
        if (previous != null && previous.isHitRateLimited(now, minimumHitIntervalMillis)) {
            return;
        }
        long activeComboWindow = previous == null ? comboWindowMillis : previous.comboWindowMillis(comboWindowMillis);
        double eventMultiplier = energyMultiplier(islandIndex, now);
        CoreRecord.HitResult hitResult = repository.registerHitResult(
                islandIndex,
                now,
                activeComboWindow,
                eventMultiplier,
                island.owner().equals(player.getUniqueId()) || island.members().containsKey(player.getUniqueId()));
        if (hitResult == null) {
            return;
        }
        applyCoreHitExhaustion(player);
        if (economyRewards != null) {
            economyRewards.tryReward(RewardActivity.CORE, player);
        }
        CoreRecord updated = hitResult.core();
        if (batteryService != null && hitResult.overflowEnergy() > 0) {
            double stored = batteryService.storeOverflow(islandIndex, hitResult.overflowEnergy());
            repository.recordGeneratedEnergy(islandIndex, stored);
        }
        double gainedEnergy = previous == null ? 0.0 : updated.energy() - previous.energy();
        playHitSound(entity, islandIndex, updated);
        entity.getWorld().spawnParticle(
                Particle.WAX_OFF, entity.getLocation().add(0, 0.65, 0), 8, 0.2, 0.2, 0.2, 0.05);
        if (updated.hits() >= updated.maxComboHits()) {
            entity.getWorld().spawnParticle(
                    Particle.ELECTRIC_SPARK, entity.getLocation().add(0, 0.65, 0), 24, 0.35, 0.35, 0.35, 0.1);
        }
        String hydroPulseFeedback = hydroPulseFeedback(islandIndex, now);
        sendHitActionBar(player, updated, gainedEnergy, now, hitResult.critical(), hydroPulseFeedback);
        if (hitResult.critical()) {
            player.showTitle(Title.title(
                    messages.component("core-feedback.critical-title"),
                    messages.component("core-feedback.critical-subtitle"),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(200))));
            entity.getWorld().spawnParticle(
                    Particle.CRIT, entity.getLocation().add(0, 0.7, 0), 30, 0.4, 0.4, 0.4, 0.2);
        }
        updateCoreVisuals(updated, now);
        scheduleComboExpiration(entity, updated);
    }

    private void applyCoreHitExhaustion(Player player) {
        if (ExhaustionMath.roll(coreHitExhaustionChance, ThreadLocalRandom.current().nextDouble())) {
            player.getScheduler().run(plugin, task -> player.setExhaustion(
                    ExhaustionMath.addCost(player.getExhaustion(), actionExhaustionCost)), null);
        }
    }

    private void playHitSound(org.bukkit.entity.Entity entity, long islandIndex, CoreRecord updated) {
        if (!shepardSoundEnabled) {
            float pitch = 1.0f + Math.min(updated.hits(), updated.maxComboHits())
                    / (float) updated.maxComboHits();
            entity.getWorld().playSound(entity.getLocation(), hitSound, hitSoundVolume, pitch);
            return;
        }
        int step = shepardSteps.merge(islandIndex, 1, (previous, one) -> previous + 1);
        for (ShepardTone.Voice voice : ShepardTone.voices(step - 1, shepardSoundSteps, hitSoundVolume)) {
            entity.getWorld().playSound(entity.getLocation(), hitSound, voice.volume(), voice.pitch());
        }
    }

    private void scheduleComboExpiration(org.bukkit.entity.Entity entity, CoreRecord core) {
        long activeWindow = core.comboWindowMillis(comboWindowMillis);
        long elapsed = Math.max(0L, System.currentTimeMillis() - core.lastHitAt());
        long remaining = Math.max(1L, activeWindow - elapsed);
        long delayTicks = Math.max(1L, (remaining + 49L) / 50L);
        entity.getScheduler().runDelayed(plugin, task -> {
            CoreRecord current = repository.core(core.islandIndex());
            if (current == null || current.lastHitAt() != core.lastHitAt() || current.hits() == 0) {
                return;
            }
            long currentRemaining = current.comboWindowMillis(comboWindowMillis)
                    - Math.max(0L, System.currentTimeMillis() - current.lastHitAt());
            if (currentRemaining > 0) {
                scheduleComboExpiration(entity, current);
                return;
            }
            CoreRecord expired = repository.expireCombo(core.islandIndex(), core.lastHitAt());
            if (expired != null) {
                shepardSteps.remove(core.islandIndex());
                updateCoreVisuals(expired, System.currentTimeMillis());
            }
        }, null, delayTicks);
    }

    private void startHydroPulseCycle(ItemDisplay display, long islandIndex) {
        if (hydroPulseTasks.containsKey(islandIndex)) {
            return;
        }
        io.papermc.paper.threadedregions.scheduler.ScheduledTask[] taskReference =
                new io.papermc.paper.threadedregions.scheduler.ScheduledTask[1];
        io.papermc.paper.threadedregions.scheduler.ScheduledTask scheduled =
                display.getScheduler().runAtFixedRate(plugin, task -> {
                    if (!display.isValid() || repository.core(islandIndex) == null) {
                        task.cancel();
                        hydroPulseTasks.remove(islandIndex, taskReference[0]);
                        if (repository.core(islandIndex) == null) {
                            stopHydroPulseCycle(islandIndex);
                        }
                        return;
                    }
                    tickHydroPulse(islandIndex);
                }, () -> {
                    hydroPulseTasks.remove(islandIndex, taskReference[0]);
                    clearHydroPulseBossBars(islandIndex);
                }, 1L, 20L);
        if (scheduled != null) {
            taskReference[0] = scheduled;
            hydroPulseTasks.put(islandIndex, scheduled);
        }
    }

    private void stopHydroPulseCycle(long islandIndex) {
        io.papermc.paper.threadedregions.scheduler.ScheduledTask task = hydroPulseTasks.remove(islandIndex);
        if (task != null) {
            task.cancel();
        }
        hydroPulses.remove(islandIndex);
        clearHydroPulseBossBars(islandIndex);
    }

    private void tickHydroPulse(long islandIndex) {
        long now = System.currentTimeMillis();
        HydroPulseState state = hydroPulses.computeIfAbsent(islandIndex, ignored -> new HydroPulseState());
        if (repository.core(islandIndex) == null) {
            stopHydroPulseCycle(islandIndex);
            return;
        }
        if (state.hydroPulseUntil > now) {
            updateHydroPulseBossBars(islandIndex, state.hydroPulseUntil, now);
            return;
        }
        if (state.hydroPulseUntil != 0) {
            state.hydroPulseUntil = 0;
            state.nextHydroPulseAllowedAt = now + HydroPulseMath.COOLDOWN_MILLIS;
            clearHydroPulseBossBars(islandIndex);
        }
        if (now >= state.nextHydroPulseAllowedAt
                && ThreadLocalRandom.current().nextDouble() < HydroPulseMath.START_CHANCE_PER_SECOND) {
            state.hydroPulseUntil = now + HydroPulseMath.DURATION_MILLIS;
            updateHydroPulseBossBars(islandIndex, state.hydroPulseUntil, now);
        }
    }

    private void updateHydroPulseBossBars(long islandIndex, long endsAt, long now) {
        int secondsRemaining = HydroPulseMath.secondsRemaining(endsAt, now);
        if (secondsRemaining <= 0) {
            clearHydroPulseBossBars(islandIndex);
            return;
        }
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            player.getScheduler().run(plugin, task -> {
                HydroPulseState state = hydroPulses.get(islandIndex);
                boolean stillActive = state != null && state.hydroPulseUntil == endsAt
                        && System.currentTimeMillis() < endsAt;
                IslandData island = islandService.islandAt(player.getLocation()).orElse(null);
                if (!player.isOnline() || !stillActive || island == null || island.index() != islandIndex) {
                    removeHydroPulseBossBar(islandIndex, player.getUniqueId(), player);
                    return;
                }
                Map<UUID, BossBar> bars = hydroPulseBossBars.computeIfAbsent(
                        islandIndex, ignored -> new ConcurrentHashMap<>());
                BossBar bar = bars.computeIfAbsent(player.getUniqueId(), ignored ->
                        Bukkit.createBossBar("", BarColor.BLUE, BarStyle.SOLID));
                int remaining = HydroPulseMath.secondsRemaining(endsAt, System.currentTimeMillis());
                bar.setTitle(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection()
                        .serialize(messages.parseComponent(messages.formatText(
                                "core-feedback.hydropulse-bossbar",
                                Map.of("seconds", Integer.toString(remaining))))));
                bar.setProgress(Math.max(0.0, Math.min(1.0,
                        remaining / (HydroPulseMath.DURATION_MILLIS / 1_000.0))));
                if (!bar.getPlayers().contains(player)) {
                    bar.addPlayer(player);
                }
                bar.setVisible(true);
            }, () -> removeHydroPulseBossBar(islandIndex, player.getUniqueId(), null));
        }
    }

    private void removeHydroPulseBossBar(long islandIndex, UUID playerId, Player player) {
        Map<UUID, BossBar> bars = hydroPulseBossBars.get(islandIndex);
        BossBar bar = bars == null ? null : bars.remove(playerId);
        if (bars != null && bars.isEmpty()) {
            hydroPulseBossBars.remove(islandIndex, bars);
        }
        if (bar == null) {
            return;
        }
        if (player != null) {
            bar.removePlayer(player);
        } else {
            bar.removeAll();
        }
    }

    private void clearHydroPulseBossBars(long islandIndex) {
        Map<UUID, BossBar> bars = hydroPulseBossBars.remove(islandIndex);
        if (bars != null) {
            bars.values().forEach(BossBar::removeAll);
        }
    }

    public void onPlayerQuit(Player player) {
        UUID playerId = player.getUniqueId();
        for (Long islandIndex : hydroPulseBossBars.keySet()) {
            removeHydroPulseBossBar(islandIndex, playerId, player);
        }
    }

    public void shutdown() {
        for (io.papermc.paper.threadedregions.scheduler.ScheduledTask task : hydroPulseTasks.values()) {
            task.cancel();
        }
        hydroPulseTasks.clear();
        hydroPulses.clear();
        for (Map<UUID, BossBar> bars : hydroPulseBossBars.values()) {
            bars.values().forEach(BossBar::removeAll);
        }
        hydroPulseBossBars.clear();
    }

    private String hydroPulseFeedback(long islandIndex, long now) {
        HydroPulseState state = hydroPulses.get(islandIndex);
        return state != null && state.hydroPulseUntil > now
                ? messages.legacy("core-feedback.hyperdrive")
                : "";
    }

    public CoreRecord addPassiveEnergy(long islandIndex, double yieldRatio) {
        CoreRecord core = repository.core(islandIndex);
        if (core == null) {
            return null;
        }
        double amount = core.baseEnergy() * yieldRatio * core.astralPylonMultiplier();
        CoreRecord updated = repository.addPassiveEnergy(islandIndex, amount);
        if (updated != null) {
            double overflow = Math.max(0, amount * core.prestigeMultiplier() - (updated.energy() - core.energy()));
            if (batteryService != null && overflow > 0) {
                double stored = batteryService.storeOverflow(islandIndex, overflow);
                repository.recordGeneratedEnergy(islandIndex, stored);
            }
            updateCoreVisuals(updated, System.currentTimeMillis());
        }
        return updated;
    }

    public void refreshCore(CoreRecord core, long now) {
        updateCoreVisuals(core, now);
    }

    private void sendHitActionBar(
            Player player, CoreRecord core, double gainedEnergy, long now, boolean critical, String hydroPulseFeedback) {
        int filledSegments = (int) Math.round(Math.min(core.hits(), core.maxComboHits())
                / (double) core.maxComboHits() * 10);
        String bar = "&a" + "|".repeat(filledSegments)
                + "&8" + ".".repeat(10 - filledSegments);
        String energyFeedback = core.energy() >= core.maxEnergy()
                ? messages.formatText("core-feedback.tank-full", Map.of(
                        "current", formatEnergy(core.energy()),
                        "max", formatEnergy(core.maxEnergy())))
                : messages.formatText("core-feedback.gained-energy", Map.of(
                        "energy", formatEnergy(gainedEnergy)));
        String actionBar = (critical ? messages.legacy("core-feedback.critical-hit") : "")
                + (hydroPulseFeedback.isEmpty() ? "" : hydroPulseFeedback + " &8| ")
                + energyFeedback
                + messages.formatText("core-feedback.combo", Map.of(
                        "combo", String.format(
                                Locale.ROOT, "%.2f", core.combo(now, core.comboWindowMillis(comboWindowMillis))),
                        "bar", bar));
        player.sendActionBar(messages.parseComponent(actionBar));
    }

    public void onEntityLoad(org.bukkit.entity.Entity entity) {
        Long islandIndex = entity.getPersistentDataContainer().get(islandIndexKey, PersistentDataType.LONG);
        if (islandIndex == null || !repository.hasCore(islandIndex)) {
            return;
        }
        if (entity instanceof ItemDisplay itemDisplay) {
            startRotation(itemDisplay);
            startHydroPulseCycle(itemDisplay, islandIndex);
        } else if (entity instanceof TextDisplay) {
            updateCoreVisuals(repository.core(islandIndex), System.currentTimeMillis());
        }
    }

    public void initializeLoadedEntities() {
        for (CoreRecord core : repository.allCores()) {
            org.bukkit.World world = plugin.getServer().getWorld(core.worldId());
            if (world == null) {
                continue;
            }
            Location location = new Location(world, core.x(), core.y(), core.z());
            plugin.getServer().getRegionScheduler().run(plugin, location, task -> {
                org.bukkit.entity.Entity item = world.getEntity(core.itemDisplayId());
                org.bukkit.entity.Entity text = world.getEntity(core.textDisplayId());
                if (item != null) {
                    onEntityLoad(item);
                }
                if (text != null) {
                    onEntityLoad(text);
                }
            });
        }
    }

    private void updateCoreVisuals(CoreRecord core, long now) {
        org.bukkit.World world = plugin.getServer().getWorld(core.worldId());
        if (world == null) {
            return;
        }
        Location coreLocation = new Location(world, core.x(), core.y(), core.z());
        plugin.getServer().getRegionScheduler().run(plugin, coreLocation, task -> {
            long activeComboWindow = core.comboWindowMillis(comboWindowMillis);
            int activeHits = core.lastHitAt() != 0 && now - core.lastHitAt() <= activeComboWindow
                    ? Math.min(core.hits(), core.maxComboHits())
                    : 0;
            float comboScale = displayScale * (1.0f + (activeHits / (float) core.maxComboHits()) * 0.35f);
            org.bukkit.entity.Entity itemEntity = world.getEntity(core.itemDisplayId());
            if (itemEntity instanceof ItemDisplay itemDisplay) {
                startRotation(itemDisplay);
                setDisplayScale(itemDisplay, comboScale, activeHits == 0 ? 5 : 2);
            }
            org.bukkit.entity.Entity textEntity = world.getEntity(core.textDisplayId());
            if (textEntity instanceof TextDisplay textDisplay) {
                textDisplay.teleport(coreLocation.clone().add(0, textOffset + (comboScale - displayScale), 0));
                updateHologram(textDisplay, core, now);
            }
            notifyUpgradeReady(core);
        });
    }

    /**
     * Warns online island members once per core level when the core can be upgraded.
     * Runs inside the core region's scheduler task, so messages are handed to each player's scheduler.
     */
    private void notifyUpgradeReady(CoreRecord core) {
        long islandIndex = core.islandIndex();
        if (core.level() >= CoreRecord.MAX_LEVEL) {
            upgradeReadyLevels.remove(islandIndex);
            return;
        }
        double cost = core.upgradeCost();
        if (!Double.isFinite(cost) || core.energy() < cost) {
            upgradeReadyLevels.remove(islandIndex);
            return;
        }
        Integer notifiedLevel = upgradeReadyLevels.get(islandIndex);
        if (notifiedLevel != null && notifiedLevel == core.level()) {
            return;
        }
        IslandData island = islandService.islandByIndex(islandIndex).orElse(null);
        if (island == null) {
            return;
        }
        List<Player> recipients = onlineIslandMembers(island);
        if (recipients.isEmpty()) {
            return;
        }
        upgradeReadyLevels.put(islandIndex, core.level());
        Map<String, String> replacements = Map.of(
                "level", Integer.toString(core.level() + 1),
                "energy", formatEnergy(core.energy()),
                "cost", formatEnergy(cost));
        for (Player recipient : recipients) {
            recipient.getScheduler().run(plugin,
                    task -> messages.send(recipient, "core-upgrade-ready", replacements),
                    null);
        }
    }

    private List<Player> onlineIslandMembers(IslandData island) {
        List<Player> online = new ArrayList<>();
        for (UUID memberId : island.members().keySet()) {
            Player member = plugin.getServer().getPlayer(memberId);
            if (member != null && member.isOnline()) {
                online.add(member);
            }
        }
        Player owner = plugin.getServer().getPlayer(island.owner());
        if (owner != null && owner.isOnline() && !online.contains(owner)) {
            online.add(owner);
        }
        return online;
    }

    private void setDisplayScale(ItemDisplay display, float scale, int transitionTicks) {
        display.getScheduler().run(plugin, task -> {
            DisplayAnimation animation = displayAnimations.computeIfAbsent(
                    display.getUniqueId(), ignored -> new DisplayAnimation(display.getTransformation().getScale().x));
            animation.targetScale = scale;
            animation.scaleTransitionTicks = transitionTicks;
        }, null);
    }

    private void updateHologram(TextDisplay display, CoreRecord core, long now) {
        if (core == null) {
            return;
        }
        display.getScheduler().run(plugin, task -> {
            if (!display.isValid()) {
                return;
            }
            List<Component> lines = new ArrayList<>();
            for (String line : config.getStringList("text-display.lines")) {
                String rendered = line
                        .replace("%level%", Integer.toString(core.level()))
                        .replace("%placed_pylons%", Integer.toString(
                                pylonService == null ? 0 : pylonService.placedPylonCount(core.islandIndex())))
                        .replace("%pylon_capacity%", Integer.toString(core.pylonCapacity()))
                        .replace("%base_energy%", formatEnergy(core.baseEnergy()))
                        .replace("%energy%", formatEnergy(core.energy()))
                        .replace("%combo%", String.format(
                                Locale.ROOT,
                                "%.2f",
                                core.combo(now, core.comboWindowMillis(comboWindowMillis))))
                        .replace("%hits%", Integer.toString(
                                now - core.lastHitAt() > core.comboWindowMillis(comboWindowMillis)
                                        ? 0
                                        : core.hits()));
                lines.add(messages.parseComponent(rendered));
            }
            Component text = Component.empty();
            for (int i = 0; i < lines.size(); i++) {
                if (i > 0) {
                    text = text.append(Component.newline());
                }
                text = text.append(lines.get(i));
            }
            display.text(text);
        }, null);
    }

    private String formatEnergy(double energy) {
        if (energy >= 1_000_000) {
            return String.format(Locale.ROOT, "%.1fM", energy / 1_000_000);
        }
        if (energy >= 1_000) {
            return String.format(Locale.ROOT, "%.1fk", energy / 1_000);
        }
        return String.format(Locale.ROOT, "%.1f", energy);
    }

    private void startRotation(ItemDisplay display) {
        UUID displayId = display.getUniqueId();
        if (!rotatingDisplays.add(displayId)) {
            return;
        }
        display.getScheduler().run(plugin, task -> {
            Transformation transformation = display.getTransformation();
            displayAnimations.putIfAbsent(displayId, new DisplayAnimation(transformation.getScale().x));
            display.getScheduler().runAtFixedRate(plugin, animationTask -> {
                if (!display.isValid()) {
                    animationTask.cancel();
                    rotatingDisplays.remove(displayId);
                    displayAnimations.remove(displayId);
                    return;
                }
                DisplayAnimation state = displayAnimations.get(displayId);
                if (state == null) {
                    animationTask.cancel();
                    rotatingDisplays.remove(displayId);
                    return;
                }
                if (state.scaleTransitionTicks > 0) {
                    state.currentScale += (state.targetScale - state.currentScale) / state.scaleTransitionTicks;
                    state.scaleTransitionTicks--;
                } else {
                    state.currentScale = state.targetScale;
                }
                state.yaw += (float) (Math.PI / (2.0 * rotationSpeedTicks));
                Transformation current = display.getTransformation();
                display.setInterpolationDelay(0);
                display.setInterpolationDuration(1);
                display.setTransformation(new Transformation(
                        new Vector3f(current.getTranslation()),
                        new Quaternionf(current.getLeftRotation()),
                        new Vector3f(state.currentScale, state.currentScale, state.currentScale),
                        new Quaternionf().rotateY(state.yaw)));
            }, () -> {
                rotatingDisplays.remove(displayId);
                displayAnimations.remove(displayId);
            }, 1L, 1L);
        }, () -> {
            rotatingDisplays.remove(displayId);
            displayAnimations.remove(displayId);
        });
    }

    private void markCoreEntity(org.bukkit.entity.Entity entity, long islandIndex) {
        entity.getPersistentDataContainer().set(coreEntityKey, PersistentDataType.BYTE, (byte) 1);
        entity.getPersistentDataContainer().set(islandIndexKey, PersistentDataType.LONG, islandIndex);
    }

    private void removeIfPresent(org.bukkit.entity.Entity entity) {
        if (entity != null && entity.isValid()) {
            entity.remove();
        }
    }

    private Material configuredBlock(YamlConfiguration config, String path, String fallback) {
        Material material = Material.matchMaterial(config.getString(path, fallback));
        if (material == null || !material.isBlock()) {
            throw new IllegalArgumentException("core.yml " + path + " must be a valid block material.");
        }
        return material;
    }

    private float positiveFloat(YamlConfiguration config, String path, float fallback) {
        double value = config.getDouble(path, fallback);
        if (!Double.isFinite(value) || value <= 0 || value > Float.MAX_VALUE) {
            throw new IllegalArgumentException("core.yml " + path + " must be a positive finite number.");
        }
        return (float) value;
    }

    public void flush() throws java.io.IOException {
        repository.flush();
    }
}
