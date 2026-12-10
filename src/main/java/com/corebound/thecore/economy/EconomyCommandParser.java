package com.corebound.thecore.economy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.regex.Pattern;

public final class EconomyCommandParser {
    private static final Pattern AMOUNT = Pattern.compile("(?:\\d+|\\d{1,3}(?:\\.\\d{3})+)(?:,\\d{1,2}|\\.\\d{1,2})?");
    private static final Pattern GROUPED_INTEGER = Pattern.compile("\\d{1,3}(?:\\.\\d{3})+");
    private EconomyCommandParser() { }

    public static BigDecimal amount(String input) {
        return parseAmount(input, false);
    }

    public static BigDecimal nonNegativeAmount(String input) {
        return parseAmount(input, true);
    }

    private static BigDecimal parseAmount(String input, boolean allowZero) {
        if (input == null || !AMOUNT.matcher(input).matches()) {
            throw new IllegalArgumentException("Invalid amount.");
        }
        String normalized = input;
        if (input.contains(",")) {
            normalized = input.replace(".", "").replace(',', '.');
        } else if (GROUPED_INTEGER.matcher(input).matches()) {
            normalized = input.replace(".", "");
        }
        BigDecimal value = new BigDecimal(normalized).setScale(2, RoundingMode.UNNECESSARY);
        if (value.signum() < 0 || (!allowZero && value.signum() == 0)) {
            throw new IllegalArgumentException("Amount must be positive.");
        }
        return value;
    }

    public static EconomyRepository.Change change(String input) {
        return switch (input.toLowerCase(Locale.ROOT)) {
            case "give" -> EconomyRepository.Change.GIVE;
            case "take" -> EconomyRepository.Change.TAKE;
            case "set" -> EconomyRepository.Change.SET;
            case "remove" -> EconomyRepository.Change.REMOVE;
            default -> throw new IllegalArgumentException("Unknown economy operation.");
        };
    }
}
