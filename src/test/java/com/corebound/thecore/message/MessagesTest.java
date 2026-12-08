package com.corebound.thecore.message;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.corebound.thecore.config.ConfigFiles;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MessagesTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void migratesLegacyTranslationKeysBeforeLoadingYaml() throws IOException, ReflectiveOperationException {
        Path languageFile = temporaryDirectory.resolve("ES_es.yml");
        Files.writeString(languageFile, """
                config-translations:
                  "&7A key with a period.": "&7Clave con punto."
                """);

        Messages.migrateLegacyConfigTranslations(languageFile.toFile());

        String migrated = Files.readString(languageFile);
        assertTrue(migrated.contains("  - source: \"&7A key with a period.\""));
        assertTrue(migrated.contains("    translated: \"&7Clave con punto.\""));
        assertNotNull(ConfigFiles.class.getMethod("load", File.class).invoke(null, languageFile.toFile()));
    }
}
