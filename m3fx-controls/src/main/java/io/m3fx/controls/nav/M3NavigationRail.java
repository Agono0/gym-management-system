package io.m3fx.controls.nav;

import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import java.util.ArrayList;
import java.util.List;

/**
 * M3 navigation rail: a vertical column of destinations with an optional FAB and menu button.
 *
 * <p>See <a href="https://m3.material.io/components/navigation-rail/overview">M3 navigation
 * rail</a>. Width 80dp, surface color, secondary-container pill on the selected icon.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3NavigationRail extends VBox {

    private static final String HEADER_KEY = "m3fx.rail-header";

    private final IntegerProperty selectedIndex = new SimpleIntegerProperty(this, "selectedIndex", 0);
    private final ToggleGroup group = new ToggleGroup();
    private final VBox items = new VBox(4);

    /** Creates an empty navigation rail. */
    public M3NavigationRail() {
        getStyleClass().add("m3-navigation-rail");
        setAlignment(Pos.TOP_CENTER);
        // Spec: container width 80dp (md.comp.navigation-rail.container.width).
        setMinWidth(80);
        items.setAlignment(Pos.TOP_CENTER);
        items.managedProperty().bind(javafx.beans.binding.Bindings.isNotEmpty(items.getChildren()));
        items.visibleProperty().bind(javafx.beans.binding.Bindings.isNotEmpty(items.getChildren()));
        getChildren().add(items);
        selectedIndex.addListener((obs, oldV, newV) -> {
            int index = newV.intValue();
            int size = group.getToggles().size();
            if (index < 0 || index >= size) {
                // Out-of-range writes would leave the property inconsistent with the toggle
                // group; keep the last valid selection (or 0) instead.
                int fallback = oldV.intValue() >= 0 && oldV.intValue() < size ? oldV.intValue() : 0;
                if (fallback != index) {
                    selectedIndex.set(fallback); // refires this listener with a valid index
                }
                return;
            }
            selectInGroup(index);
        });
        // Radio-group style arrow navigation between destinations (wraps at the ends).
        addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            List<ToggleButton> buttons = destinationButtons();
            int count = buttons.size();
            if (count < 2 || isDisabled()) {
                return;
            }
            // UP/DOWN stay physical (the list is vertical); LEFT/RIGHT mirror in RTL for the
            // same reason as the horizontal navigation bar.
            boolean rtl = getEffectiveNodeOrientation()
                    == javafx.geometry.NodeOrientation.RIGHT_TO_LEFT;
            int target;
            switch (e.getCode()) {
                case UP, KP_UP -> target = Math.floorMod(anchor(buttons) - 1, count);
                case DOWN, KP_DOWN -> target = Math.floorMod(anchor(buttons) + 1, count);
                case LEFT, KP_LEFT -> target = Math.floorMod(anchor(buttons) + (rtl ? 1 : -1), count);
                case RIGHT, KP_RIGHT -> target = Math.floorMod(anchor(buttons) + (rtl ? -1 : 1), count);
                case HOME -> target = 0;
                case END -> target = count - 1;
                default -> {
                    return;
                }
            }
            e.consume();
            ToggleButton button = buttons.get(target);
            button.requestFocus();
            button.setSelected(true);
            setSelectedIndex(target);
        });
    }

    /** The destination buttons, in destination order. */
    private List<ToggleButton> destinationButtons() {
        List<ToggleButton> buttons = new ArrayList<>();
        for (javafx.scene.Node child : items.getChildren()) {
            if (child instanceof ToggleButton button) {
                buttons.add(button);
            }
        }
        return buttons;
    }

    /** Index to navigate from: the selected destination, else the focused one, else 0. */
    private int anchor(List<ToggleButton> buttons) {
        int selected = getSelectedIndex();
        if (selected >= 0 && selected < buttons.size()) {
            return selected;
        }
        javafx.scene.Node focusOwner = getScene() != null ? getScene().getFocusOwner() : null;
        for (int i = 0; i < buttons.size(); i++) {
            if (buttons.get(i) == focusOwner) {
                return i;
            }
        }
        return 0;
    }

    /**
     * Creates a rail with destinations.
     *
     * @param destinations destination list
     */
    public M3NavigationRail(List<M3NavDestination> destinations) {
        this();
        setDestinations(destinations);
    }

    /**
     * Sets the header node shown above the destinations (menu button or FAB).
     *
     * @param header header node, may be {@code null}
     */
    public void setHeader(Node header) {
        getChildren().removeIf(n -> n.getProperties().get(HEADER_KEY) == Boolean.TRUE);
        if (header != null) {
            header.getProperties().put(HEADER_KEY, Boolean.TRUE);
            getChildren().add(0, header);
        }
    }

    /**
     * Sets the destinations.
     *
     * @param destinations destination list
     */
    public void setDestinations(List<M3NavDestination> destinations) {
        items.getChildren().clear();
        if (destinations == null) {
            return;
        }
        for (int i = 0; i < destinations.size(); i++) {
            final int index = i;
            M3NavDestination dest = destinations.get(i);
            StackPane iconBox = new StackPane();
            iconBox.getStyleClass().add("m3-navigation-icon");
            // Spec: rail active indicator 56x32dp full shape.
            iconBox.setMinSize(56, 32);
            iconBox.setMaxSize(56, 32);
            Label label = new Label(dest.label());
            label.getStyleClass().add("m3-navigation-label");
            VBox cell = new VBox(iconBox, label);
            cell.setAlignment(Pos.CENTER);
            ToggleButton button = new ToggleButton("", cell);
            button.getStyleClass().add("m3-navigation-item");
            button.setToggleGroup(group);
            // M3: one destination is always active; re-select if the group deselects it.
            button.setOnAction(e -> {
                if (!button.isSelected()) {
                    button.setSelected(true);
                }
                setSelectedIndex(index);
            });
            Runnable syncIcon = () -> {
                boolean active = button.isSelected() || getSelectedIndex() == index;
                Node graphic =
                        active && dest.selectedIcon() != null
                                ? dest.selectedIcon().get()
                                : dest.icon().get();
                iconBox.getChildren().setAll(graphic == null ? new Region() : graphic);
            };
            button.selectedProperty().addListener((obs, oldV, newV) -> syncIcon.run());
            syncIcon.run();
            button.setAccessibleText(dest.label());
            items.getChildren().add(button);
        }
        selectInGroup(Math.min(getSelectedIndex(), group.getToggles().size() - 1));
    }

    /** Returns the selected index property. */
    public IntegerProperty selectedIndexProperty() {
        return selectedIndex;
    }

    /** Returns the selected index. */
    public int getSelectedIndex() {
        return selectedIndex.get();
    }

    /**
     * Sets the selected index.
     *
     * @param selectedIndex the new index
     */
    public void setSelectedIndex(int selectedIndex) {
        this.selectedIndex.set(selectedIndex);
    }

    private void selectInGroup(int index) {
        if (index >= 0 && index < group.getToggles().size()) {
            group.selectToggle(group.getToggles().get(index));
        }
    }
}
