package com.corebound.thecore;

import com.corebound.thecore.clan.ClanRepository;
import com.corebound.thecore.clan.ClanService;
import com.corebound.thecore.command.ClanCommand;
import com.corebound.thecore.command.CoreCommand;
import com.corebound.thecore.command.HomeCommand;
import com.corebound.thecore.command.SpawnCommand;
import com.corebound.thecore.command.TeleportCommand;
import com.corebound.thecore.economy.CurrencyAccount;
import com.corebound.thecore.economy.EconomyCommand;
import com.corebound.thecore.economy.EconomyRepository;
import com.corebound.thecore.economy.EconomyRewardAccount;
import com.corebound.thecore.economy.EconomyService;
import com.corebound.thecore.economy.EconomyFormat;
import com.corebound.thecore.economy.ShopMenu;
import com.corebound.thecore.gui.ClanMenuManager;
import com.corebound.thecore.gui.IslandMenuManager;
import com.corebound.thecore.gui.IslandTopMenu;
import com.corebound.thecore.gui.IslandUpgradeMenu;
import com.corebound.thecore.gui.IslandBankMenu;
import com.corebound.thecore.gui.EssenceInfoMenu;
import com.corebound.thecore.home.HomeRepository;
import com.corebound.thecore.home.HomeService;
import com.corebound.thecore.incremental.CorePlaceListener;
import com.corebound.thecore.incremental.CoreRepository;
import com.corebound.thecore.incremental.CoreService;
import com.corebound.thecore.incremental.EssenceRepository;
import com.corebound.thecore.incremental.EssenceService;
import com.corebound.thecore.incremental.SacrificePriceRepository;
import com.corebound.thecore.incremental.BatteryRepository;
import com.corebound.thecore.incremental.BatteryService;
import com.corebound.thecore.incremental.CondenserRepository;
import com.corebound.thecore.incremental.CondenserService;
import com.corebound.thecore.incremental.CropGeneratorRepository;
import com.corebound.thecore.incremental.CropGeneratorService;
import com.corebound.thecore.incremental.PylonRepository;
import com.corebound.thecore.incremental.PylonService;
import com.corebound.thecore.incremental.PickaxeService;
import com.corebound.thecore.incremental.HoeService;
import com.corebound.thecore.incremental.VegetalHarvestService;
import com.corebound.thecore.incremental.ToolMasteryService;
import com.corebound.thecore.incremental.SwordService;
import com.corebound.thecore.incremental.ArmorMasteryService;
import com.corebound.thecore.incremental.ArmorMasteryMath;
import com.corebound.thecore.incremental.ArmorUpgrade;
import com.corebound.thecore.incremental.NetheriteToolUpgradeListener;
import com.corebound.thecore.incremental.MiningExhaustionListener;
import com.corebound.thecore.economy.EconomyRewardService;
import com.corebound.thecore.island.IslandRepository;
import com.corebound.thecore.island.IslandBankRepository;
import com.corebound.thecore.island.IslandBankService;
import com.corebound.thecore.island.IslandLevelRepository;
import com.corebound.thecore.island.IslandLevelService;
import com.corebound.thecore.island.IslandSounds;
import com.corebound.thecore.island.IslandService;
import com.corebound.thecore.island.IslandUpgradeService;
import com.corebound.thecore.listener.ClanListener;
import com.corebound.thecore.listener.IslandListener;
import com.corebound.thecore.listener.IslandUpgradeListener;
import com.corebound.thecore.listener.KillEssenceListener;
import com.corebound.thecore.message.Messages;
import com.corebound.thecore.placeholder.CoreboundPlaceholderExpansion;
import com.corebound.thecore.player.PlayerPreferencesRepository;
import com.corebound.thecore.world.SpawnService;
import com.corebound.thecore.world.TeleportService;
import com.corebound.thecore.world.VoidChunkGenerator;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public final class TheCorePlugin extends JavaPlugin {
    private IslandRepository islandRepository;
    private CoreRepository coreRepository;
    private EconomyService economyService;
    private IslandBankService islandBankService;
    private IslandLevelService islandLevelService;
    private IslandBankMenu islandBankMenu;
    private IslandService islandService;
    private ClanRepository clanRepository;
    private ClanService clanService;
    private ClanMenuManager clanMenu;
    private IslandUpgradeService islandUpgradeService;
    private CoreService coreService;
    private PylonService pylonService;
    private CondenserService condenserService;
    private CropGeneratorService cropGeneratorService;
    private BatteryService batteryService;
    private EssenceService essenceService;
    private VegetalHarvestService vegetalHarvestService;
    private PickaxeService pickaxeService;
    private HoeService hoeService;
    private ToolMasteryService axeMasteryService;
    private ToolMasteryService shovelMasteryService;
    private SwordService swordService;
    private ArmorMasteryService armorMasteryService;
    private MiningExhaustionListener miningExhaustionListener;
    private EconomyRewardService economyRewardService;
    private Messages messages;
    private SpawnService spawnService;
    private TeleportService teleportService;
    private HomeRepository homeRepository;
    private HomeService homeService;
    private PlayerPreferencesRepository preferencesRepository;
    private TeleportCommand teleportCommand;
    private IslandSounds sounds;
    private IslandMenuManager menus;
    private IslandTopMenu topMenu;
    private IslandUpgradeMenu upgradeMenu;
    private EssenceInfoMenu essenceInfoMenu;
    private CoreboundPlaceholderExpansion placeholderExpansion;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        migrateLegacyLanguageFile();
        try {
            migrateLegacyMasteryConfigs();
        } catch (IOException exception) {
            getLogger().severe("Could not migrate mastery configurations: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        saveResourceIfMissing("lang/EN_en.yml");
        saveResourceIfMissing("lang/ES_es.yml");
        saveResourceIfMissing("is/is_settings.yml");
        saveResourceIfMissing("is/is_members.yml");
        saveResourceIfMissing("is/is_perms.yml");
        saveResourceIfMissing("is/is_top.yml");
        saveResourceIfMissing("is/bank.yml");
        saveResourceIfMissing("gui/essences/types.yml");
        saveResourceIfMissing("gui/essences/materials.yml");
        saveResourceIfMissing("core/core.yml");
        saveResourceIfMissing("core/core_menu.yml");
        saveResourceIfMissing("core/core_upgrades.yml");
        saveResourceIfMissing("core/astral_tree.yml");
        saveResourceIfMissing("core/pylons.yml");
        saveResourceIfMissing("core/condenser.yml");
        saveResourceIfMissing("core/crop_generator.yml");
        saveResourceIfMissing("core/battery.yml");
        saveResourceIfMissing("mastery/pickaxes.yml");
        saveResourceIfMissing("mastery/hoes.yml");
        saveResourceIfMissing("mastery/axes.yml");
        saveResourceIfMissing("mastery/shovels.yml");
        saveResourceIfMissing("mastery/swords.yml");
        saveResourceIfMissing("mastery/armor/helmet.yml");
        saveResourceIfMissing("mastery/armor/chestplate.yml");
        saveResourceIfMissing("mastery/armor/leggings.yml");
        saveResourceIfMissing("mastery/armor/boots.yml");
        saveResourceIfMissing("shop/sections.yml");
        saveResourceIfMissing("shop/layout.yml");
        saveResourceIfMissing("shop/items/blocks.yml");
        saveResourceIfMissing("shop/items/food.yml");
        saveResourceIfMissing("shop/items/agriculture.yml");
        saveResourceIfMissing("shop/items/mobs.yml");
        saveResourceIfMissing("shop/items/miscellaneous.yml");
        saveResourceIfMissing("economy/rewards.yml");
        saveResourceIfMissing("economy/config.yml");
        saveResourceIfMissing("values.yml");
        saveResourceIfMissing("schematics/default.schem");

        try {
            File schematicsFolder = new File(getDataFolder(), "schematics");
            if (!schematicsFolder.isDirectory() && !schematicsFolder.mkdirs()) {
                throw new IOException("Could not create " + schematicsFolder);
            }
            validateIslandSpacing();
        } catch (IOException exception) {
            getLogger().severe("Could not initialize plugin data: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        messages = new Messages(
                new File(getDataFolder(), "lang"),
                this,
                getConfig().getString("lang", "EN_en"));
        spawnService = new SpawnService(this);
        try {
            economyService = new EconomyService(
                    this, new EconomyRepository(new File(getDataFolder(), "data/economies.yml")), messages);
        } catch (IOException | IllegalArgumentException exception) {
            getLogger().severe("Could not initialize the player economy: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        getServer().getServicesManager().register(
                CurrencyAccount.class,
                new EconomyRewardAccount(economyService),
                this,
                ServicePriority.Normal);
        islandRepository = new IslandRepository(new File(getDataFolder(), "data/islands.yml"), this);

        String worldName = getConfig().getString("world.name", "core_void_world");
        WorldCreator creator = new WorldCreator(worldName);
        creator.generator(new VoidChunkGenerator());
        creator.generateStructures(false);
        World islandWorld = creator.createWorld();
        if (islandWorld == null) {
            getLogger().severe("Paper could not create or load island world '" + worldName + "'.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        sounds = new IslandSounds(this, messages);
        teleportService = new TeleportService(this, messages);
        preferencesRepository = new PlayerPreferencesRepository(
                new File(getDataFolder(), "data/preferences.yml"), this);
        islandService = new IslandService(this, islandWorld, islandRepository, messages, sounds, spawnService);
        clanRepository = new ClanRepository(new File(getDataFolder(), "data/clans.yml"), this);
        clanService = new ClanService(this, clanRepository, messages);
        clanMenu = new ClanMenuManager(this, clanService, messages);
        homeRepository = new HomeRepository(new File(getDataFolder(), "data/homes.yml"));
        homeService = new HomeService(this, homeRepository);
        islandBankService = new IslandBankService(
                this,
                new IslandBankRepository(new File(getDataFolder(), "data/banks.yml")),
                islandService,
                messages,
                new IslandBankService.PointsWallet() {
                    @Override
                    public java.math.BigDecimal balance(java.util.UUID playerId) throws IOException {
                        return economyService.balance(playerId);
                    }

                    @Override
                    public boolean withdraw(java.util.UUID playerId, java.math.BigDecimal amount) throws IOException {
                        if (economyService.balance(playerId).compareTo(amount) < 0) {
                            return false;
                        }
                        economyService.repository().change(playerId, amount,
                                EconomyRepository.Change.TAKE, economyService.startingBalance());
                        return true;
                    }

                    @Override
                    public void deposit(java.util.UUID playerId, java.math.BigDecimal amount) throws IOException {
                        economyService.repository().change(playerId, amount,
                                EconomyRepository.Change.GIVE, economyService.startingBalance());
                    }

                    @Override
                    public String format(java.math.BigDecimal amount) {
                        return EconomyFormat.format(amount);
                    }
                },
                new File(getDataFolder(), "is/bank.yml"));
        islandBankMenu = new IslandBankMenu(this, islandService, islandBankService, messages);
        try {
            economyRewardService = new EconomyRewardService(
                    this,
                    messages,
                    new File(getDataFolder(), "economy/rewards.yml"),
                    new File(getDataFolder(), "data/player_placed_mining_blocks.yml"));
            essenceService = new EssenceService(
                    this,
                    messages,
                    new EssenceRepository(new File(getDataFolder(), "data/essences.yml")),
                    new SacrificePriceRepository(new File(getDataFolder(), "data/sacrifice_prices.yml")),
                    new File(getDataFolder(), "values.yml"));
            vegetalHarvestService = new VegetalHarvestService(
                    this, islandService, essenceService,
                    new File(getDataFolder(), "data/vegetal_harvest_placements.yml"));
            pickaxeService = new PickaxeService(
                    this, messages, essenceService, new File(getDataFolder(), "mastery/pickaxes.yml"));
            hoeService = new HoeService(
                    this, messages, essenceService, new File(getDataFolder(), "mastery/hoes.yml"));
            hoeService.attachEconomyRewards(economyRewardService);
            hoeService.attachVegetalHarvests(vegetalHarvestService);
            axeMasteryService = new ToolMasteryService(
                    this, messages, essenceService, new File(getDataFolder(), "mastery/axes.yml"),
                    ToolMasteryService.ToolType.AXE);
            axeMasteryService.attachEconomyRewards(economyRewardService);
            axeMasteryService.attachVegetalHarvests(vegetalHarvestService);
            shovelMasteryService = new ToolMasteryService(
                    this, messages, essenceService, new File(getDataFolder(), "mastery/shovels.yml"),
                    ToolMasteryService.ToolType.SHOVEL);
            swordService = new SwordService(
                    this, messages, essenceService, new File(getDataFolder(), "mastery/swords.yml"));
            armorMasteryService = new ArmorMasteryService(
                    this, messages, essenceService, new File(getDataFolder(), "mastery/armor"));
            miningExhaustionListener = new MiningExhaustionListener(this);
            islandUpgradeService = new IslandUpgradeService(
                    this, islandRepository, islandService, essenceService, messages);
            coreRepository = new CoreRepository(new File(getDataFolder(), "data/cores.yml"), this);
            coreService = new CoreService(
                    this,
                    islandService,
                    coreRepository,
                    messages,
                    new File(getDataFolder(), "core/core.yml"));
            coreService.attachEconomyRewards(economyRewardService);
            pylonService = new PylonService(
                    this,
                    islandService,
                    coreService,
                    coreRepository,
                    new PylonRepository(new File(getDataFolder(), "data/pylons.yml"), this),
                    messages,
                    new File(getDataFolder(), "core/pylons.yml"));
            coreService.attachPylonService(pylonService);
            condenserService = new CondenserService(
                    this,
                    islandService,
                    coreService,
                    coreRepository,
                    new CondenserRepository(new File(getDataFolder(), "data/condensers.yml"), this),
                    pylonService,
                    messages,
                    new File(getDataFolder(), "core/condenser.yml"));
            coreService.attachCondenserService(condenserService);
            cropGeneratorService = new CropGeneratorService(
                    this,
                    islandService,
                    coreService,
                    coreRepository,
                    new CropGeneratorRepository(new File(getDataFolder(), "data/crop_generators.yml"), this),
                    pylonService,
                    condenserService,
                    messages,
                    new File(getDataFolder(), "core/crop_generator.yml"));
            coreService.attachCropGeneratorService(cropGeneratorService);
            batteryService = new BatteryService(
                    this,
                    islandService,
                    coreService,
                    coreRepository,
                    new BatteryRepository(new File(getDataFolder(), "data/batteries.yml"), this),
                    pylonService,
                    messages,
                    new File(getDataFolder(), "core/battery.yml"));
            coreService.attachEssenceService(essenceService);
            coreRepository.attachBatteryService(batteryService);
            coreService.attachBatteryService(batteryService);
        } catch (IllegalArgumentException exception) {
            getLogger().severe("Could not initialize the core modules: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        islandLevelService = new IslandLevelService(
                islandService, new IslandLevelRepository(new File(getDataFolder(), "data/island_levels.yml"), this));
        menus = new IslandMenuManager(this, islandRepository, islandService, messages, sounds);
        topMenu = new IslandTopMenu(
                this, islandRepository, coreRepository, islandBankService, islandLevelService, messages);
        upgradeMenu = new IslandUpgradeMenu(this, islandRepository, islandUpgradeService, messages);
        essenceInfoMenu = new EssenceInfoMenu(
                this, islandService, essenceService, messages,
                new File(getDataFolder(), "gui/essences/types.yml"),
                new File(getDataFolder(), "gui/essences/materials.yml"));
        ShopMenu shopMenu = new ShopMenu(economyService, messages);
        EconomyCommand economyCommand = new EconomyCommand(economyService, messages, shopMenu);
        SpawnCommand spawnCommand = new SpawnCommand(spawnService, teleportService, messages);
        HomeCommand homeCommand = new HomeCommand(
                this, islandService, homeService, teleportService, messages);
        TeleportCommand teleportCommand = new TeleportCommand(
                this, messages, teleportService, preferencesRepository);
        this.teleportCommand = teleportCommand;
        CoreCommand coreCommand = new CoreCommand(
                this, islandService, islandRepository, messages, menus, topMenu, upgradeMenu,
                islandBankMenu, essenceInfoMenu, economyService);
        ClanCommand clanCommand = new ClanCommand(clanService, clanMenu, messages);
        if (getCommand("is") == null) {
            getLogger().severe("The /is command is missing from plugin.yml.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        if (getCommand("core") == null) {
            getLogger().severe("The /core command is missing from plugin.yml.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        if (getCommand("pay") == null || getCommand("balance") == null
                || getCommand("shop") == null || getCommand("sell") == null) {
            getLogger().severe("One or more economy commands are missing from plugin.yml.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        if (getCommand("clan") == null) {
            getLogger().severe("The /clan command is missing from plugin.yml.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        if (getCommand("spawn") == null || getCommand("setspawn") == null) {
            getLogger().severe("The /spawn or /setspawn command is missing from plugin.yml.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        if (getCommand("tpa") == null || getCommand("tpaccept") == null
                || getCommand("tpdeny") == null || getCommand("tptoggle") == null) {
            getLogger().severe("One or more teleport request commands are missing from plugin.yml.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        if (getCommand("sethome") == null || getCommand("home") == null
                || getCommand("delhome") == null || getCommand("homes") == null) {
            getLogger().severe("One or more home commands are missing from plugin.yml.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        getCommand("is").setExecutor(coreCommand);
        getCommand("is").setTabCompleter(coreCommand);
        getCommand("core").setExecutor(coreCommand);
        getCommand("core").setTabCompleter(coreCommand);
        getCommand("clan").setExecutor(clanCommand);
        getCommand("clan").setTabCompleter(clanCommand);
        for (String commandName : java.util.List.of("pay", "balance", "shop", "sell")) {
            getCommand(commandName).setExecutor(economyCommand);
            getCommand(commandName).setTabCompleter(economyCommand);
        }
        getCommand("spawn").setExecutor(spawnCommand);
        getCommand("spawn").setTabCompleter(spawnCommand);
        getCommand("setspawn").setExecutor(spawnCommand);
        getCommand("setspawn").setTabCompleter(spawnCommand);
        for (String commandName : java.util.List.of("tpa", "tpaccept", "tpdeny", "tptoggle")) {
            getCommand(commandName).setExecutor(teleportCommand);
            getCommand(commandName).setTabCompleter(teleportCommand);
        }
        for (String commandName : java.util.List.of("sethome", "home", "delhome", "homes")) {
            getCommand(commandName).setExecutor(homeCommand);
            getCommand(commandName).setTabCompleter(homeCommand);
        }
        getServer().getPluginManager().registerEvents(teleportService, this);
        getServer().getPluginManager().registerEvents(teleportCommand, this);
        getServer().getPluginManager().registerEvents(shopMenu, this);
        getServer().getPluginManager().registerEvents(economyService, this);
        getServer().getPluginManager().registerEvents(
                new IslandListener(this, islandService, messages, spawnService), this);
        getServer().getPluginManager().registerEvents(
                new CorePlaceListener(
                        this, coreService, pylonService, condenserService, cropGeneratorService, batteryService), this);
        getServer().getPluginManager().registerEvents(pylonService.menuListener(), this);
        getServer().getPluginManager().registerEvents(condenserService, this);
        getServer().getPluginManager().registerEvents(condenserService.menuListener(), this);
        getServer().getPluginManager().registerEvents(condenserService.runeMenuListener(), this);
        getServer().getPluginManager().registerEvents(cropGeneratorService, this);
        getServer().getPluginManager().registerEvents(cropGeneratorService.menuListener(), this);
        getServer().getPluginManager().registerEvents(cropGeneratorService.runeMenuListener(), this);
        getServer().getPluginManager().registerEvents(batteryService.menuListener(), this);
        getServer().getPluginManager().registerEvents(pickaxeService, this);
        getServer().getPluginManager().registerEvents(hoeService, this);
        getServer().getPluginManager().registerEvents(vegetalHarvestService, this);
        getServer().getPluginManager().registerEvents(new NetheriteToolUpgradeListener(messages), this);
        getServer().getPluginManager().registerEvents(new KillEssenceListener(this, essenceService, messages), this);
        getServer().getPluginManager().registerEvents(axeMasteryService, this);
        getServer().getPluginManager().registerEvents(shovelMasteryService, this);
        getServer().getPluginManager().registerEvents(swordService, this);
        getServer().getPluginManager().registerEvents(armorMasteryService, this);
        getServer().getPluginManager().registerEvents(miningExhaustionListener, this);
        getServer().getPluginManager().registerEvents(economyRewardService, this);
        getServer().getPluginManager().registerEvents(coreService.menuListener(), this);
        getServer().getPluginManager().registerEvents(coreService.upgradesMenuListener(), this);
        getServer().getPluginManager().registerEvents(coreService.astralTreeMenuListener(), this);
        getServer().getPluginManager().registerEvents(menus, this);
        getServer().getPluginManager().registerEvents(clanMenu, this);
        getServer().getPluginManager().registerEvents(new ClanListener(this, clanService), this);
        getServer().getPluginManager().registerEvents(topMenu, this);
        getServer().getPluginManager().registerEvents(islandLevelService, this);
        getServer().getPluginManager().registerEvents(upgradeMenu, this);
        getServer().getPluginManager().registerEvents(islandBankMenu, this);
        getServer().getPluginManager().registerEvents(essenceInfoMenu, this);
        getServer().getPluginManager().registerEvents(
                new IslandUpgradeListener(islandService, islandUpgradeService), this);
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            placeholderExpansion = new CoreboundPlaceholderExpansion(
                    this, islandRepository, coreRepository, batteryService, essenceService, economyService,
                    clanService, messages);
            if (placeholderExpansion.register()) {
                getLogger().info("Registered PlaceholderAPI expansion.");
            } else {
                getLogger().severe("Could not register the PlaceholderAPI expansion.");
            }
        }
        coreService.initializeLoadedEntities();
        pylonService.initializeLoadedEntities();
        condenserService.initializeLoadedEntities();
        cropGeneratorService.initializeLoadedEntities();
        batteryService.initializeLoadedEntities();
        getServer().getOnlinePlayers().forEach(batteryService::onPlayerJoin);
        pylonService.initializeRangeGuides();
        getLogger().info("Corebound island foundation enabled.");
    }

    @Override
    public void onDisable() {
        if (teleportService != null) {
            teleportService.cancelAll();
        }
        if (preferencesRepository != null) {
            try {
                preferencesRepository.flush();
            } catch (IOException exception) {
                getLogger().severe("Could not save player preferences: " + exception.getMessage());
            }
        }
        if (homeService != null) {
            try {
                homeService.flush();
            } catch (IOException exception) {
                getLogger().severe("Could not save player homes: " + exception.getMessage());
            }
        }
        if (placeholderExpansion != null) {
            if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
                placeholderExpansion.unregister();
            }
            placeholderExpansion = null;
        }
        if (islandRepository != null) {
            try {
                islandRepository.flush();
            } catch (IOException exception) {
                getLogger().severe("Could not save island data: " + exception.getMessage());
            }
        }
        if (clanRepository != null) {
            try {
                clanRepository.flush();
            } catch (IOException exception) {
                getLogger().severe("Could not save clan data: " + exception.getMessage());
            }
        }
        if (islandBankService != null) {
            try {
                islandBankService.flush();
            } catch (IOException exception) {
                getLogger().severe("Could not save island bank data: " + exception.getMessage());
            }
        }
        if (islandLevelService != null) {
            try {
                islandLevelService.flush();
            } catch (IOException exception) {
                getLogger().severe("Could not save island level data: " + exception.getMessage());
            }
        }
        if (coreService != null) {
            coreService.shutdown();
            try {
                coreService.flush();
            } catch (IOException exception) {
                getLogger().severe("Could not save core data: " + exception.getMessage());
            }
            if (pylonService != null) {
                try {
                    pylonService.flush();
                } catch (IOException exception) {
                    getLogger().severe("Could not save pylon data: " + exception.getMessage());
                }
            }
            if (essenceService != null) {
                try {
                    essenceService.flush();
                } catch (IOException exception) {
                    getLogger().severe("Could not save essence data: " + exception.getMessage());
                }
            }
            if (condenserService != null) {
                try {
                    condenserService.flush();
                } catch (IOException exception) {
                    getLogger().severe("Could not save condenser data: " + exception.getMessage());
                }
            }
            if (cropGeneratorService != null) {
                try {
                    cropGeneratorService.flush();
                } catch (IOException exception) {
                    getLogger().severe("Could not save crop generator data: " + exception.getMessage());
                }
            }
            if (batteryService != null) {
                try {
                    batteryService.shutdown();
                } catch (IOException exception) {
                    getLogger().severe("Could not save battery data: " + exception.getMessage());
                }
            }
        }
        if (economyService != null) {
            try {
                economyService.flush();
            } catch (IOException exception) {
                getLogger().severe("Could not save economy data: " + exception.getMessage());
            }
        }
    }


    public void reloadConfigurations() throws IOException {
        YamlConfiguration candidate = new YamlConfiguration();
        try {
            candidate.load(new File(getDataFolder(), "config.yml"));
        } catch (org.bukkit.configuration.InvalidConfigurationException exception) {
            throw new IOException("config.yml contains invalid YAML.", exception);
        }
        validateIslandSpacing(candidate);
        Messages.validateLanguage(candidate.getString("lang", "EN_en"));
        String configuredWorld = candidate.getString("world.name", "core_void_world");
        if (!islandService.islandWorld().getName().equals(configuredWorld)) {
            throw new IllegalArgumentException("Changing world.name requires a server restart.");
        }

        reloadConfig();
        validateIslandSpacing();
        spawnService.reload();
        teleportService.reload();
        homeService.reloadConfiguration();
        if (teleportCommand != null) {
            teleportCommand.reload();
        }
        islandService.reloadConfiguration();
        clanService.reloadConfiguration();
        clanMenu.reload();
        islandUpgradeService.reloadConfiguration();
        messages.reload(getConfig().getString("lang", "EN_en"));
        economyService.reload();
        islandBankService.reloadConfiguration();
        islandBankMenu.reload();
        sounds.reload();
        menus.reload();
        topMenu.reload();
        essenceInfoMenu.reload();
        coreService.reloadConfiguration();
        pylonService.reloadConfiguration();
        condenserService.reloadConfiguration();
        cropGeneratorService.reloadConfiguration();
        batteryService.reloadConfiguration();
        essenceService.reload();
        pickaxeService.reload();
        hoeService.reload();
        axeMasteryService.reload();
        shovelMasteryService.reload();
        swordService.reload();
        armorMasteryService.reload();
        miningExhaustionListener.reload();
        economyRewardService.reload();
    }

    private void validateIslandSpacing() throws IOException {
        validateIslandSpacing(getConfig());
    }

    private void validateIslandSpacing(org.bukkit.configuration.ConfigurationSection config) throws IOException {
        long spacing = config.getLong("world.distance-between-islands");
        double radius = config.getDouble("world.island-radius");
        int maxRadiusLevel = config.getInt("island-upgrades.radius.max-level", 5);
        int radiusIncrease = config.getInt("island-upgrades.radius.increase-per-level", 5);
        double maximumRadius = radius + (double) maxRadiusLevel * radiusIncrease;
        if (spacing <= 0 || !Double.isFinite(radius) || radius <= 0
                || maxRadiusLevel < 0 || radiusIncrease < 1 || spacing <= maximumRadius * 2) {
            throw new IOException(
                    "world.distance-between-islands must be greater than twice the maximum island radius.");
        }
    }

    private void migrateLegacyMasteryConfigs() throws IOException {
        migrateLegacyConfig("core/pickaxes.yml", "mastery/pickaxes.yml");
        migrateLegacyConfig("core/hoes.yml", "mastery/hoes.yml");
        migrateLegacyConfig("core/axes.yml", "mastery/axes.yml");
        migrateLegacyConfig("core/shovels.yml", "mastery/shovels.yml");
        migrateLegacyConfig("core/swords.yml", "mastery/swords.yml");
        migrateLegacyArmorConfig();
    }

    private void migrateLegacyConfig(String oldPath, String newPath) throws IOException {
        File oldFile = new File(getDataFolder(), oldPath);
        File newFile = new File(getDataFolder(), newPath);
        if (!oldFile.isFile() || newFile.exists()) {
            return;
        }
        Files.createDirectories(newFile.toPath().getParent());
        Files.copy(oldFile.toPath(), newFile.toPath());
    }

    private void migrateLegacyArmorConfig() throws IOException {
        File oldFile = new File(getDataFolder(), "core/armor.yml");
        if (!oldFile.isFile()) {
            return;
        }
        YamlConfiguration oldConfig = new YamlConfiguration();
        try {
            oldConfig.load(oldFile);
        } catch (org.bukkit.configuration.InvalidConfigurationException exception) {
            throw new IOException("core/armor.yml contains invalid YAML.", exception);
        }
        for (String piece : java.util.List.of("helmet", "chestplate", "leggings", "boots")) {
            File newFile = new File(getDataFolder(), "mastery/armor/" + piece + ".yml");
            if (newFile.exists()) {
                continue;
            }
            YamlConfiguration migrated = new YamlConfiguration();
            org.bukkit.configuration.ConfigurationSection menu = oldConfig.getConfigurationSection("menu");
            if (menu != null) {
                copyConfigurationSection(menu, migrated, "menu");
            }
            String materialName = switch (piece) {
                case "helmet" -> "DIAMOND_HELMET";
                case "chestplate" -> "DIAMOND_CHESTPLATE";
                case "leggings" -> "DIAMOND_LEGGINGS";
                case "boots" -> "DIAMOND_BOOTS";
                default -> throw new IllegalStateException("Unknown armor piece: " + piece);
            };
            for (ArmorUpgrade upgrade : ArmorUpgrade.values()) {
                if (!ArmorMasteryMath.supports(materialName, upgrade)) {
                    continue;
                }
                org.bukkit.configuration.ConfigurationSection item =
                        oldConfig.getConfigurationSection("items." + upgrade.path());
                if (item != null) {
                    copyConfigurationSection(item, migrated, "items." + upgrade.path());
                }
            }
            Files.createDirectories(newFile.toPath().getParent());
            migrated.save(newFile);
        }
    }

    private void copyConfigurationSection(
            org.bukkit.configuration.ConfigurationSection source,
            YamlConfiguration destination,
            String destinationPath) {
        for (String key : source.getKeys(false)) {
            String path = destinationPath + "." + key;
            org.bukkit.configuration.ConfigurationSection child = source.getConfigurationSection(key);
            if (child != null) {
                copyConfigurationSection(child, destination, path);
            } else {
                destination.set(path, source.get(key));
            }
        }
    }

    private void saveResourceIfMissing(String resourcePath) {
        File destination = new File(getDataFolder(), resourcePath.replace('/', File.separatorChar));
        if (!destination.isFile()) {
            saveResource(resourcePath, false);
        }
    }

    private void migrateLegacyLanguageFile() {
        File legacyFile = new File(getDataFolder(), "lang/messages_es.yml");
        File localizedFile = new File(getDataFolder(), "lang/ES_es.yml");
        if (legacyFile.isFile() && !localizedFile.exists()) {
            try {
                Files.createDirectories(localizedFile.toPath().getParent());
                Files.move(legacyFile.toPath(), localizedFile.toPath());
            } catch (IOException exception) {
                throw new IllegalStateException(
                        "Could not migrate lang/messages_es.yml to lang/ES_es.yml.", exception);
            }
        }
    }
}
