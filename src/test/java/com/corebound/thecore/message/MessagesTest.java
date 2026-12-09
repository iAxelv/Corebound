package com.corebound.thecore.message;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.corebound.thecore.config.ConfigFiles;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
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

    @Test
    void parsesMiniMessageAndKeepsUnknownAngleBracketText() {
        String plain = PlainTextComponentSerializer.plainText().serialize(
                Messages.parse("<green>Your island <white><name><green> is ready. <create|home>"));

        assertEquals("Your island <name> is ready. <create|home>", plain);
        assertEquals(
                "<name> <owner name> <new name> <nuevo nombre> <jugador>",
                PlainTextComponentSerializer.plainText().serialize(Messages.parse(
                        "<green><name> <owner name> <new name> <nuevo nombre> <jugador>")));
    }

    @Test
    void keepsSupportingLegacyColorCodes() {
        assertEquals(
                "<reset><green>Hello <bold>world <reset><#12AB34><reset>!",
                Messages.legacyToMiniMessage("&aHello &lworld &#12AB34&r!"));
    }

    @Test
    void disablesItalicByDefaultButKeepsExplicitItalic() {
        assertFalse(hasItalic(Messages.parse("<green>Item name")));
        assertFalse(hasItalic(Messages.parse("&aItem &llore")));
        assertTrue(hasItalic(Messages.parse("<italic>Intentionally italic</italic>")));
    }

    private static boolean hasItalic(Component component) {
        return component.style().decoration(TextDecoration.ITALIC) == TextDecoration.State.TRUE
                || component.children().stream().anyMatch(MessagesTest::hasItalic);
    }
}
