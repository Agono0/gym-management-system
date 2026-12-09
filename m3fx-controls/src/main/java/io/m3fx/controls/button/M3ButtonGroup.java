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

@SuppressWarnings("this-escape")
public class M3ButtonGroup extends HBox {

    public enum SelectionMode {
        NONE,
        SINGLE,
        MULTI
    }

    private static final double STANDARD_GAP = 8.0;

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

    public M3ButtonGroup() {
        this(new Node[0]);
    }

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

    public M3ButtonGroup addButton(M3Button button) {
        getChildren().add(button);
        return this;
    }

    public List<M3Button> getButtons() {
        List<M3Button> buttons = new ArrayList<>();
        for (Node child : getChildren()) {
            if (child instanceof M3Button button) {
                buttons.add(button);
            }
        }
        return List.copyOf(buttons);
    }

    public List<M3Button> getSelectedButtons() {
        List<M3Button> selected = new ArrayList<>();
        for (M3Button button : getButtons()) {
            if (button.isSelected()) {
                selected.add(button);
            }
        }
        return List.copyOf(selected);
    }

    public BooleanProperty connectedProperty() {
        return connected;
    }

    public boolean isConnected() {
        return connected.get();
    }

    public void setConnected(boolean value) {
        this.connected.set(value);
    }

    public ObjectProperty<SelectionMode> selectionModeProperty() {
        return selectionMode;
    }

    public SelectionMode getSelectionMode() {
        return selectionMode.get();
    }

    public void setSelectionMode(SelectionMode mode) {
        this.selectionMode.set(mode == null ? SelectionMode.NONE : mode);
    }

    public IntegerProperty selectedIndexProperty() {
        return selectedIndex;
    }

    public int getSelectedIndex() {
        return selectedIndex.get();
    }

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
