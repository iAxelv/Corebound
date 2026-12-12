package com.corebound.thecore.home;

import com.corebound.thecore.TheCorePlugin;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Coordinates player homes: normalisation, the effective per-player limit and persistence.
 *
 * <p>The limit is sellable without code changes. For every player the service looks for the
 * highest granted permission {@code thecore.homes.limit.<n>} (from {@code homes.max-limit}
 * down to 2). Without such a permission the configured {@code homes.default-limit} applies.</p>
 */
public final class HomeService {
    private static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9_-]{1,16}");
    private static final String LIMIT_PERMISSION = "thecore.homes.limit.";

    private final TheCorePlugin plugin;
    private final HomeRepository repository;
    private int defaultLimit = 1;
    private int maxLimit = 10;

    public HomeService(TheCorePlugin plugin, HomeRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
        reloadConfiguration();
    }

    /** Reloads {@code homes.*} from config.yml. Limits above {@code max-limit} are not scanned. */
    public void reloadConfiguration() {
        defaultLimit = Math.max(0, plugin.getConfig().getInt("homes.default-limit", 1));
        maxLimit = Math.max(1, plugin.getConfig().getInt("homes.max-limit", 15));
    }

    public int defaultLimit() {
        return defaultLimit;
    }

    public int maxLimit() {
        return maxLimit;
    }

    /** Highest limit granted by {@code thecore.homes.limit.<n>}, or the configured default. */
    public int maxHomes(Player player) {
        if (player == null) {
            return defaultLimit;
        }
        for (int limit = maxLimit; limit >= 2; limit--) {
            if (player.hasPermission(LIMIT_PERMISSION + limit)) {
                return limit;
            }
        }
        return defaultLimit;
    }

    public List<String> homes(UUID playerId) {
        return new ArrayList<>(repository.homes(playerId).keySet());
    }

    public int homeCount(UUID playerId) {
        return repository.homes(playerId).size();
    }

    public Optional<HomeLocation> home(UUID playerId, String name) {
        if (name == null) {
            return Optional.empty();
        }
        return repository.home(playerId, normalize(name));
    }

    /**
     * Stores a home at {@code location}. An existing home is overwritten without consuming
     * capacity; a new home is rejected once the player reached their effective limit.
     */
    public SetResult setHome(Player player, String name, Location location) throws IOException {
        UUID playerId = player.getUniqueId();
        String normalized = normalize(name);
        boolean existed = repository.exists(playerId, normalized);
        if (!existed && repository.homes(playerId).size() >= maxHomes(player)) {
            return SetResult.LIMIT_REACHED;
        }
        repository.setHome(playerId, normalized, HomeLocation.fromLocation(location));
        return existed ? SetResult.UPDATED : SetResult.CREATED;
    }

    public boolean deleteHome(UUID playerId, String name) throws IOException {
        if (name == null) {
            return false;
        }
        return repository.remove(playerId, normalize(name));
    }

    public void flush() throws IOException {
        repository.flush();
    }

    public static boolean isValidName(String name) {
        return name != null && VALID_NAME.matcher(name).matches();
    }

    public static String normalize(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }

    public enum SetResult {
        CREATED,
        UPDATED,
        LIMIT_REACHED
    }
}
