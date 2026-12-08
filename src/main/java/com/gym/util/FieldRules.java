package com.gym.util;

import com.gym.exception.InvalidFieldException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;

/**
 * The value checks the model setters and the DAO guards both need, written once.
 *
 * <p>Before this class the same three checks lived in thirteen DAOs: an e-mail test, an ISO-8601
 * date test and a "money keeps two decimals" test, each copied per DAO. The setters need exactly
 * those checks, so they are collected here as static predicates and as {@code require...} helpers
 * that throw {@link InvalidFieldException}. The DAOs keep their own guards and messages: a DAO
 * answers with a checked {@code ValidationException} because a save failed, a setter answers with
 * an unchecked refusal because an assignment failed, and neither replaces the other.
 *
 * <p>The formats are the ones the rest of the project already uses (rules 9 and 6 of
 * {@code docs/UML.md}): {@code yyyy-MM-dd} for dates, {@code HH:mm} for times, and money as
 * {@link BigDecimal} with at most two decimal places.
 */
public final class FieldRules {

    private FieldRules() {
    }

    /**
     * True when the value looks like an e-mail address: exactly one {@code @}, a dot after it, no
     * spaces. The same test {@code CustomerDao}, {@code TrainerDao} and {@code AdministratorDao}
     * carry, kept deliberately loose because the project never sends mail.
     */
    public static boolean isEmail(String email) {
        if (email == null) {
            return false;
        }
        String trimmed = email.trim();
        int atPos = trimmed.indexOf('@');
        int dotPos = trimmed.lastIndexOf('.');
        boolean oneAtSign = atPos == trimmed.lastIndexOf('@');
        return oneAtSign && atPos > 0 && dotPos > atPos + 1 && dotPos < trimmed.length() - 1
                && !trimmed.contains(" ");
    }

    /**
     * Requires a non-blank value that passes {@link #isEmail(String)}.
     *
     * @throws InvalidFieldException when the value is missing or malformed
     */
    public static void requireEmail(String email, String label) {
        if (email == null || email.trim().isEmpty()) {
            throw new InvalidFieldException(label + " is required");
        }
        if (!isEmail(email)) {
            throw new InvalidFieldException(label + " must be a valid e-mail address (got: "
                    + email.trim() + ")");
        }
    }

    /** True when the value parses as an ISO-8601 local date, {@code yyyy-MM-dd}. */
    public static boolean isIsoDate(String value) {
        if (value == null || value.trim().isEmpty()) {
            return false;
        }
        try {
            LocalDate.parse(value.trim());
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    /**
     * Requires a {@code yyyy-MM-dd} date.
     *
     * @throws InvalidFieldException when the value is missing or malformed
     */
    public static void requireIsoDate(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new InvalidFieldException(label + " is required");
        }
        if (!isIsoDate(value)) {
            throw new InvalidFieldException(label + " must be in yyyy-MM-dd format (got: "
                    + value.trim() + ")");
        }
    }

    /** Requires an optional {@code yyyy-MM-dd} date: blank is allowed, a malformed value is not. */
    public static void requireOptionalIsoDate(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            return;
        }
        if (!isIsoDate(value)) {
            throw new InvalidFieldException(label + " must be in yyyy-MM-dd format (got: "
                    + value.trim() + ")");
        }
    }

    /** True when the value parses as an ISO-8601 local time, {@code HH:mm}. */
    public static boolean isIsoTime(String value) {
        if (value == null || value.trim().isEmpty()) {
            return false;
        }
        try {
            LocalTime.parse(value.trim());
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    /**
     * Requires an {@code HH:mm} time.
     *
     * @throws InvalidFieldException when the value is missing or malformed
     */
    public static void requireIsoTime(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new InvalidFieldException(label + " is required");
        }
        if (!isIsoTime(value)) {
            throw new InvalidFieldException(label + " must be in HH:mm format (got: "
                    + value.trim() + ")");
        }
    }

    /**
     * Requires a value that is present after trimming.
     *
     * @throws InvalidFieldException when the value is null, empty or only spaces
     */
    public static void requireNotBlank(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new InvalidFieldException(label + " is required");
        }
    }

    /**
     * Requires a money or rate value that is present and not negative.
     *
     * @throws InvalidFieldException when the value is null or below zero
     */
    public static void requireNonNegative(BigDecimal value, String label) {
        if (value == null) {
            throw new InvalidFieldException(label + " is required");
        }
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFieldException(label + " cannot be negative (got: "
                    + value.toPlainString() + ")");
        }
    }

    /**
     * Requires a money value above zero.
     *
     * @throws InvalidFieldException when the value is null or not positive
     */
    public static void requirePositive(BigDecimal value, String label) {
        if (value == null) {
            throw new InvalidFieldException(label + " is required");
        }
        if (value.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFieldException(label + " must be greater than zero (got: "
                    + value.toPlainString() + ")");
        }
    }

    /**
     * Money keeps at most two decimals: {@code PaymentDao} refuses a payment with more, so a price
     * with three would leave a remainder no payment is allowed to clear (rule 6).
     *
     * @throws InvalidFieldException when the value carries more than two decimal places
     */
    public static void requireAtMostTwoDecimals(BigDecimal value, String label) {
        if (value != null && value.stripTrailingZeros().scale() > 2) {
            throw new InvalidFieldException(label + " can have at most 2 decimal places (got: "
                    + value.toPlainString() + ")");
        }
    }

    /**
     * Requires a whole number of at least zero, such as an experience count or a frozen-day count.
     *
     * @throws InvalidFieldException when the value is negative
     */
    public static void requireNonNegative(int value, String label) {
        if (value < 0) {
            throw new InvalidFieldException(label + " cannot be negative (got: " + value + ")");
        }
    }

    /**
     * Requires a whole number above zero, such as an id or a slot capacity.
     *
     * @throws InvalidFieldException when the value is zero or negative
     */
    public static void requirePositive(int value, String label) {
        if (value <= 0) {
            throw new InvalidFieldException(label + " must be greater than zero (got: " + value + ")");
        }
    }
}
