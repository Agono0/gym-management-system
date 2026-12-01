package io.m3fx.controls.nav;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import java.util.ArrayList;
import java.util.List;

/**
 * M3 navigation drawer: modal and standard variants listing destinations with icons and labels.
 *
 * <p>See <a href="https://m3.material.io/components/navigation-drawer/overview">M3 navigation
 * drawer</a>. Standard drawers are always visible (360dp); modal drawers overlay content with a
 * scrim and are shown/hidden via {@link #setOpen(boolean)}.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3NavigationDrawer extends VBox {

    /** M3 navigation-drawer width token (dp). */
    private static final double DRAWER_WIDTH = 360.0;

    private final IntegerProperty selectedIndex = new SimpleIntegerProperty(this, "selectedIndex", 0);
    private final BooleanProperty modal = new SimpleBooleanProperty(this, "modal", false);
    private final BooleanProperty open = new SimpleBooleanProperty(this, "open", true);
    private final ToggleGroup group = new ToggleGroup();
    private final VBox items = new VBox(4);
    private final ScrollPane scrollPane = new ScrollPane(items);

    /** Creates a standard (always open) drawer. */
    public M3NavigationDrawer() {
        getStyleClass().add("m3-navigation-drawer");
        // M3 navigation-drawer width token: 360dp for both the standard and modal drawer.
        setMinWidth(DRAWER_WIDTH);
        setPrefWidth(DRAWER_WIDTH);
        setPadding(new Insets(12));
        setAlignment(Pos.TOP_LEFT);
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setStyle("-fx-background-color: transparent; -fx-padding: 0;");
        VBox.setVgrow(scrollPane, Priority.ALWAYS);
        getChildren().add(scrollPane);
        modalProperty().addListener((obs, oldV, isModal) ->
                pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("modal"), isModal));
        openProperty().addListener((obs, oldV, isOpen) -> {
            setVisible(isOpen);
            setManaged(isOpen);
        });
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
            // Keyboard activation matches the click behavior for modal drawers.
            if (isModal()) {
                setOpen(false);
            }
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
     * Creates a drawer with destinations.
     *
     * @param destinations destination list
     * @param modal {@code true} for a modal drawer
     */
    public M3NavigationDrawer(List<M3NavDestination> destinations, boolean modal) {
        this();
        setModal(modal);
        setDestinations(destinations);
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
            javafx.scene.layout.StackPane iconSlot = new javafx.scene.layout.StackPane();
            HBox row = new HBox(12);
            row.setAlignment(Pos.CENTER_LEFT);
            Label text = new Label(dest.label());
            row.getChildren().addAll(iconSlot, text);
            ToggleButton button = new ToggleButton("", row);
            button.getStyleClass().add("m3-drawer-item");
            button.setToggleGroup(group);
            button.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(row, Priority.ALWAYS);
            Runnable syncIcon = () -> {
                boolean active = button.isSelected() || getSelectedIndex() == index;
                Node graphic =
                        active && dest.selectedIcon() != null
                                ? dest.selectedIcon().get()
                                : dest.icon().get();
                iconSlot.getChildren().setAll(graphic == null ? new Region() : graphic);
            };
            button.selectedProperty().addListener((obs, oldV, newV) -> syncIcon.run());
            syncIcon.run();
            button.setOnAction(e -> {
                // M3: one destination is always active; re-select if the group deselects it.
                if (!button.isSelected()) {
                    button.setSelected(true);
                }
                setSelectedIndex(index);
                if (isModal()) {
                    setOpen(false);
                }
            });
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

    /** Returns the modal property. */
    public BooleanProperty modalProperty() {
        return modal;
    }

    /** Returns whether the drawer is modal. */
    public boolean isModal() {
        return modal.get();
    }

    /**
     * Sets modal mode.
     *
     * @param modal {@code true} for modal
     */
    public void setModal(boolean modal) {
        this.modal.set(modal);
    }

    /** Returns the open property (modal drawers). */
    public BooleanProperty openProperty() {
        return open;
    }

    /** Returns whether a modal drawer is open. */
    public boolean isOpen() {
        return open.get();
    }

    /**
     * Opens or closes a modal drawer.
     *
     * @param open {@code true} to open
     */
    public void setOpen(boolean open) {
        this.open.set(open);
    }

    private void selectInGroup(int index) {
        if (index >= 0 && index < group.getToggles().size()) {
            group.selectToggle(group.getToggles().get(index));
        }
    }
}
