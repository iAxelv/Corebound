package com.corebound.thecore.placeholder;

import java.util.Locale;

final class PlaceholderParameter {
    private PlaceholderParameter() {
    }

    static String normalize(String params) {
        String normalized = params.toLowerCase(Locale.ROOT);
        if (normalized.length() > 2 && normalized.startsWith("{") && normalized.endsWith("}")) {
            return normalized.substring(1, normalized.length() - 1);
        }
        return normalized;
    }
}
