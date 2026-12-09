package com.gym.util;

import com.gym.exception.ValidationException;

public final class PhoneUtil {

    public static final String EGYPT_MOBILE_PATTERN = "01[0125]\\d{8}";

    private PhoneUtil() {
    }

    public static boolean isValid(String phone) {
        return phone != null && phone.trim().matches(EGYPT_MOBILE_PATTERN);
    }

    public static void requireValid(String phone, String fieldLabel) throws ValidationException {
        String trimmed = phone == null ? "" : phone.trim();
        if (trimmed.isEmpty()) {
            throw new ValidationException(fieldLabel + " is required");
        }
        if (!trimmed.matches(EGYPT_MOBILE_PATTERN)) {
            throw new ValidationException(fieldLabel
                    + " must be a valid Egyptian mobile number: 11 digits starting with 010, 011, 012 or 015 (got: "
                    + trimmed + ")");
        }
    }
}
