package com.corebound.thecore.island;

import com.corebound.thecore.TheCorePlugin;
import com.corebound.thecore.config.ConfigFiles;
import com.corebound.thecore.message.Messages;
import java.io.File;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

public final class IslandSounds {
    private final TheCorePlugin plugin;
    private final Messages messages;
    private final File file;
    private YamlConfiguration settings;

    public IslandSounds(TheCorePlugin plugin, Messages messages) {
        this.plugin = plugin;
        this.messages = messages;
        file = plugin.getDataFolder().toPath().resolve("is/is_settings.yml").toFile();
        reload();
    }

    public void reload() {
        settings = ConfigFiles.load(file);
        messages.localize(settings);
    }

    public void play(Player player, String soundPath) {
        play(player, settings, soundPath);
    }

    public void play(Player player, YamlConfiguration config, String soundPath) {
        ConfigurationSection section = config.getConfigurationSection(soundPath);
        String configuredSound = section == null ? null : section.getString("sound");
        NamespacedKey soundKey = configuredSound == null ? null : NamespacedKey.fromString(configuredSound);
        Sound sound = soundKey == null ? null : Registry.SOUNDS.get(soundKey);
        if (section == null || sound == null) {
            plugin.getLogger().warning("Invalid or missing sound configured at is_settings.yml: "
                    + soundPath + ".sound");
            return;
        }

        float volume = (float) section.getDouble("volume", 1.0);
        float pitch = (float) section.getDouble("pitch", 1.0);
        player.playSound(player.getLocation(), sound, volume, pitch);
    }
}
