package com.gym.ui;

import java.math.BigDecimal;
import java.util.Locale;

/**
 * The app's money format.
 *
 * <p>Every figure the app shows goes through here, so the currency lives in one place: change
 * {@link #CURRENCY} and every screen, receipt, report and ledger follows. The number keeps the
 * format it already had (two decimals, thousands grouping); only the marker in front of it is
 * decided here, so an amount reads {@code EGP 1,250.00}.
 *
 * <p>A screen that shows a currency marker without an amount (a unit label, a tender pad button)
 * asks {@link #currency()} for the marker instead of writing one.
 */
public final class Money {

    /** The currency marker the app shows in front of every amount. */
    public static final String CURRENCY = "EGP";

    private Money() {
    }

    /**
     * Formats an amount with the app's currency marker.
     *
     * @param amount the amount, {@code null} reads as zero
     * @return the amount as {@code EGP 1,250.00}
     */
    public static String format(BigDecimal amount) {
        return String.format(Locale.ROOT, CURRENCY + " %,.2f",
                amount == null ? BigDecimal.ZERO : amount);
    }

    /**
     * Formats an amount with the app's currency marker.
     *
     * @param amount the amount
     * @return the amount as {@code EGP 1,250.00}
     */
    public static String format(double amount) {
        return format(BigDecimal.valueOf(amount));
    }

    /**
     * Returns the currency marker on its own, for copy that carries its own number.
     *
     * @return the marker, {@code EGP}
     */
    public static String currency() {
        return CURRENCY;
    }
}
