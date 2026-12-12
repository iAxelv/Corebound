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
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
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
    void highlightsPlayerAndIslandNamesInPureWhite() {
        assertEquals("<#FFFFFF>Steve</#FFFFFF>", Messages.highlightReplacement("player", "Steve"));
        assertEquals("<#FFFFFF>MyIsland</#FFFFFF>", Messages.highlightReplacement("name", "MyIsland"));
        assertEquals("<#FFFFFF>MyIsland</#FFFFFF>", Messages.highlightReplacement("island", "MyIsland"));

        // Non-name keys, empty values, and already-tagged values stay untouched.
        assertEquals("100", Messages.highlightReplacement("amount", "100"));
        assertEquals("", Messages.highlightReplacement("player", ""));
        assertEquals("  ", Messages.highlightReplacement("player", "  "));
        assertEquals("<#FFC352>Steve", Messages.highlightReplacement("player", "<#FFC352>Steve"));
        assertEquals("Steve", Messages.highlightReplacement(null, "Steve"));

        Component amount = Messages.highlightComponent("amount", Component.text("100"));
        assertEquals(null, amount.color());
        Component player = Messages.highlightComponent("player", Component.text("Steve"));
        assertEquals(0xFFFFFF, player.color().value());
    }

    @Test
    void highlightedNameStaysWhiteInsideGradientWithoutSpillingToBody() {
        String template = "<gradient:#FF3D00:#FF9100:#FFC352>¡You invited "
                + Messages.highlightReplacement("name", "Steve") + " to your island!</gradient>";
        Component parsed = Messages.parse(template);

        assertEquals("¡You invited Steve to your island!",
                PlainTextComponentSerializer.plainText().serialize(parsed));

        List<TextComponent> leaves = new ArrayList<>();
        collectLeaves(parsed, leaves);
        int nameIndex = -1;
        for (int i = 0; i < leaves.size(); i++) {
            if ("Steve".equals(leaves.get(i).content())) {
                nameIndex = i;
            }
        }
        assertTrue(nameIndex >= 0, "highlighted name leaf not found");
        assertEquals(0xFFFFFF, leaves.get(nameIndex).color().value());
        // The text after the name must resume the gradient, not stay white.
        assertTrue(nameIndex + 1 < leaves.size(), "expected body text after the name");
        for (int i = nameIndex + 1; i < leaves.size(); i++) {
            assertFalse(leaves.get(i).color() != null && leaves.get(i).color().value() == 0xFFFFFF,
                    "body text after the name must not be white: " + leaves.get(i).content());
        }
    }

    @Test
    void replacesPlaceholdersInsideGradientBeforeParsing() {
        String template = " <#FF9100>✔ <gradient:#FF3D00:#FF9100:#FFC352>"
                + "¡Compraste %amount%x %item% por %price%!</gradient>";
        Component itemName = Messages.parse("<#FFC352>Diamante");
        Component formatted = Messages.formatTemplate(template, java.util.Map.of(
                "amount", Component.text(3),
                "item", itemName,
                "price", Component.text("100.00")));
        String plain = PlainTextComponentSerializer.plainText().serialize(formatted);

        assertEquals(" ✔ ¡Compraste 3x Diamante por 100.00!", plain);
        assertFalse(plain.contains("%amount%"));
        assertFalse(plain.contains("%item%"));
        assertFalse(plain.contains("%price%"));
    }

    @Test
    void formatTemplateKeepsBodyInGradientAndHighlightsNameWithoutSpilling() {
        String template = "<gradient:#FF3D00:#FFC352>Invited %name% to the island!</gradient>";
        Component formatted = Messages.formatTemplate(template,
                java.util.Map.of("name", Component.text("Steve")));

        assertEquals("Invited Steve to the island!",
                PlainTextComponentSerializer.plainText().serialize(formatted));

        List<TextComponent> leaves = new ArrayList<>();
        collectLeaves(formatted, leaves);
        int nameIndex = -1;
        for (int i = 0; i < leaves.size(); i++) {
            if ("Steve".equals(leaves.get(i).content())) {
                nameIndex = i;
            }
        }
        assertTrue(nameIndex >= 0, "highlighted name leaf not found");
        assertEquals(0xFFFFFF, leaves.get(nameIndex).color().value());
        assertTrue(nameIndex + 1 < leaves.size(), "expected body text after the name");
        for (int i = nameIndex + 1; i < leaves.size(); i++) {
            assertFalse(leaves.get(i).color() != null && leaves.get(i).color().value() == 0xFFFFFF,
                    "body text after the name must not be white: " + leaves.get(i).content());
        }
    }

    @Test
    void formatTemplateReplacesSellMessagePlaceholders() {
        String template = " <#FF9100>✔ <gradient:#FF3D00:#FF9100:#FFC352>"
                + "¡Vendiste %items% por %total% dinero!</gradient>";
        Component items = Component.text("3x Diamante, 1x Piedra");
        String plain = PlainTextComponentSerializer.plainText().serialize(
                Messages.formatTemplate(template, java.util.Map.of(
                        "items", items,
                        "total", Component.text("250.00"))));

        assertEquals(" ✔ ¡Vendiste 3x Diamante, 1x Piedra por 250.00 dinero!", plain);
    }

    @Test
    void formatTemplateWithoutReplacementsKeepsTemplateUnchanged() {
        Component formatted = Messages.formatTemplate("<gradient:#FFC352:#FF9100>Sold %amount%!</gradient>",
                java.util.Map.of());

        assertEquals("Sold %amount%!",
                PlainTextComponentSerializer.plainText().serialize(formatted));
    }

    private static void collectLeaves(Component component, List<TextComponent> leaves) {
        if (component instanceof TextComponent text && !text.content().isEmpty()) {
            leaves.add(text);
        }
        component.children().forEach(child -> collectLeaves(child, leaves));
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
