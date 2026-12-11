package com.corebound.thecore.format;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Formats fractional values for display without changing their stored or calculated value. */
public final class DisplayNumberFormat {
    private static final int MAX_DECIMAL_PLACES = 2;

    private DisplayNumberFormat() {
    }

    public static String format(BigDecimal value) {
        return value.setScale(MAX_DECIMAL_PLACES, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

    public static String format(double value) {
        return format(BigDecimal.valueOf(value));
    }
}
