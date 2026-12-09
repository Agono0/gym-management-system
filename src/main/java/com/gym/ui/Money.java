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

    public static String currency() {
        return SettingsService.get().currencyCode();
    }
}
