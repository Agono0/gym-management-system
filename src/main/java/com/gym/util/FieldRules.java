package com.gym.util;

import com.gym.exception.InvalidFieldException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;

public final class FieldRules {

    private FieldRules() {
    }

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

    public static void requireEmail(String email, String label) {
        if (email == null || email.trim().isEmpty()) {
            throw new InvalidFieldException(label + " is required");
        }
        if (!isEmail(email)) {
            throw new InvalidFieldException(label + " must be a valid e-mail address (got: "
                    + email.trim() + ")");
        }
    }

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

    public static void requireIsoDate(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new InvalidFieldException(label + " is required");
        }
        if (!isIsoDate(value)) {
            throw new InvalidFieldException(label + " must be in yyyy-MM-dd format (got: "
                    + value.trim() + ")");
        }
    }

    public static void requireOptionalIsoDate(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            return;
        }
        if (!isIsoDate(value)) {
            throw new InvalidFieldException(label + " must be in yyyy-MM-dd format (got: "
                    + value.trim() + ")");
        }
    }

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

    public static void requireIsoTime(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new InvalidFieldException(label + " is required");
        }
        if (!isIsoTime(value)) {
            throw new InvalidFieldException(label + " must be in HH:mm format (got: "
                    + value.trim() + ")");
        }
    }

    public static void requireNotBlank(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new InvalidFieldException(label + " is required");
        }
    }

    public static void requireNonNegative(BigDecimal value, String label) {
        if (value == null) {
            throw new InvalidFieldException(label + " is required");
        }
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidFieldException(label + " cannot be negative (got: "
                    + value.toPlainString() + ")");
        }
    }

    public static void requirePositive(BigDecimal value, String label) {
        if (value == null) {
            throw new InvalidFieldException(label + " is required");
        }
        if (value.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFieldException(label + " must be greater than zero (got: "
                    + value.toPlainString() + ")");
        }
    }

    public static void requireAtMostTwoDecimals(BigDecimal value, String label) {
        if (value != null && value.stripTrailingZeros().scale() > 2) {
            throw new InvalidFieldException(label + " can have at most 2 decimal places (got: "
                    + value.toPlainString() + ")");
        }
    }

    public static void requireNonNegative(int value, String label) {
        if (value < 0) {
            throw new InvalidFieldException(label + " cannot be negative (got: " + value + ")");
        }
    }

    public static void requirePositive(int value, String label) {
        if (value <= 0) {
            throw new InvalidFieldException(label + " must be greater than zero (got: " + value + ")");
        }
    }
}
