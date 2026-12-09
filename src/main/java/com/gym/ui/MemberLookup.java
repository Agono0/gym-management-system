package com.gym.ui;

import com.gym.model.Customer;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class MemberLookup {

    private MemberLookup() {
    }

    public static Optional<Customer> resolve(String query, List<Customer> customers) {
        String text = query == null ? "" : query.trim();
        if (text.isEmpty() || customers == null || customers.isEmpty()) {
            return Optional.empty();
        }
        Optional<Customer> byId = byMemberId(text, customers);
        if (byId.isPresent()) {
            return byId;
        }
        Optional<Customer> byPhone = byPhone(text, customers);
        if (byPhone.isPresent()) {
            return byPhone;
        }
        return byName(text, customers);
    }

    static Optional<Customer> byMemberId(String text, List<Customer> customers) {
        String digits = text.replaceFirst("(?i)^m-?", "");
        if (digits.equals(text) && text.length() > 6) {
            return Optional.empty();
        }
        if (!digits.matches("\\d{1,6}")) {
            return Optional.empty();
        }
        int id = Integer.parseInt(digits);
        for (Customer customer : customers) {
            if (customer.getId() == id) {
                return Optional.of(customer);
            }
        }
        return Optional.empty();
    }

    static Optional<Customer> byPhone(String text, List<Customer> customers) {
        String wanted = digitsOf(text);
        if (wanted.length() < 7) {
            return Optional.empty();
        }
        for (Customer customer : customers) {
            String stored = digitsOf(customer.getPhone());
            if (!stored.isEmpty() && (stored.equals(wanted) || stored.endsWith(wanted)
                    || wanted.endsWith(stored))) {
                return Optional.of(customer);
            }
        }
        return Optional.empty();
    }

    static Optional<Customer> byName(String text, List<Customer> customers) {
        String wanted = text.toLowerCase(Locale.ROOT);
        for (Customer customer : customers) {
            String name = customer.getFullName();
            if (name != null && name.toLowerCase(Locale.ROOT).contains(wanted)) {
                return Optional.of(customer);
            }
        }
        return Optional.empty();
    }

    public static boolean idMatches(Customer customer, String digits, String lowered) {
        String bare = digits.replaceFirst("^0+", "");
        String id = String.valueOf(customer.getId());
        return id.equals(bare) || id.contains(bare)
                || String.format("m-%04d", customer.getId()).contains(lowered);
    }

    private static String digitsOf(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder digits = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            }
        }
        return digits.toString();
    }
}
