package com.corebound.thecore.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ConfigFilesTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void loadsSpanishLanguageYamlWithoutEmptyConfigurationPaths() throws IOException, ReflectiveOperationException {
        Path languageFile = temporaryDirectory.resolve("ES_es.yml");
        try (InputStream resource = getClass().getResourceAsStream("/lang/ES_es.yml")) {
            assertNotNull(resource);
            Files.copy(resource, languageFile);
        }

        assertNotNull(ConfigFiles.class.getMethod("load", File.class).invoke(null, languageFile.toFile()));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/lang/EN_en.yml",
            "/lang/ES_es.yml",
            "/core/astral_tree.yml",
            "/core/battery.yml",
            "/core/condenser.yml",
            "/core/core.yml",
            "/core/core_menu.yml",
            "/core/core_upgrades.yml",
            "/core/crop_generator.yml",
            "/mastery/pickaxes.yml",
            "/mastery/hoes.yml",
            "/mastery/axes.yml",
            "/mastery/shovels.yml",
            "/mastery/swords.yml",
            "/mastery/armor/helmet.yml",
            "/mastery/armor/chestplate.yml",
            "/mastery/armor/leggings.yml",
            "/mastery/armor/boots.yml",
            "/core/pylons.yml",
            "/is/bank.yml",
            "/is/is_members.yml",
            "/is/is_perms.yml",
            "/is/is_settings.yml"
    })
    void loadsBundledMessageYaml(String resource) throws IOException {
        Path file = temporaryDirectory.resolve(Path.of(resource).getFileName());
        try (InputStream input = getClass().getResourceAsStream(resource)) {
            assertNotNull(input, resource);
            Files.copy(input, file);
        }

        YamlConfiguration configuration = ConfigFiles.load(file.toFile());

        assertFalse(configuration.getKeys(true).isEmpty(), resource);
    }
}
