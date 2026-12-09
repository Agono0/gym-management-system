package io.m3fx.controls.fab;

import java.util.Locale;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import io.m3fx.controls.icon.M3Icon;
import javafx.scene.Node;
import javafx.scene.control.Button;

@SuppressWarnings("this-escape")
public class M3Fab extends Button {

    private final ObjectProperty<FabSize> size =
            new SimpleObjectProperty<>(this, "size", FabSize.MEDIUM);
    private final BooleanProperty extended = new SimpleBooleanProperty(this, "extended", false);

    static final double SMALL_SIZE = 40;
    static final double MEDIUM_SIZE = 56;
    static final double LARGE_SIZE = 96;
    static final double EXTENDED_HEIGHT = 56;
    static final double EXTENDED_MIN_WIDTH = 80;

    public M3Fab() {
        this(null, FabSize.MEDIUM);
    }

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
    }

    public static M3Fab extended(String text, Node graphic) {
        M3Fab fab = new M3Fab(graphic, FabSize.MEDIUM);
        fab.setText(text == null ? "" : text);
        fab.setExtended(true);
        return fab;
    }

    private String derivedText;
    private boolean accessibleTextOverridden;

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

    public ObjectProperty<FabSize> sizeProperty() {
        return size;
    }

    public FabSize getSize() {
        return size.get();
    }

    public void setSize(FabSize size) {
        FabSize old = this.size.get();
        this.size.set(size == null ? FabSize.MEDIUM : size);
        applySize(old, this.size.get());
    }

    public BooleanProperty extendedProperty() {
        return extended;
    }

    public boolean isExtended() {
        return extended.get();
    }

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
