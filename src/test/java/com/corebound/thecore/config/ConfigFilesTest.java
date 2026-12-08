package com.corebound.thecore.config;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
}
