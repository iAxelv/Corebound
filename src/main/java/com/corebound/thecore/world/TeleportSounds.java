package com.corebound.thecore.world;

import com.corebound.thecore.TheCorePlugin;
import java.lang.reflect.Field;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

/**
 * Feedback sounds shared by every teleport handled through {@link TeleportService}.
 *
 * <p>Sounds are configured under {@code teleport.sounds} in config.yml and are heard only
 * by the teleporting player. A missing or invalid sound falls back to a default and is
 * reported once when the configuration is loaded (startup or {@code /core reload}).</p>
 */
public final class TeleportSounds {
    private static final String ROOT = "teleport.sounds.";
    private static final String DEFAULT_START = "BLOCK_NOTE_BLOCK_PLING";
    private static final String DEFAULT_SUCCESS = "ENTITY_ENDERMAN_TELEPORT";
    private static final String DEFAULT_CANCEL = "BLOCK_NOTE_BLOCK_BASS";
    private static final double DEFAULT_VOLUME = 0.8;
    private static final double DEFAULT_PITCH = 1.0;

    private final TheCorePlugin plugin;
    private final Set<String> warnedSounds = ConcurrentHashMap.newKeySet();
    private boolean enabled = true;
    private Sound startSound = Sound.BLOCK_NOTE_BLOCK_PLING;
    private Sound successSound = Sound.ENTITY_ENDERMAN_TELEPORT;
    private Sound cancelSound = Sound.BLOCK_NOTE_BLOCK_BASS;
    private float volume = (float) DEFAULT_VOLUME;
    private float pitch = (float) DEFAULT_PITCH;

    public TeleportSounds(TheCorePlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    /** Reloads {@code teleport.sounds.*} from config.yml. */
    public void reload() {
        FileConfiguration config = plugin.getConfig();
        enabled = config.getBoolean(ROOT + "enabled", true);
        volume = (float) setting(config, ROOT + "volume", DEFAULT_VOLUME, 0.0, 2.0);
        pitch = (float) setting(config, ROOT + "pitch", DEFAULT_PITCH, 0.5, 2.0);
        startSound = resolve(config, "start", DEFAULT_START);
        successSound = resolve(config, "success", DEFAULT_SUCCESS);
        cancelSound = resolve(config, "cancel", DEFAULT_CANCEL);
    }

    /** Plays the warmup start cue (only when a warmup actually begins). */
    public void playStart(Player player) {
        play(player, startSound);
    }

    /** Plays the completion cue after the player has been teleported. */
    public void playSuccess(Player player) {
        play(player, successSound);
    }

    /** Plays the cancellation cue when a pending teleport is dropped. */
    public void playCancel(Player player) {
        play(player, cancelSound);
    }

    private void play(Player player, Sound sound) {
        if (!enabled || sound == null || player == null || !player.isOnline()) {
            return;
        }
        player.playSound(player.getLocation(), sound, SoundCategory.PLAYERS, volume, pitch);
    }

    private Sound resolve(FileConfiguration config, String key, String fallbackName) {
        String path = ROOT + key;
        String configured = config.getString(path, fallbackName);
        Sound sound = parseSound(configured);
        if (sound != null) {
            return sound;
        }
        Sound fallback = parseSound(fallbackName);
        String warningKey = path + "=" + configured;
        if (warnedSounds.add(warningKey)) {
            plugin.getLogger().warning("Invalid sound '" + configured + "' at config.yml " + path
                    + "; using default '" + fallbackName + "'.");
        }
        return fallback == null ? Sound.UI_BUTTON_CLICK : fallback;
    }

    /**
     * Accepts both namespaced keys ({@code block.note_block.pling}) and
     * {@link Sound} constant names ({@code BLOCK_NOTE_BLOCK_PLING}).
     */
    private static Sound parseSound(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        String normalized = trimmed.toLowerCase(Locale.ROOT);
        if (normalized.startsWith("minecraft:")) {
            normalized = normalized.substring("minecraft:".length());
        }
        try {
            Sound byKey = Registry.SOUNDS.get(NamespacedKey.minecraft(normalized));
            if (byKey != null) {
                return byKey;
            }
        } catch (IllegalArgumentException exception) {
            // Not a valid namespaced key; try a Sound constant name below.
        }
        try {
            Field field = Sound.class.getField(trimmed.toUpperCase(Locale.ROOT));
            Object constant = field.get(null);
            return constant instanceof Sound sound ? sound : null;
        } catch (NoSuchFieldException | IllegalAccessException exception) {
            return null;
        }
    }

    private static double setting(
            FileConfiguration config, String path, double fallback, double min, double max) {
        double value = config.getDouble(path, fallback);
        return Double.isFinite(value) && value >= min && value <= max ? value : fallback;
    }
}
