package io.m3fx.controls.chart;

import java.util.function.Supplier;
import javafx.beans.Observable;
import javafx.scene.Node;

/**
 * Keeps a canvas-drawn chart's accessible text in sync with its data. Text written by the caller
 * always wins: once the accessible text differs from the last derived value, it is left alone.
 */
final class ChartA11y {

    private final Node node;
    private final Supplier<String> description;
    private String derived;
    private boolean overridden;

    private ChartA11y(Node node, Supplier<String> description) {
        this.node = node;
        this.description = description;
    }

    static Runnable install(Node node, Supplier<String> description, Observable... deps) {
        ChartA11y a = new ChartA11y(node, description);
        node.accessibleTextProperty().addListener((obs, o, n) -> {
            if (!java.util.Objects.equals(n, a.derived)) {
                a.overridden = true;
            }
        });
        for (Observable d : deps) {
            d.addListener(obs -> a.refresh());
        }
        a.refresh();
        return a::refresh;
    }

    private void refresh() {
        if (overridden) {
            return;
        }
        derived = description.get();
        node.setAccessibleText(derived);
    }

    /**
     * Translates a description fragment. Without an installed translator the English pattern is
     * used; arguments are preformatted strings, so number formatting never varies by JVM locale.
     */
    static String t(String key, String englishPattern, Object... args) {
        java.util.function.BiFunction<String, Object[], String> tr = M3ChartText.translator();
        if (tr != null) {
            String out = tr.apply(key, args);
            if (out != null) {
                return out;
            }
        }
        return new java.text.MessageFormat(englishPattern.replace("'", "''"), java.util.Locale.ROOT)
                .format(args);
    }

    static String num(double v) {
        return v == Math.rint(v) ? String.format("%.0f", v) : String.format("%.1f", v);
    }

    private static String clean(String s, String fallback) {
        return s == null || s.isBlank() ? fallback : s;
    }

    /** One sentence per series: name, point count, low, high and latest value. */
    static String describeSeries(String kindKey, String kindEnglish, java.util.List<M3DataSeries> series) {
        String kind = t(kindKey, kindEnglish);
        if (series.isEmpty()) {
            return t("chart.a11y.series.empty", "{0}, no data", kind);
        }
        StringBuilder sb = new StringBuilder(t("chart.a11y.series.header", "{0}, {1} series", kind,
                String.valueOf(series.size())));
        for (M3DataSeries s : series) {
            String name = clean(s.getName(), t("chart.a11y.series.defaultName", "Series"));
            sb.append(". ");
            if (s.getData().isEmpty()) {
                sb.append(t("chart.a11y.series.noPoints", "{0}: no points", name));
                continue;
            }
            double lo = Double.POSITIVE_INFINITY;
            double hi = Double.NEGATIVE_INFINITY;
            for (M3DataPoint pt : s.getData()) {
                lo = Math.min(lo, pt.getValue());
                hi = Math.max(hi, pt.getValue());
            }
            M3DataPoint last = s.getData().get(s.getData().size() - 1);
            sb.append(t("chart.a11y.series.points", "{0}: {1} points, low {2}, high {3}, latest {4}",
                    name, String.valueOf(s.getData().size()), num(lo), num(hi), num(last.getValue())));
        }
        return sb.toString();
    }
}
