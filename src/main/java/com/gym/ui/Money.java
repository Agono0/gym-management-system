package com.gym.ui;

import com.gym.settings.SettingsRegistry;
import com.gym.settings.SettingsService;
import java.math.BigDecimal;
import java.util.Locale;

public final class Money {

    public static final String CURRENCY = SettingsRegistry.DEFAULT_CURRENCY;

    private Money() {
    }

    public static String format(BigDecimal amount) {
        return String.format(Locale.ROOT, currency() + " %,.2f",
                amount == null ? BigDecimal.ZERO : amount);
    }

    public static String format(double amount) {
        return format(BigDecimal.valueOf(amount));
    }

    public static BigDecimal sum(Iterable<BigDecimal> amounts) {
        BigDecimal total = BigDecimal.ZERO;
        if (amounts != null) {
            for (BigDecimal amount : amounts) {
                if (amount != null) {
                    total = total.add(amount);
                }
            }
        }
        return total;
    }

    public static BigDecimal average(java.util.Collection<BigDecimal> amounts) {
        BigDecimal total = BigDecimal.ZERO;
        int count = 0;
        if (amounts != null) {
            for (BigDecimal amount : amounts) {
                if (amount != null) {
                    total = total.add(amount);
                    count++;
                }
            }
        }
        return count == 0 ? BigDecimal.ZERO
                : total.divide(BigDecimal.valueOf(count), 2, java.math.RoundingMode.HALF_UP);
    }

    public static String currency() {
        return SettingsService.get().currencyCode();
    }
}
