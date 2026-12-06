package io.m3fx.controls.fab;

import java.util.Locale;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import io.m3fx.controls.icon.M3Icon;
import javafx.scene.Node;
import javafx.scene.control.Button;

/**
 * M3 floating action button: small/medium/large sizes plus an extended (icon + label) mode.
 *
 * <p>See <a href="https://m3.material.io/components/floating-action-button/overview">M3 FAB</a>.
 * Primary-container color, large shape, elevation level 3. Extended FABs show a text label next to
 * the icon.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3Fab extends Button {

    private final ObjectProperty<FabSize> size =
            new SimpleObjectProperty<>(this, "size", FabSize.MEDIUM);
    private final BooleanProperty extended = new SimpleBooleanProperty(this, "extended", false);

    /** Spec container size in px (md.comp.fab.primary.small.container: 40dp). */
    static final double SMALL_SIZE = 40;
    /** Spec container size in px (md.comp.fab.primary.container: 56dp) — the default FAB. */
    static final double MEDIUM_SIZE = 56;
    /** Spec container size in px (md.comp.fab.primary.large.container: 96dp). */
    static final double LARGE_SIZE = 96;
    /** Spec extended-FAB container height in px (md.comp.fab.extended.container: 56dp). */
    static final double EXTENDED_HEIGHT = 56;
    /** Spec extended-FAB minimum width in px (md.comp.fab.extended.container: 80dp). */
    static final double EXTENDED_MIN_WIDTH = 80;

    /** Creates a medium FAB. */
    public M3Fab() {
        this(null, FabSize.MEDIUM);
    }

    /**
     * Creates a FAB with a graphic and size.
     *
     * @param graphic the icon node
     * @param size the FAB size
     */
    public M3Fab(Node graphic, FabSize size) {
        super("", graphic);
        getStyleClass().add("m3-fab");
        setSize(size);
        sizeProperty().addListener((obs, oldV, newV) -> applySize(oldV, newV));
        extendedProperty().addListener((obs, oldV, isExtended) -> {
            if (isExtended) {
                if (!getStyleClass().contains("m3-fab-extended")) {
                    getStyleClass().add("m3-fab-extended");
                }
            } else {
                getStyleClass().remove("m3-fab-extended");
            }
            applySize(getSize(), getSize());
        });
        accessibleTextProperty().addListener((obs, oldV, newV) -> {
            if (!java.util.Objects.equals(newV, derivedText)) {
                accessibleTextOverridden = true;
            }
        });
        graphicProperty().addListener((obs, oldV, newV) -> deriveAccessibleText());
        textProperty().addListener((obs, oldV, newV) -> deriveAccessibleText());
        deriveAccessibleText();
        setFocusTraversable(true);
        // No press scale: M3 has no geometric squash on press. .m3-fab:pressed and
        // .m3-fab:armed already paint the on-primary-container 10% state layer over the
        // container, and the 0.97 this applied shrank the icon with it.
    }

    /**
     * Creates an extended FAB with icon and label.
     *
     * @param text label text
     * @param graphic icon node
     * @return the FAB
     */
    public static M3Fab extended(String text, Node graphic) {
        M3Fab fab = new M3Fab(graphic, FabSize.MEDIUM);
        fab.setText(text == null ? "" : text);
        fab.setExtended(true);
        return fab;
    }

    /** Last accessible text derived from the icon; a different caller value is never replaced. */
    private String derivedText;
    private boolean accessibleTextOverridden;

    /** An icon-only FAB announces its icon name; a visible label or caller text wins. */
    private void deriveAccessibleText() {
        if (accessibleTextOverridden) {
            return;
        }
        String derived = null;
        String label = getText();
        if ((label == null || label.isEmpty()) && getGraphic() instanceof M3Icon icon) {
            String name = icon.getSymbolName() != null ? icon.getSymbolName() : icon.getAccessibleText();
            if (name != null && !name.isEmpty() && !name.startsWith("unknown icon: ")) {
                derived = Character.toUpperCase(name.charAt(0)) + name.substring(1);
            }
        }
        derivedText = derived;
        setAccessibleText(derived);
    }

    /** Returns the size property. */
    public ObjectProperty<FabSize> sizeProperty() {
        return size;
    }

    /** Returns the size. */
    public FabSize getSize() {
        return size.get();
    }

    /**
     * Sets the size.
     *
     * @param size the new size
     */
    public void setSize(FabSize size) {
        FabSize old = this.size.get();
        this.size.set(size == null ? FabSize.MEDIUM : size);
        applySize(old, this.size.get());
    }

    /** Returns the extended property. */
    public BooleanProperty extendedProperty() {
        return extended;
    }

    /** Returns whether this is an extended FAB. */
    public boolean isExtended() {
        return extended.get();
    }

    /**
     * Sets extended mode (icon + label).
     *
     * @param extended {@code true} for extended
     */
    public void setExtended(boolean extended) {
        this.extended.set(extended);
    }

    private void applySize(FabSize oldV, FabSize newV) {
        if (oldV != null) {
            getStyleClass().remove("m3-fab-" + oldV.name().toLowerCase(Locale.ROOT));
        }
        if (newV != null && !getStyleClass().contains("m3-fab-" + newV.name().toLowerCase(Locale.ROOT))) {
            getStyleClass().add("m3-fab-" + newV.name().toLowerCase(Locale.ROOT));
        }
        if (isExtended()) {
            setMinSize(EXTENDED_MIN_WIDTH, EXTENDED_HEIGHT);
            setPrefSize(USE_COMPUTED_SIZE, EXTENDED_HEIGHT);
        } else if (newV == FabSize.SMALL) {
            setMinSize(SMALL_SIZE, SMALL_SIZE);
            setPrefSize(SMALL_SIZE, SMALL_SIZE);
        } else if (newV == FabSize.LARGE) {
            setMinSize(LARGE_SIZE, LARGE_SIZE);
            setPrefSize(LARGE_SIZE, LARGE_SIZE);
        } else {
            setMinSize(MEDIUM_SIZE, MEDIUM_SIZE);
            setPrefSize(MEDIUM_SIZE, MEDIUM_SIZE);
        }
    }
}
