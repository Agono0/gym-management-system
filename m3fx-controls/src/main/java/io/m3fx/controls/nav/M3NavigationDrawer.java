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
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("this-escape")
public class M3NavigationDrawer extends VBox {

    private static final double DRAWER_WIDTH = 360.0;

    private final IntegerProperty selectedIndex = new SimpleIntegerProperty(this, "selectedIndex", 0);
    private final BooleanProperty modal = new SimpleBooleanProperty(this, "modal", false);
    private final BooleanProperty open = new SimpleBooleanProperty(this, "open", true);
    private final ToggleGroup group = new ToggleGroup();
    private final VBox items = new VBox(4);
    private final ScrollPane scrollPane = new ScrollPane(items);

    public M3NavigationDrawer() {
        getStyleClass().add("m3-navigation-drawer");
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
            if (isModal()) {
                setOpen(false);
            }
        });
    }

    private List<ToggleButton> destinationButtons() {
        List<ToggleButton> buttons = new ArrayList<>();
        for (javafx.scene.Node child : items.getChildren()) {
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

    public M3NavigationDrawer(List<M3NavDestination> destinations, boolean modal) {
        this();
        setModal(modal);
        setDestinations(destinations);
    }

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

    public IntegerProperty selectedIndexProperty() {
        return selectedIndex;
    }

    public int getSelectedIndex() {
        return selectedIndex.get();
    }

    public void setSelectedIndex(int selectedIndex) {
        this.selectedIndex.set(selectedIndex);
    }

    public BooleanProperty modalProperty() {
        return modal;
    }

    public boolean isModal() {
        return modal.get();
    }

    public void setModal(boolean modal) {
        this.modal.set(modal);
    }

    public BooleanProperty openProperty() {
        return open;
    }

    public boolean isOpen() {
        return open.get();
    }

    public void setOpen(boolean open) {
        this.open.set(open);
    }

    private void selectInGroup(int index) {
        if (index >= 0 && index < group.getToggles().size()) {
            group.selectToggle(group.getToggles().get(index));
        }
    }
}
