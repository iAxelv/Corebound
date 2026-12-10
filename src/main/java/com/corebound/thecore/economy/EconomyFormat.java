package com.corebound.thecore.economy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public final class EconomyFormat {
    private EconomyFormat() {
    }

    public static String format(BigDecimal amount) {
        DecimalFormat format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.GERMANY));
        format.setRoundingMode(RoundingMode.HALF_UP);
        return format.format(amount.setScale(2, RoundingMode.HALF_UP));
    }

    public static String compact(BigDecimal amount) {
        BigDecimal absolute = amount.abs();
        if (absolute.compareTo(BigDecimal.valueOf(1_000_000)) >= 0) {
            return compactUnit(amount, BigDecimal.valueOf(1_000_000), "M");
        }
        if (absolute.compareTo(BigDecimal.valueOf(1_000)) >= 0) {
            return compactUnit(amount, BigDecimal.valueOf(1_000), "k");
        }
        return amount.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private static String compactUnit(BigDecimal amount, BigDecimal divisor, String suffix) {
        BigDecimal scaled = amount.divide(divisor, 1, RoundingMode.HALF_UP).stripTrailingZeros();
        return scaled.toPlainString().replace('.', ',') + suffix;
    }
}
