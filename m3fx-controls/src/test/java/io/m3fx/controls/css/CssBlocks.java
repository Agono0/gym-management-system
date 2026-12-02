package io.m3fx.controls.css;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Minimal CSS text reader for spec assertions on m3fx.css (no JavaFX toolkit needed). */
final class CssBlocks {
    private static final String CSS = load();

    private CssBlocks() {}

    private static String load() {
        try (InputStream in = CssBlocks.class.getResourceAsStream("/io/m3fx/css/m3fx.css")) {
            String s = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return s.replaceAll("(?s)/\\*.*?\\*/", "");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Declaration bodies of every rule whose comma-separated selector list contains selector. */
    static List<String> blocks(String selector) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("([^{}]+)\\{([^{}]*)\\}").matcher(CSS);
        while (m.find()) {
            for (String sel : m.group(1).split(",")) {
                if (sel.trim().equals(selector)) {
                    out.add(m.group(2));
                }
            }
        }
        return out;
    }

    /** Every selector in the sheet, one per entry of a comma-separated selector list. */
    static List<String> selectors() {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("([^{}]+)\\{([^{}]*)\\}").matcher(CSS);
        while (m.find()) {
            for (String sel : m.group(1).split(",")) {
                String trimmed = sel.trim();
                if (!trimmed.isEmpty()) {
                    out.add(trimmed);
                }
            }
        }
        return out;
    }

    /** Value of the last declaration of prop in the last rule for selector, or null. */
    static String value(String selector, String prop) {
        List<String> bs = blocks(selector);
        for (int i = bs.size() - 1; i >= 0; i--) {
            Matcher m = Pattern.compile("(?:^|;|\\s)" + Pattern.quote(prop) + "\\s*:\\s*([^;]+)").matcher(bs.get(i));
            String v = null;
            while (m.find()) {
                v = m.group(1).trim();
            }
            if (v != null) {
                return v;
            }
        }
        return null;
    }
}
