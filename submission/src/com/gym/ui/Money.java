package com.gym.ui;

import com.gym.settings.SettingsRegistry;
import com.gym.settings.SettingsService;
import java.math.BigDecimal;
import java.util.Locale;

/**
 * The app's money format.
 *
 * <p>Every figure the app shows goes through here, so the currency lives in one place: it is the
 * admin's setting ({@link SettingsRegistry#CURRENCY_CODE}), whose default is
 * {@link #CURRENCY}, so every screen, receipt, report and ledger follows one value. The number keeps the
 * format it already had (two decimals, thousands grouping); only the marker in front of it is
 * decided here, so an amount reads {@code EGP 1,250.00}.
 *
 * <p>A screen that shows a currency marker without an amount (a unit label, a tender pad button)
 * asks {@link #currency()} for the marker instead of writing one.
 */
public final class Money {

    /**
     * The currency marker the app shipped with, and the default of the admin's
     * {@link SettingsRegistry#CURRENCY_CODE} setting. Code that needs the marker in force asks
     * {@link #currency()} instead of reading this.
     */
    public static final String CURRENCY = SettingsRegistry.DEFAULT_CURRENCY;

    private Money() {
    }

    /**
     * Formats an amount with the app's currency marker.
     *
     * @param amount the amount, {@code null} reads as zero
     * @return the amount as {@code EGP 1,250.00}
     */
    public static String format(BigDecimal amount) {
        return String.format(Locale.ROOT, currency() + " %,.2f",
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
     * Sums amounts exactly.
     *
     * <p>Money is BigDecimal end to end (DECISIONS 31), so a KPI total has to be the ledger total.
     * Adding amounts as double makes a sum that is exactly 30,600.00 come out as
     * 30,600.000000000007 and disagree with the rows it was added from.
     *
     * @param amounts the amounts to add; nulls are skipped
     * @return the exact total, zero for an empty collection
     */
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

    /**
     * The mean of amounts, rounded once here to the two decimals money is shown in.
     *
     * @param amounts the amounts to average; nulls are skipped
     * @return the mean, zero when there is nothing to average
     */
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

    /**
     * Returns the currency marker on its own, for copy that carries its own number.
     *
     * @return the marker, {@code EGP}
     */
    public static String currency() {
        return SettingsService.get().currencyCode();
    }
}
