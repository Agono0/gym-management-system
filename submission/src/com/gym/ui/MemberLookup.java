package com.gym.ui;

import com.gym.model.Customer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class MemberLookup {

    private MemberLookup() {
    }

    public static Optional<Customer> resolve(String query, List<Customer> customers) {
        List<Customer> matches = resolveAll(query, customers);
        return matches.size() == 1 ? Optional.of(matches.get(0)) : Optional.empty();
    }

    public static List<Customer> resolveAll(String query, List<Customer> customers) {
        String text = query == null ? "" : query.trim();
        if (text.isEmpty() || customers == null || customers.isEmpty()) {
            return List.of();
        }
        List<Customer> matches = new ArrayList<>(byMemberId(text, customers));
        if (matches.isEmpty()) {
            matches.addAll(byPhone(text, customers));
        }
        if (matches.isEmpty()) {
            matches.addAll(byName(text, customers));
        }
        return matches;
    }

    static List<Customer> byMemberId(String text, List<Customer> customers) {
        String digits = text.replaceFirst("(?i)^m-?", "");
        if (digits.equals(text) && text.length() > 6) {
            return List.of();
        }
        if (!digits.matches("\\d{1,6}")) {
            return List.of();
        }
        int id = Integer.parseInt(digits);
        List<Customer> found = new ArrayList<>();
        for (Customer customer : customers) {
            if (customer.getId() == id) {
                found.add(customer);
            }
        }
        return found;
    }

    static List<Customer> byPhone(String text, List<Customer> customers) {
        String wanted = digitsOf(text);
        List<Customer> found = new ArrayList<>();
        if (wanted.length() < 7) {
            return found;
        }
        for (Customer customer : customers) {
            String stored = digitsOf(customer.getPhone());
            if (!stored.isEmpty() && (stored.equals(wanted) || stored.endsWith(wanted)
                    || wanted.endsWith(stored))) {
                found.add(customer);
            }
        }
        return found;
    }

    static List<Customer> byName(String text, List<Customer> customers) {
        String wanted = text.toLowerCase(Locale.ROOT);
        List<Customer> found = new ArrayList<>();
        for (Customer customer : customers) {
            String name = customer.getFullName();
            if (name != null && name.toLowerCase(Locale.ROOT).contains(wanted)) {
                found.add(customer);
            }
        }
        return found;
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
