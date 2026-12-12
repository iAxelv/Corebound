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
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

public final class Messages {
    private static final Set<String> SUPPORTED_LANGUAGES = Set.of("EN_en", "ES_es");
    // Replacement keys whose values are player/island/clan names. In chat messages they are
    // rendered in pure white so they stand out from the surrounding (often gradient) body.
    // formatText is deliberately excluded: it builds GUI/item strings whose templates
    // already style values, and there "name"/"target" are overloaded (cell/essence
    // display names, anomaly hit counts).
    private static final Set<String> NAME_KEYS = Set.of(
            "player", "name", "clan", "island", "island_name", "actor", "target", "sender",
            "owner", "member", "user", "inviter", "receiver", "killer", "victim");
    private static final String NAME_HIGHLIGHT_OPEN = "<#FFFFFF>";
    private static final String NAME_HIGHLIGHT_CLOSE = "</#FFFFFF>";
    private static final TextColor NAME_HIGHLIGHT_COLOR = TextColor.fromHexString("#FFFFFF");
    private static final Pattern LEGACY_TRANSLATION_ENTRY =
            Pattern.compile("^  (\"[^\"]*\"): (\"[^\"]*\")$");
    private static final Pattern LEGACY_BUKKIT_HEX = Pattern.compile(
            "&[xX]&([0-9a-fA-F])&([0-9a-fA-F])&([0-9a-fA-F])&([0-9a-fA-F])&([0-9a-fA-F])&([0-9a-fA-F])");
    private static final Pattern LEGACY_HEX = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final Pattern LEGACY_CODE = Pattern.compile("&([0-9a-fk-orA-FK-OR])");
    private static final Map<Character, String> LEGACY_TAGS = Map.ofEntries(
            Map.entry('0', "<black>"),
            Map.entry('1', "<dark_blue>"),
            Map.entry('2', "<dark_green>"),
            Map.entry('3', "<dark_aqua>"),
            Map.entry('4', "<dark_red>"),
            Map.entry('5', "<dark_purple>"),
            Map.entry('6', "<gold>"),
            Map.entry('7', "<gray>"),
            Map.entry('8', "<dark_gray>"),
            Map.entry('9', "<blue>"),
            Map.entry('a', "<green>"),
            Map.entry('b', "<aqua>"),
            Map.entry('c', "<red>"),
            Map.entry('d', "<light_purple>"),
            Map.entry('e', "<yellow>"),
            Map.entry('f', "<white>"),
            Map.entry('k', "<obfuscated>"),
            Map.entry('l', "<bold>"),
            Map.entry('m', "<strikethrough>"),
            Map.entry('n', "<underlined>"),
            Map.entry('o', "<italic>"),
            Map.entry('r', "<reset>"));
    private static final String LEGACY_COLOR_CODES = "0123456789abcdef";
    // Private-use-area characters used as temporary placeholder markers in formatTemplate.
    // Each marker must stay a single character so gradient tags (which split text per
    // character) cannot break it apart before the real component is substituted.
    private static final char MARKER_START = '\uE000';
    private static final MiniMessage MINI_MESSAGE = MiniMessage.builder()
            .strict(false)
            .build();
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
            String value = highlightReplacement(replacement.getKey(), replacement.getValue());
            message = message.replace("<" + replacement.getKey() + ">", value);
            message = message.replace("%" + replacement.getKey() + "%", value);
        }
        recipient.sendMessage(parse(prefix + message));
    }

    public String text(String key) {
        return PlainTextComponentSerializer.plainText().serialize(component(key));
    }

    public String parseText(String message) {
        return PlainTextComponentSerializer.plainText().serialize(parse(message));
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
        return LegacyComponentSerializer.legacySection().serialize(component(key));
    }

    public Component component(String key) {
        return parse(value(key));
    }

    public Component parseComponent(String message) {
        return parse(message);
    }

    public static Component parse(String message) {
        return MINI_MESSAGE.deserialize(legacyToMiniMessage(message))
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    static String legacyToMiniMessage(String message) {
        if (message == null || message.indexOf('&') < 0) {
            return message;
        }
        String translated = LEGACY_BUKKIT_HEX.matcher(message).replaceAll(match -> {
            StringBuilder hex = new StringBuilder(7).append('#');
            for (int group = 1; group <= 6; group++) {
                hex.append(match.group(group));
            }
            return "<reset><" + hex + ">";
        });
        translated = LEGACY_HEX.matcher(translated).replaceAll("<reset><#$1>");
        Matcher legacy = LEGACY_CODE.matcher(translated);
        StringBuilder result = new StringBuilder(translated.length());
        while (legacy.find()) {
            char code = Character.toLowerCase(legacy.group(1).charAt(0));
            String tag = LEGACY_TAGS.get(code);
            if (tag != null && LEGACY_COLOR_CODES.indexOf(code) >= 0) {
                tag = "<reset>" + tag;
            }
            legacy.appendReplacement(result, Matcher.quoteReplacement(tag == null ? legacy.group() : tag));
        }
        legacy.appendTail(result);
        return result.toString();
    }

    public Component format(String key, Map<String, Component> replacements) {
        return formatTemplate(value(key), replacements);
    }

    /**
     * Substitutes %placeholder% values in a raw MiniMessage template. Parsing the template
     * first splits its text into per-character components inside tags such as
     * &lt;gradient&gt;, so a component-level literal match (the previous approach) could no longer
     * find "%amount%" and the placeholder leaked into chat verbatim. Here each placeholder is
     * first swapped for a unique single-character marker on the raw template, which survives
     * that splitting, and the marker is then replaced with the real component.
     */
    static Component formatTemplate(String template, Map<String, Component> replacements) {
        if (template == null || replacements.isEmpty()) {
            return parse(template);
        }
        Map<Character, Component> marked = new HashMap<>();
        String raw = template;
        char marker = MARKER_START;
        for (Map.Entry<String, Component> replacement : replacements.entrySet()) {
            char token = marker++;
            Component value = highlightComponent(replacement.getKey(), replacement.getValue());
            marked.put(token, value == null ? Component.empty() : value);
            raw = raw.replace("%" + replacement.getKey() + "%", String.valueOf(token));
        }
        Component formatted = parse(raw);
        for (Map.Entry<Character, Component> entry : marked.entrySet()) {
            formatted = formatted.replaceText(TextReplacementConfig.builder()
                    .matchLiteral(String.valueOf(entry.getKey()))
                    .replacement(entry.getValue())
                    .build());
        }
        return formatted;
    }

    /**
     * Wraps a player/island name value in pure white so it stands out from the message
     * body. The closing tag keeps the rest of the sentence (including any surrounding
     * gradient) in its original color. Empty values and values that already carry
     * MiniMessage tags are returned unchanged.
     */
    static String highlightReplacement(String key, String value) {
        if (key == null || !NAME_KEYS.contains(key) || value == null || value.isBlank()
                || value.contains("<")) {
            return value;
        }
        return NAME_HIGHLIGHT_OPEN + value + NAME_HIGHLIGHT_CLOSE;
    }

    static Component highlightComponent(String key, Component value) {
        if (key == null || !NAME_KEYS.contains(key) || value == null) {
            return value;
        }
        return value.colorIfAbsent(NAME_HIGHLIGHT_COLOR);
    }

    private String value(String key) {
        String message = messages.getString(key);
        if (message == null) {
            throw new IllegalArgumentException("Missing localized message: " + key);
        }
        return message;
    }
}
