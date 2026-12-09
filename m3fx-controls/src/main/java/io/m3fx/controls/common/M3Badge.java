package io.m3fx.controls.common;

import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.css.PseudoClass;
import javafx.scene.control.Label;

@SuppressWarnings("this-escape")
public class M3Badge extends Label {

    private static final PseudoClass DOT = PseudoClass.getPseudoClass("dot");

    private static final PseudoClass TEXT = PseudoClass.getPseudoClass("text");

    private final IntegerProperty count = new SimpleIntegerProperty(this, "count", 0);

    private final StringProperty label = new SimpleStringProperty(this, "label", "");

    public M3Badge() {
        this(0);
    }

    public M3Badge(int count) {
        getStyleClass().add("m3-badge");
        setCount(count);
        countProperty().addListener((obs, oldV, newV) -> refreshText());
        labelProperty().addListener((obs, oldV, newV) -> refreshText());
        setMouseTransparent(true);
        setFocusTraversable(false);
        refreshText();
    }

    public M3Badge(String label) {
        this(0);
        setLabel(label);
    }

    public IntegerProperty countProperty() {
        return count;
    }

    public int getCount() {
        return count.get();
    }

    public void setCount(int count) {
        this.count.set(Math.max(0, count));
    }

    public StringProperty labelProperty() {
        return label;
    }

    public String getLabel() {
        return label.get();
    }

    public void setLabel(String label) {
        this.label.set(label == null ? "" : label.strip());
    }

    private void refreshText() {
        String text = getLabel();
        if (!text.isEmpty()) {
            pseudoClassStateChanged(TEXT, true);
            pseudoClassStateChanged(DOT, false);
            setText(text);
            setAccessibleText(text);
            return;
        }
        pseudoClassStateChanged(TEXT, false);
        int value = getCount();
        if (value <= 0) {
            setText("");
            pseudoClassStateChanged(DOT, true);
        } else {
            pseudoClassStateChanged(DOT, false);
            setText(value > 999 ? "999+" : String.valueOf(value));
        }
        setAccessibleText(value <= 0 ? "New notification" : value + " new notifications");
    }
}
