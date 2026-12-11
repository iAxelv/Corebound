package com.corebound.thecore.island;

import com.corebound.thecore.format.DisplayNumberFormat;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.concurrent.TimeUnit;

public final class IslandBankMath {
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private IslandBankMath() {
    }

    public static BigDecimal half(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return amount.divide(BigDecimal.valueOf(2), 2, RoundingMode.DOWN).stripTrailingZeros();
    }

    public static BigDecimal interest(BigDecimal balance, BigDecimal percent) {
        if (balance == null || percent == null || balance.signum() <= 0 || percent.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return balance.multiply(percent).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    public static String format(BigDecimal value) {
        if (value == null || value.signum() == 0) {
            return "0";
        }
        return DisplayNumberFormat.format(value);
    }

    public static String remaining(long now, long nextAt) {
        long seconds = Math.max(0, TimeUnit.MILLISECONDS.toSeconds(Math.max(0, nextAt - now)));
        long minutes = seconds / 60;
        long remainder = seconds % 60;
        return minutes + "m " + remainder + "s";
    }
}
