package com.corebound.thecore.message;

import com.corebound.thecore.config.ConfigFiles;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

public final class Messages {
    private static final Set<String> SUPPORTED_LANGUAGES = Set.of("EN_en", "ES_es");
    private static final Pattern LEGACY_TRANSLATION_ENTRY =
            Pattern.compile("^  (\"[^\"]*\"): (\"[^\"]*\")$");
    private final File directory;
    private final JavaPlugin plugin;
    private YamlConfiguration messages;
    private Map<String, String> configurationTranslations = Map.of();
    private String language;

    public Messages(File directory, JavaPlugin plugin, String language) {
        this.directory = directory;
        this.plugin = plugin;
        reload(language);
    }

    public void reload(String language) {
        validateLanguage(language);
        File file = new File(directory, language + ".yml");
        migrateLegacyConfigTranslations(file);
        YamlConfiguration loaded = ConfigFiles.load(file);
        YamlConfiguration defaults = loadDefaults(language);
        loaded.setDefaults(defaults);
        Map<String, String> translatedValues = new HashMap<>();
        Object rawTranslations = defaults.get("config-translations");
        if (rawTranslations != null) {
            if (!(rawTranslations instanceof List<?> translations)) {
                throw new IllegalStateException("Invalid bundled config translations for " + language + ".");
            }
            for (int index = 0; index < translations.size(); index++) {
                Object entry = translations.get(index);
                if (!(entry instanceof Map<?, ?> translation)
                        || !(translation.get("source") instanceof String source)
                        || !(translation.get("translated") instanceof String translated)) {
                    throw new IllegalStateException(
                            "Invalid bundled config translation at entry " + index + " for " + language + ".");
                }
                translatedValues.put(source, translated);
            }
        }
        messages = loaded;
        configurationTranslations = Map.copyOf(translatedValues);
        this.language = language;
    }

    static void migrateLegacyConfigTranslations(File file) {
        if (!file.isFile()) {
            return;
        }
        try {
            String contents = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            String newline = contents.contains("\r\n") ? "\r\n" : contents.contains("\r") ? "\r" : "\n";
            String[] lines = contents.split("\\R", -1);
            StringBuilder migratedContents = new StringBuilder(contents.length());
            boolean inTranslations = false;
            boolean changed = false;
            for (int index = 0; index < lines.length; index++) {
                if (index > 0) {
                    migratedContents.append(newline);
                }
                String line = lines[index];
                if ("config-translations:".equals(line)) {
                    inTranslations = true;
                } else if (inTranslations && !line.isEmpty() && !Character.isWhitespace(line.charAt(0))) {
                    inTranslations = false;
                }
                if (inTranslations && line.startsWith("  \"")) {
                    Matcher entry = LEGACY_TRANSLATION_ENTRY.matcher(line);
                    if (!entry.matches()) {
                        throw new IllegalStateException(
                                "Could not migrate legacy config translations in " + file.getName() + ".");
                    }
                    migratedContents.append("  - source: ").append(entry.group(1))
                            .append(newline).append("    translated: ").append(entry.group(2));
                    changed = true;
                } else {
                    migratedContents.append(line);
                }
            }
            if (changed) {
                Files.writeString(file.toPath(), migratedContents, StandardCharsets.UTF_8);
            }
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Could not migrate config translations in " + file.getName() + ".", exception);
        }
    }

    public void localize(YamlConfiguration configuration) {
        if ("EN_en".equals(language) || configurationTranslations.isEmpty()) {
            return;
        }
        for (String path : configuration.getKeys(true)) {
            Object value = configuration.get(path);
            if (value instanceof String text) {
                configuration.set(path, configurationTranslations.getOrDefault(text, text));
            } else if (value instanceof List<?> values) {
                List<Object> translated = new ArrayList<>(values.size());
                for (Object entry : values) {
                    translated.add(entry instanceof String text
                            ? configurationTranslations.getOrDefault(text, text)
                            : entry);
                }
                configuration.set(path, translated);
            }
        }
    }

    public static void validateLanguage(String language) {
        if (!SUPPORTED_LANGUAGES.contains(language)) {
            throw new IllegalArgumentException(
                    "Unsupported language '" + language + "'. Supported languages: " + SUPPORTED_LANGUAGES + ".");
        }
    }

    private YamlConfiguration loadDefaults(String language) {
        validateLanguage(language);
        InputStream input = plugin.getResource("lang/" + language + ".yml");
        if (input == null) {
            throw new IllegalStateException("Bundled default messages are missing for " + language + ".");
        }
        try (InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load bundled default messages for " + language + ".", exception);
        }
    }

    public void send(CommandSender recipient, String key) {
        send(recipient, key, Map.of());
    }

    public void send(CommandSender recipient, String key, Map<String, String> replacements) {
        send(recipient, key, replacements, true);
    }

    public void sendWithoutPrefix(CommandSender recipient, String key, Map<String, String> replacements) {
        send(recipient, key, replacements, false);
    }

    private void send(
            CommandSender recipient, String key, Map<String, String> replacements, boolean includePrefix) {
        String prefix = includePrefix ? messages.getString("prefix", "") : "";
        String message = messages.getString(key);
        if (message == null) {
            throw new IllegalArgumentException("Missing localized message: " + key);
        }
        for (Map.Entry<String, String> replacement : replacements.entrySet()) {
            message = message.replace("<" + replacement.getKey() + ">", replacement.getValue());
            message = message.replace("%" + replacement.getKey() + "%", replacement.getValue());
        }
        recipient.sendMessage(LegacyComponentSerializer.legacyAmpersand().deserialize(prefix + message));
    }

    public String text(String key) {
        return PlainTextComponentSerializer.plainText().serialize(
                LegacyComponentSerializer.legacyAmpersand().deserialize(value(key)));
    }

    public String parseText(String message) {
        return PlainTextComponentSerializer.plainText().serialize(
                LegacyComponentSerializer.legacyAmpersand().deserialize(message));
    }

    public String legacy(String key) {
        String message = messages.getString(key);
        if (message == null) {
            throw new IllegalArgumentException("Missing localized message: " + key);
        }
        return message;
    }

    public String formatText(String key, Map<String, String> replacements) {
        String message = legacy(key);
        for (Map.Entry<String, String> replacement : replacements.entrySet()) {
            message = message.replace("%" + replacement.getKey() + "%", replacement.getValue());
        }
        return message;
    }

    public String colored(String key) {
        String message = messages.getString(key);
        if (message == null) {
            throw new IllegalArgumentException("Missing localized message: " + key);
        }
        return LegacyComponentSerializer.legacySection().serialize(
                LegacyComponentSerializer.legacyAmpersand().deserialize(message));
    }

    public Component component(String key) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(value(key));
    }

    public Component parseComponent(String message) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(message);
    }

    public Component format(String key, Map<String, Component> replacements) {
        Component formatted = component(key);
        for (Map.Entry<String, Component> replacement : replacements.entrySet()) {
            formatted = formatted.replaceText(TextReplacementConfig.builder()
                    .matchLiteral("%" + replacement.getKey() + "%")
                    .replacement(replacement.getValue())
                    .build());
        }
        return formatted;
    }

    private String value(String key) {
        String message = messages.getString(key);
        if (message == null) {
            throw new IllegalArgumentException("Missing localized message: " + key);
        }
        return message;
    }
}
