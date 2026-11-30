package io.m3fx.controls.button;

import java.util.ArrayList;
import java.util.List;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.ListChangeListener;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;

/**
 * M3 Expressive button group: related buttons laid out as a connected set (2dp gap, only the
 * outer corners rounded) or as a standard set with a wider gap between buttons.
 *
 * <p>See <a href="https://m3.material.io/components/button-groups/overview">M3 button
 * groups</a> and {@code docs/SPEC_NOTES/button-group.md}. The group owns selection when
 * {@link SelectionMode} is not {@link SelectionMode#NONE}, so a screen does not have to wire a
 * {@link ToggleGroup} itself. Selection state rides on the buttons' own {@code :selected}
 * pseudo-class (see {@code PressableControl}), not on an extra style class.
 *
 * <p>Connected corner rounding is not mirrored for right-to-left layouts: JavaFX CSS cannot
 * flip per-corner radii, so an RTL screen should use the standard (non-connected) layout.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass()) - final, but javac does
// not honor ACC_FINAL for symbols from another module. This class's own overridable
// methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3ButtonGroup extends HBox {

    /** How the group treats selection; a group with {@code NONE} never marks a button. */
    public enum SelectionMode {
        /** Buttons act as plain actions; no button is ever marked selected. */
        NONE,
        /** Exactly one button is selected at a time. */
        SINGLE,
        /** Any number of buttons may be selected. */
        MULTI
    }

    /** Gap between buttons in the standard (non-connected) layout. */
    private static final double STANDARD_GAP = 8.0;

    /** Gap between buttons in the connected layout (M3 connected button group). */
    private static final double CONNECTED_GAP = 2.0;

    private final BooleanProperty connected = new SimpleBooleanProperty(this, "connected", true);
    private final ObjectProperty<SelectionMode> selectionMode =
            new SimpleObjectProperty<>(this, "selectionMode", SelectionMode.NONE);
    private final IntegerProperty selectedIndex = new SimpleIntegerProperty(this, "selectedIndex", -1);
    private final ToggleGroup toggleGroup = new ToggleGroup();

    private final ListChangeListener<Node> itemsListener = change -> {
        while (change.next()) {
            change.getRemoved().forEach(this::releaseButton);
            change.getAddedSubList().forEach(this::adoptButton);
        }
        refreshEdges();
        applyMode();
    };

    /** Creates an empty connected group. */
    public M3ButtonGroup() {
        this(new Node[0]);
    }

    /**
     * Creates a group holding the given buttons.
     *
     * @param items buttons (or any nodes) laid out in order
     */
    public M3ButtonGroup(Node... items) {
        getStyleClass().add("m3-button-group");
        setAlignment(Pos.CENTER_LEFT);
        toggleGroup.selectedToggleProperty().addListener(
                (obs, oldToggle, newToggle) -> selectedIndex.set(indexOf(newToggle)));
        addEventHandler(ActionEvent.ACTION, event -> {
            if (event.getTarget() instanceof M3Button button) {
                onButtonActivated(button);
            }
        });
        getChildren().addListener(itemsListener);
        if (items.length > 0) {
            getChildren().addAll(items);
        }
        connected.addListener((obs, oldValue, newValue) -> applyLayout());
        selectionMode.addListener((obs, oldValue, newValue) -> applyMode());
        applyLayout();
    }

    /**
     * Adds a button to the end of the group.
     *
     * @param button button to add
     * @return this group, for chaining
     */
    public M3ButtonGroup addButton(M3Button button) {
        getChildren().add(button);
        return this;
    }

    /** The buttons currently in the group, in order. */
    public List<M3Button> getButtons() {
        List<M3Button> buttons = new ArrayList<>();
        for (Node child : getChildren()) {
            if (child instanceof M3Button button) {
                buttons.add(button);
            }
        }
        return List.copyOf(buttons);
    }

    /** The buttons currently marked selected, in group order. */
    public List<M3Button> getSelectedButtons() {
        List<M3Button> selected = new ArrayList<>();
        for (M3Button button : getButtons()) {
            if (button.isSelected()) {
                selected.add(button);
            }
        }
        return List.copyOf(selected);
    }

    /** Whether the buttons share one connected outline (default true). */
    public BooleanProperty connectedProperty() {
        return connected;
    }

    /** Whether the buttons share one connected outline. */
    public boolean isConnected() {
        return connected.get();
    }

    /** Sets whether the buttons share one connected outline. */
    public void setConnected(boolean value) {
        this.connected.set(value);
    }

    /** How the group treats selection. */
    public ObjectProperty<SelectionMode> selectionModeProperty() {
        return selectionMode;
    }

    /** How the group treats selection. */
    public SelectionMode getSelectionMode() {
        return selectionMode.get();
    }

    /** Sets how the group treats selection. */
    public void setSelectionMode(SelectionMode mode) {
        this.selectionMode.set(mode == null ? SelectionMode.NONE : mode);
    }

    /** Index of the selected button (the most recent one in {@code MULTI}), or -1. */
    public IntegerProperty selectedIndexProperty() {
        return selectedIndex;
    }

    /** Index of the selected button, or -1 when none is selected. */
    public int getSelectedIndex() {
        return selectedIndex.get();
    }

    /**
     * Selects the button at {@code index}; -1 clears the selection.
     *
     * @param index index within {@link #getButtons()}, or -1
     */
    public void setSelectedIndex(int index) {
        List<M3Button> buttons = getButtons();
        int clamped = index < 0 || index >= buttons.size() ? -1 : index;
        if (getSelectionMode() == SelectionMode.SINGLE) {
            toggleGroup.selectToggle(clamped < 0 ? null : buttons.get(clamped));
            return;
        }
        for (int i = 0; i < buttons.size(); i++) {
            buttons.get(i).setSelected(i == clamped);
        }
        selectedIndex.set(clamped);
    }

    private int indexOf(Toggle toggle) {
        return toggle instanceof Node node ? getButtons().indexOf(node) : -1;
    }

    private void adoptButton(Node node) {
        node.getStyleClass().add("m3-button-group-item");
    }

    private void releaseButton(Node node) {
        node.getStyleClass().removeAll("m3-button-group-item", "first", "last");
        if (node instanceof M3Button button) {
            button.setToggleGroup(null);
            button.setSelected(false);
        }
    }

    /** Keeps {@link #getSelectedIndex()} honest for the modes the toggle group does not own. */
    private void onButtonActivated(M3Button button) {
        if (getSelectionMode() == SelectionMode.MULTI) {
            selectedIndex.set(getButtons().indexOf(button));
        }
    }

    private void applyLayout() {
        boolean isConnected = isConnected();
        setSpacing(isConnected ? CONNECTED_GAP : STANDARD_GAP);
        if (isConnected) {
            if (!getStyleClass().contains("connected")) {
                getStyleClass().add("connected");
            }
        } else {
            getStyleClass().remove("connected");
        }
        refreshEdges();
    }

    /** Pushes the selection mode onto every button and resets any stale selection. */
    private void applyMode() {
        SelectionMode mode = getSelectionMode();
        for (M3Button button : getButtons()) {
            switch (mode) {
                case SINGLE -> {
                    button.setToggleable(true);
                    button.setToggleGroup(toggleGroup);
                }
                case MULTI -> {
                    button.setToggleGroup(null);
                    button.setToggleable(true);
                }
                default -> {
                    button.setToggleGroup(null);
                    button.setToggleable(false);
                    button.setSelected(false);
                }
            }
        }
        if (mode != SelectionMode.SINGLE) {
            toggleGroup.selectToggle(null);
            selectedIndex.set(mode == SelectionMode.MULTI ? selectedIndex.get() : -1);
            if (getSelectedButtons().isEmpty()) {
                selectedIndex.set(-1);
            }
        }
    }

    /** Marks the outer corners of the first and last button so the connected outline closes. */
    private void refreshEdges() {
        List<Node> items = getChildren();
        boolean connectedLayout = isConnected() && items.size() > 1;
        for (int i = 0; i < items.size(); i++) {
            Node item = items.get(i);
            item.getStyleClass().removeAll("first", "last");
            if (connectedLayout && i == 0) {
                item.getStyleClass().add("first");
            }
            if (connectedLayout && i == items.size() - 1) {
                item.getStyleClass().add("last");
            }
        }
    }
}
