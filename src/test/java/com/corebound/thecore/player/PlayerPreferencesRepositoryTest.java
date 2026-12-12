package com.corebound.thecore.player;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlayerPreferencesRepositoryTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void defaultsMissingPlayersToEnabledAndLoadsStoredValues() throws Exception {
        UUID disabled = UUID.randomUUID();
        UUID unknown = UUID.randomUUID();
        Path file = temporaryDirectory.resolve("preferences.yml");
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("players." + disabled + ".tpa-enabled", false);
        yaml.save(file.toFile());

        PlayerPreferencesRepository repository = new PlayerPreferencesRepository(file.toFile(), null);

        assertFalse(repository.isTpaEnabled(disabled));
        assertTrue(repository.isTpaEnabled(unknown));
    }

    @Test
    void flushKeepsLoadedValuesOnDisk() throws Exception {
        UUID disabled = UUID.randomUUID();
        Path file = temporaryDirectory.resolve("preferences.yml");
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("players." + disabled + ".tpa-enabled", false);
        yaml.save(file.toFile());

        PlayerPreferencesRepository repository = new PlayerPreferencesRepository(file.toFile(), null);
        repository.flush();

        assertTrue(Files.readString(file).contains(disabled.toString()));
        PlayerPreferencesRepository reloaded = new PlayerPreferencesRepository(file.toFile(), null);
        assertFalse(reloaded.isTpaEnabled(disabled));
    }
}
