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

    static String num(double v) {
        return v == Math.rint(v) ? String.format("%.0f", v) : String.format("%.1f", v);
    }

    private static String clean(String s, String fallback) {
        return s == null || s.isBlank() ? fallback : s;
    }

    /** One sentence per series: name, point count, low, high and latest value. */
    static String describeSeries(String kind, java.util.List<M3DataSeries> series) {
        if (series.isEmpty()) {
            return kind + ", no data";
        }
        StringBuilder sb = new StringBuilder(kind).append(", ").append(series.size())
                .append(series.size() == 1 ? " series" : " series");
        for (M3DataSeries s : series) {
            sb.append(". ").append(clean(s.getName(), "Series")).append(": ");
            if (s.getData().isEmpty()) {
                sb.append("no points");
                continue;
            }
            double lo = Double.POSITIVE_INFINITY;
            double hi = Double.NEGATIVE_INFINITY;
            for (M3DataPoint pt : s.getData()) {
                lo = Math.min(lo, pt.getValue());
                hi = Math.max(hi, pt.getValue());
            }
            M3DataPoint last = s.getData().get(s.getData().size() - 1);
            sb.append(s.getData().size()).append(" points, low ").append(num(lo)).append(", high ")
                    .append(num(hi)).append(", latest ").append(num(last.getValue()));
        }
        return sb.toString();
    }
}
