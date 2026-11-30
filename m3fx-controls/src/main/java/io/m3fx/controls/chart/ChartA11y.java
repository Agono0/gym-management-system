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

    static void install(Node node, Supplier<String> description, Observable... deps) {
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
}
