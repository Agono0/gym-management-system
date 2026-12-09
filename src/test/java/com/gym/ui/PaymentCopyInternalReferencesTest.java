package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gym.exception.InvalidFieldException;
import com.gym.model.Payment;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class PaymentCopyInternalReferencesTest {

    private static final Path SOURCES = Path.of("src/main/java");

    private static final List<String> PAYMENT_SOURCES = List.of(
            "com/gym/dao/PaymentDao.java",
            "com/gym/model/Payment.java",
            "com/gym/controller/PaymentController.java",
            "com/gym/data/MembershipSales.java");

    private static final Pattern RULE_NUMBER = Pattern.compile("(?i)rule[\\s-]*\\d");

    private static final Pattern CODE_IDENTIFIER =
            Pattern.compile("\\b(customerId|membershipId|subscriptionId|sessionId|trainerId|"
                    + "availabilityId|paymentId|receiptNo)\\b");

    private static final Pattern STRING_LITERAL =
            Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");

    private static String withoutLineComments(String source) {
        StringBuilder out = new StringBuilder(source.length());
        for (String line : source.split("\n", -1)) {
            boolean inString = false;
            int cut = -1;
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (c == '\\' && inString) {
                    i++;
                    continue;
                }
                if (c == '"') {
                    inString = !inString;
                } else if (!inString && c == '/' && i + 1 < line.length()
                        && line.charAt(i + 1) == '/') {
                    cut = i;
                    break;
                }
            }
            out.append(cut >= 0 ? line.substring(0, cut) : line).append('\n');
        }
        String text = out.toString();
        return text.replaceAll("(?s)/\\*.*?\\*/", "");
    }

    private static List<String> literalsOf(String source) {
        List<String> values = new ArrayList<>();
        Matcher m = STRING_LITERAL.matcher(withoutLineComments(source));
        while (m.find()) {
            values.add(m.group(1));
        }
        return values;
    }

    @Test
    void noPaymentBundleValueNamesARule() {
        List<String> offenders = new ArrayList<>();
        for (Locale language : List.of(Locale.ENGLISH, Locale.forLanguageTag("ar"))) {
            ResourceBundle bundle = ResourceBundle.getBundle("com.gym.i18n.messages", language);
            for (String key : bundle.keySet()) {
                if (!key.startsWith("payment.")) {
                    continue;
                }
                String value = bundle.getString(key);
                if (RULE_NUMBER.matcher(value).find() || value.contains("\u0627\u0644\u0642\u0627\u0639\u062f\u0629")) {
                    offenders.add(language + " " + key + " = " + value);
                }
            }
        }
        assertTrue(offenders.isEmpty(),
                "operator copy must not name an internal rule number: " + offenders);
    }

    @Test
    void noPaymentMessageNamesARuleNumberOrACodeIdentifier() throws IOException {
        assertTrue(Files.isDirectory(SOURCES), "run from the module directory: " + SOURCES);
        List<String> offenders = new ArrayList<>();
        for (String relative : PAYMENT_SOURCES) {
            Path file = SOURCES.resolve(relative);
            assertTrue(Files.exists(file), "missing " + file);
            for (String literal : literalsOf(Files.readString(file, StandardCharsets.UTF_8))) {
                if (RULE_NUMBER.matcher(literal).find()) {
                    offenders.add(relative + " rule number in: " + literal);
                } else if (literal.contains(" ") && !literal.contains("=")
                        && CODE_IDENTIFIER.matcher(literal).find()) {
                    offenders.add(relative + " code identifier in: " + literal);
                }
            }
        }
        assertTrue(offenders.isEmpty(),
                "a refusal an operator reads must name the thing, not the rule or the field: "
                        + offenders);
    }

    @Test
    void aSecondLinkIsRefusedInPlainWords() {
        Payment payment = Payment.forMembership(7, 3, new java.math.BigDecimal("150.00"),
                com.gym.model.PaymentMethod.CASH, "2026-12-09", "REC-0001");
        InvalidFieldException refused = assertThrows(InvalidFieldException.class,
                () -> payment.setSessionId(4));
        String message = refused.getMessage();
        assertFalse(RULE_NUMBER.matcher(message).find(), message);
        assertFalse(message.contains("sessionId") || message.contains("membershipId"), message);
        assertTrue(message.contains("membership #3"), message);
        assertTrue(message.contains("session #4"), message);
    }

    @Test
    void aNonPositiveLinkIsRefusedInPlainWords() {
        Payment payment = new Payment();
        InvalidFieldException refused = assertThrows(InvalidFieldException.class,
                () -> payment.setMembershipId(0));
        String message = refused.getMessage();
        assertFalse(RULE_NUMBER.matcher(message).find(), message);
        assertFalse(message.contains("membershipId"), message);
        assertTrue(message.contains("membership"), message);
    }
}
