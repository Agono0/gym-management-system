package io.m3fx.controls.nav;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("this-escape")
public class M3NavigationBar extends HBox {

    private final IntegerProperty selectedIndex = new SimpleIntegerProperty(this, "selectedIndex", 0);
    private final BooleanProperty hideInactiveLabels =
            new SimpleBooleanProperty(this, "hideInactiveLabels", false);
    private final ToggleGroup group = new ToggleGroup();

    public M3NavigationBar() {
        getStyleClass().add("m3-navigation-bar");
        setAlignment(Pos.CENTER);
        setMinHeight(80);
        selectedIndex.addListener((obs, oldV, newV) -> {
            int index = newV.intValue();
            int size = group.getToggles().size();
            if (index < 0 || index >= size) {
                int fallback = oldV.intValue() >= 0 && oldV.intValue() < size ? oldV.intValue() : 0;
                if (fallback != index) {
                    selectedIndex.set(fallback);
                }
                return;
            }
            selectInGroup(index);
        });
        addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            List<ToggleButton> buttons = destinationButtons();
            int count = buttons.size();
            if (count < 2 || isDisabled()) {
                return;
            }
            boolean rtl = getEffectiveNodeOrientation()
                    == javafx.geometry.NodeOrientation.RIGHT_TO_LEFT;
            int target;
            switch (e.getCode()) {
                case LEFT, KP_LEFT -> target = Math.floorMod(anchor(buttons) + (rtl ? 1 : -1), count);
                case RIGHT, KP_RIGHT -> target = Math.floorMod(anchor(buttons) + (rtl ? -1 : 1), count);
                case HOME -> target = 0;
                case END -> target = count - 1;
                default -> {
                    return;
                }
            }
            e.consume();
            selectDestination(buttons, target);
        });
    }

    private void selectDestination(List<ToggleButton> buttons, int index) {
        ToggleButton button = buttons.get(index);
        button.requestFocus();
        button.setSelected(true);
        setSelectedIndex(index);
    }

    private List<ToggleButton> destinationButtons() {
        List<ToggleButton> buttons = new ArrayList<>();
        for (javafx.scene.Node child : getChildren()) {
            if (child instanceof ToggleButton button) {
                buttons.add(button);
            }
        }
        return buttons;
    }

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

    public M3NavigationBar(List<M3NavDestination> destinations) {
        this();
        setDestinations(destinations);
    }

    public void setDestinations(List<M3NavDestination> destinations) {
        getChildren().clear();
        if (destinations == null) {
            return;
        }
        for (int i = 0; i < destinations.size(); i++) {
            final int index = i;
            M3NavDestination dest = destinations.get(i);
            StackPane iconBox = new StackPane();
            iconBox.getStyleClass().add("m3-navigation-icon");
            iconBox.setMinSize(64, 32);
            iconBox.setMaxSize(64, 32);
            Label label = new Label(dest.label());
            label.getStyleClass().add("m3-navigation-label");
            VBox cell = new VBox(iconBox, label);
            cell.setAlignment(Pos.CENTER);
            ToggleButton button = new ToggleButton("", cell);
            button.getStyleClass().add("m3-navigation-item");
            button.setToggleGroup(group);
            button.setMaxWidth(Double.MAX_VALUE);
            button.setOnAction(e -> {
                if (!button.isSelected()) {
                    button.setSelected(true);
                }
                setSelectedIndex(index);
            });
            label.visibleProperty().bind(
                    button.selectedProperty().or(hideInactiveLabels.not()));
            label.managedProperty().bind(label.visibleProperty());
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
            HBox.setHgrow(button, Priority.ALWAYS);
            getChildren().add(button);
        }
        selectInGroup(Math.min(getSelectedIndex(), getChildren().size() - 1));
    }

    public IntegerProperty selectedIndexProperty() {
        return selectedIndex;
    }

    public BooleanProperty hideInactiveLabelsProperty() {
        return hideInactiveLabels;
    }

    public boolean isHideInactiveLabels() {
        return hideInactiveLabels.get();
    }

    public void setHideInactiveLabels(boolean hide) {
        hideInactiveLabels.set(hide);
    }

    public int getSelectedIndex() {
        return selectedIndex.get();
    }

    public void setSelectedIndex(int selectedIndex) {
        this.selectedIndex.set(selectedIndex);
    }

    private void selectInGroup(int index) {
        if (index >= 0 && index < group.getToggles().size()) {
            group.selectToggle(group.getToggles().get(index));
        }
    }
}
