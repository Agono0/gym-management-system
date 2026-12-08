package io.m3fx.controls.common;

import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.css.PseudoClass;
import javafx.scene.control.Label;

/**
 * M3 badge: a small error-colored count, dot or short text label anchored to its parent
 * (typically an icon).
 *
 * <p>See <a href="https://m3.material.io/components/badges/overview">M3 badges</a> and
 * {@code BadgeTokens} (androidx.compose.material3, VERSION 41.1.19): the small badge is a 6dp
 * dot, the large badge is a 16dp container with label-small text in on-error on error.
 *
 * <p>Three modes, in precedence order:
 * <ul>
 *   <li>{@link #labelProperty() label} set to a non-blank string - a text badge (the large badge
 *       holding a word such as {@code v3}); the count is ignored while a label is set. M3 sizes
 *       the large badge for a short label; the spec caps it at four characters.
 *   <li>{@link #getCount() count} above zero - a count badge, {@code 999+} above 999.
 *   <li>otherwise - the 6dp dot ({@code :dot}).
 * </ul>
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3Badge extends Label {

    /** Dot mode: the small badge's 6dp container. */
    private static final PseudoClass DOT = PseudoClass.getPseudoClass("dot");

    /** Text mode: the large badge carrying a short label instead of a count. */
    private static final PseudoClass TEXT = PseudoClass.getPseudoClass("text");

    private final IntegerProperty count = new SimpleIntegerProperty(this, "count", 0);

    private final StringProperty label = new SimpleStringProperty(this, "label", "");

    /** Creates an empty (dot) badge. */
    public M3Badge() {
        this(0);
    }

    /**
     * Creates a badge with a count.
     *
     * @param count notification count (0 renders a dot)
     */
    public M3Badge(int count) {
        getStyleClass().add("m3-badge");
        setCount(count);
        countProperty().addListener((obs, oldV, newV) -> refreshText());
        labelProperty().addListener((obs, oldV, newV) -> refreshText());
        setMouseTransparent(true);
        setFocusTraversable(false);
        refreshText();
    }

    /**
     * Creates a text badge holding a short label such as {@code v3}.
     *
     * @param label the label text; blank falls back to dot mode
     */
    public M3Badge(String label) {
        this(0);
        setLabel(label);
    }

    /** Returns the count property. */
    public IntegerProperty countProperty() {
        return count;
    }

    /** Returns the count. */
    public int getCount() {
        return count.get();
    }

    /**
     * Sets the count; values above 999 render as {@code 999+}. The count is ignored while
     * {@link #getLabel()} is non-blank.
     *
     * @param count the new count
     */
    public void setCount(int count) {
        this.count.set(Math.max(0, count));
    }

    /** Returns the text-label property. */
    public StringProperty labelProperty() {
        return label;
    }

    /** Returns the text label, or the empty string when the badge shows a count or dot. */
    public String getLabel() {
        return label.get();
    }

    /**
     * Sets a short text label, making this a text (large) badge. Pass {@code null} or a blank
     * string to go back to count/dot mode. M3 sizes the large badge for a short label; keep it to
     * four characters.
     *
     * @param label the label text, or null/blank for count mode
     */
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
