package com.corebound.thecore.island;

import com.corebound.thecore.TheCorePlugin;
import com.corebound.thecore.message.Messages;
import com.corebound.thecore.config.ConfigFiles;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

public final class IslandBankService {
    public interface PointsWallet {
        BigDecimal balance(UUID playerId) throws IOException;

        boolean withdraw(UUID playerId, BigDecimal amount) throws IOException;

        void deposit(UUID playerId, BigDecimal amount) throws IOException;

        String format(BigDecimal amount);
    }

    private final TheCorePlugin plugin;
    private final IslandBankRepository repository;
    private final IslandService islands;
    private final Messages messages;
    private final PointsWallet wallet;
    private final File configFile;
    private YamlConfiguration config;
    private ScheduledTask interestTask;

    public IslandBankService(
            TheCorePlugin plugin,
            IslandBankRepository repository,
            IslandService islands,
            Messages messages,
            PointsWallet wallet,
            File configFile) {
        this.plugin = plugin;
        this.repository = repository;
        this.islands = islands;
        this.messages = messages;
        this.wallet = wallet;
        this.configFile = configFile;
        reloadConfiguration();
        processInterest();
        scheduleInterest();
    }

    public void reloadConfiguration() {
        YamlConfiguration loaded = ConfigFiles.load(configFile, plugin.getResource("is/bank.yml"));
        messages.localize(loaded);
        BigDecimal percent = decimal(loaded, "interest-percent");
        int cycleMinutes = loaded.getInt("cycle-minutes", 0);
        int rows = loaded.getInt("rows", 0);
        if (percent.signum() < 0 || cycleMinutes < 1 || rows < 1 || rows > 6) {
            throw new IllegalArgumentException("Invalid island bank configuration in is/bank.yml.");
        }
        config = loaded;
        scheduleInterest();
    }

    public YamlConfiguration config() {
        return config;
    }

    public IslandBankRepository.Bank bank(IslandData island) {
        return repository.bank(island.index(), System.currentTimeMillis());
    }

    public BigDecimal balance(IslandData island) {
        return bank(island).balance();
    }

    public String format(BigDecimal amount) {
        return wallet.format(amount);
    }

    public List<IslandBankRepository.Transaction> transactions(IslandData island) {
        return repository.transactions(island.index());
    }

    public BigDecimal walletBalance(UUID playerId) throws IOException {
        return wallet.balance(playerId);
    }

    public long nextInterestAt(IslandData island) {
        long cycleMillis = cycleMillis();
        return bank(island).interestWindowStart() + cycleMillis;
    }

    public boolean transfer(Player player, IslandData island, boolean deposit, BigDecimal amount) {
        return transfer(player, island, deposit, amount, false);
    }

    public boolean transferAdmin(Player player, IslandData island, boolean deposit, BigDecimal amount) {
        if (!player.hasPermission("thecore.admin")) {
            messages.send(player, "admin-no-permission");
            return false;
        }
        return transfer(player, island, deposit, amount, true);
    }

    private boolean transfer(Player player, IslandData island, boolean deposit, BigDecimal amount, boolean admin) {
        IslandPermission permission = deposit ? IslandPermission.BANK_DEPOSIT : IslandPermission.BANK_WITHDRAW;
        if (!admin && !island.hasPermission(player.getUniqueId(), permission)) {
            messages.send(player, "island-permission-denied");
            return false;
        }
        if (amount == null || amount.signum() <= 0) {
            messages.send(player, "bank-invalid-amount");
            return false;
        }
        amount = amount.setScale(2, java.math.RoundingMode.HALF_UP);
        if (amount.signum() <= 0) {
            messages.send(player, "bank-invalid-amount");
            return false;
        }
        try {
            if (deposit) {
                if (!wallet.withdraw(player.getUniqueId(), amount)) {
                    messages.send(player, "bank-insufficient-wallet");
                    return false;
                }
                try {
                    repository.deposit(island.index(), amount, System.currentTimeMillis(), player.getName());
                } catch (IOException exception) {
                    wallet.deposit(player.getUniqueId(), amount);
                    throw exception;
                }
                messages.send(player, "bank-deposit-success", Map.of("amount", format(amount)));
            } else {
                long withdrawnAt = System.currentTimeMillis();
                if (!repository.withdraw(island.index(), amount, withdrawnAt, player.getName())) {
                    messages.send(player, "bank-insufficient-bank");
                    return false;
                }
                try {
                    wallet.deposit(player.getUniqueId(), amount);
                } catch (IOException exception) {
                    repository.rollbackWithdrawal(island.index(), amount, withdrawnAt, player.getName());
                    throw exception;
                }
                messages.send(player, "bank-withdraw-success", Map.of("amount", format(amount)));
            }
            return true;
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE, "Could not complete bank transfer for " + player.getName(), exception);
            messages.send(player, "bank-transfer-failed");
            return false;
        }
    }

    public void processInterest() {
        long now = System.currentTimeMillis();
        BigDecimal percent = decimal(config, "interest-percent");
        long cycleMillis = cycleMillis();
        Map<Long, IslandData> islandsByIndex = islands.allIslands().stream()
                .collect(java.util.stream.Collectors.toMap(IslandData::index, island -> island));
        for (Map.Entry<Long, IslandBankRepository.Bank> entry : repository.all().entrySet()) {
            try {
                IslandBankRepository.InterestResult result = repository.accrueInterest(
                        entry.getKey(), percent, cycleMillis, now);
                if (result.accrued().signum() > 0) {
                    IslandData island = islandsByIndex.get(entry.getKey());
                    if (island != null) {
                        broadcastInterest(island, result.accrued());
                    }
                }
            } catch (IOException exception) {
                plugin.getLogger().log(Level.SEVERE,
                        "Could not save bank interest for island index " + entry.getKey(), exception);
            }
        }
    }

    public void flush() throws IOException {
        repository.flush();
    }

    private void broadcastInterest(IslandData island, BigDecimal amount) {
        Set<UUID> members = new HashSet<>(island.members().keySet());
        members.add(island.owner());
        for (UUID member : members) {
            Player player = Bukkit.getPlayer(member);
            if (player != null) {
                player.getScheduler().run(plugin,
                        task -> messages.send(player, "bank-interest-earned", Map.of("amount", format(amount))),
                        null);
            }
        }
    }

    private void scheduleInterest() {
        if (interestTask != null) {
            interestTask.cancel();
        }
        if (!plugin.isEnabled() || config == null) {
            return;
        }
        long intervalTicks = Math.max(20L, Math.min(20L * 60L,
                cycleMillis() / 50L));
        interestTask = plugin.getServer().getGlobalRegionScheduler().runAtFixedRate(
                plugin, task -> processInterest(), intervalTicks, intervalTicks);
    }

    private long cycleMillis() {
        return config.getLong("cycle-minutes", 60) * 60_000L;
    }

    private BigDecimal decimal(YamlConfiguration source, String path) {
        Object value = source.get(path);
        try {
            return new BigDecimal(value == null ? "" : value.toString());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Invalid decimal value for " + path + " in is/bank.yml.", exception);
        }
    }
}
