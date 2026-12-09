package io.m3fx.controls.common;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Control;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

@SuppressWarnings("this-escape")
public abstract class PressableControl extends Control implements Toggle {

    private static final PseudoClass SELECTED_PC = PseudoClass.getPseudoClass("selected");

    private final BooleanProperty selected = new SimpleBooleanProperty(this, "selected", false);
    private final BooleanProperty toggleable = new SimpleBooleanProperty(this, "toggleable", false);
    private final ObjectProperty<ToggleGroup> toggleGroup =
            new SimpleObjectProperty<>(this, "toggleGroup");
    private final ObjectProperty<EventHandler<ActionEvent>> onAction =
            new SimpleObjectProperty<>(this, "onAction");

    private boolean pressArmed;
    private boolean syncingToggleGroup;

    protected PressableControl() {
        setAccessibleRole(AccessibleRole.BUTTON);
        setFocusTraversable(true);
        selectedProperty().addListener((obs, oldV, newV) -> pseudoClassStateChanged(SELECTED_PC, newV));
        onActionProperty().addListener((obs, oldV, handler) -> {
            if (oldV != null) {
                removeEventHandler(ActionEvent.ACTION, oldV);
            }
            if (handler != null) {
                addEventHandler(ActionEvent.ACTION, handler);
            }
        });
    }

    @Override
    public BooleanProperty selectedProperty() {
        return selected;
    }

    @Override
    public boolean isSelected() {
        return selected.get();
    }

    @Override
    public void setSelected(boolean selected) {
        this.selected.set(selected);
        if (getToggleGroup() != null && !syncingToggleGroup) {
            syncingToggleGroup = true;
            try {
                if (selected && getToggleGroup().getSelectedToggle() != this) {
                    getToggleGroup().selectToggle(this);
                } else if (!selected && getToggleGroup().getSelectedToggle() == this) {
                    getToggleGroup().selectToggle(null);
                }
            } finally {
                syncingToggleGroup = false;
            }
        }
    }

    public BooleanProperty toggleableProperty() {
        return toggleable;
    }

    public boolean isToggleable() {
        return toggleable.get();
    }

    public void setToggleable(boolean toggleable) {
        this.toggleable.set(toggleable);
        if (!toggleable && getToggleGroup() == null) {
            setSelected(false);
        }
    }

    @Override
    public ObjectProperty<ToggleGroup> toggleGroupProperty() {
        return toggleGroup;
    }

    @Override
    public ToggleGroup getToggleGroup() {
        return toggleGroup.get();
    }

    @Override
    public void setToggleGroup(ToggleGroup group) {
        ToggleGroup old = getToggleGroup();
        if (old != null) {
            old.getToggles().remove(this);
        }
        toggleGroup.set(group);
        if (group != null && !group.getToggles().contains(this)) {
            group.getToggles().add(this);
        }
    }

    public ObjectProperty<EventHandler<ActionEvent>> onActionProperty() {
        return onAction;
    }

    public EventHandler<ActionEvent> getOnAction() {
        return onAction.get();
    }

    public void setOnAction(EventHandler<ActionEvent> handler) {
        onAction.set(handler);
    }

    public void activate() {
        if (isDisabled()) {
            return;
        }
        if (isToggleable() || getToggleGroup() != null) {
            setSelected(!isSelected());
        }
        fireEvent(new ActionEvent(this, null));
    }

    protected void pressBegin(MouseEvent event) {
        if (isDisabled() || event.getButton() != MouseButton.PRIMARY) {
            pressArmed = false;
            return;
        }
        pressArmed = true;
        requestFocus();
    }

    protected void pressEnd(MouseEvent event) {
        if (!pressArmed) {
            return;
        }
        pressArmed = false;
        if (!isDisabled() && (isHover() || isFocused())) {
            activate();
        }
    }

    protected void keyActivate(KeyEvent event) {
        if (!isDisabled()
                && (event.getCode() == KeyCode.SPACE || event.getCode() == KeyCode.ENTER)) {
            activate();
            event.consume();
        }
    }
}
