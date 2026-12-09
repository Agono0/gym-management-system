package io.m3fx.controls.selection;

import io.m3fx.controls.internal.StateLayer;
import io.m3fx.controls.internal.ThemeColors;
import io.m3fx.core.theme.ColorRole;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.scene.AccessibleRole;
import javafx.scene.Cursor;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import javafx.scene.control.SkinBase;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;

@SuppressWarnings("this-escape")
public class M3Switch extends Control {

    private static final PseudoClass SELECTED_PC = PseudoClass.getPseudoClass("selected");

    private static final double RADIUS_UNSELECTED = 8;
    private static final double RADIUS_SELECTED = 12;
    private static final double RADIUS_PRESSED = 14;
    private static final double STATE_LAYER_SIZE = 40;
    static final double TRACK_WIDTH = 52;
    static final double TRACK_HEIGHT = 32;
    static final double CONTAINER_WIDTH = 52;
    static final double CONTAINER_HEIGHT = 48;

    private final BooleanProperty selected = new SimpleBooleanProperty(this, "selected", false);
    private final BooleanProperty showIcon = new SimpleBooleanProperty(this, "showIcon", false);

    public M3Switch() {
        this(false);
    }

    public M3Switch(boolean selected) {
        getStyleClass().add("m3-switch");
        setAccessibleRole(AccessibleRole.CHECK_BOX);
        setFocusTraversable(true);
        setSelected(selected);
        selectedProperty().addListener((obs, oldV, newV) -> {
            pseudoClassStateChanged(SELECTED_PC, newV);
            setAccessibleText(newV ? "On" : "Off");
        });
        pseudoClassStateChanged(SELECTED_PC, isSelected());
        setAccessibleText(isSelected() ? "On" : "Off");
        setMinSize(CONTAINER_WIDTH, CONTAINER_HEIGHT);
        setPrefSize(CONTAINER_WIDTH, CONTAINER_HEIGHT);
        setCursor(Cursor.HAND);
    }

    public BooleanProperty selectedProperty() {
        return selected;
    }

    public boolean isSelected() {
        return selected.get();
    }

    public void setSelected(boolean selected) {
        this.selected.set(selected);
    }

    public void toggle() {
        if (!isDisabled()) {
            setSelected(!isSelected());
        }
    }

    public BooleanProperty showIconProperty() {
        return showIcon;
    }

    public boolean isShowIcon() {
        return showIcon.get();
    }

    public void setShowIcon(boolean showIcon) {
        this.showIcon.set(showIcon);
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new SwitchSkin(this);
    }

    static final class SwitchSkin extends SkinBase<M3Switch> {
        private final Region focusRing = new Region();
        private final Rectangle track = new Rectangle(TRACK_WIDTH, TRACK_HEIGHT);
        private final StackPane thumbHolder = new StackPane();
        private final javafx.scene.layout.Region stateLayer = new javafx.scene.layout.Region();
        private final Circle thumb = new Circle(8);
        private final io.m3fx.controls.icon.M3Icon iconCheck =
                io.m3fx.controls.icon.M3Icon.symbol("check");
        private final javafx.beans.value.ChangeListener<Boolean> selectedListener;
        private final javafx.beans.value.ChangeListener<Boolean> showIconListener;
        private final javafx.beans.value.ChangeListener<Boolean> pressedListener;
        private final EventHandler<MouseEvent> clickHandler;
        private final EventHandler<KeyEvent> keyHandler;

        SwitchSkin(M3Switch control) {
            super(control);
            track.getStyleClass().add("m3-switch-track");
            track.setArcWidth(TRACK_HEIGHT);
            track.setArcHeight(TRACK_HEIGHT);
            thumb.getStyleClass().add("m3-switch-thumb");
            iconCheck.getStyleClass().add("m3-switch-thumb-icon");
            iconCheck.setScaleX(0.55);
            iconCheck.setScaleY(0.55);
            iconCheck.setMouseTransparent(true);
            iconCheck.setVisible(control.isShowIcon() && control.isSelected());
            stateLayer.getStyleClass().add("m3-switch-state-layer");
            stateLayer.setMinSize(STATE_LAYER_SIZE, STATE_LAYER_SIZE);
            stateLayer.setMaxSize(STATE_LAYER_SIZE, STATE_LAYER_SIZE);
            thumbHolder.getChildren().addAll(stateLayer, thumb, iconCheck);
            StackPane root = new StackPane(track, thumbHolder);
            root.getStyleClass().add("m3-switch-root");
            focusRing.getStyleClass().add("m3-switch-focus-ring");
            focusRing.setMouseTransparent(true);
            focusRing.setManaged(false);
            getChildren().addAll(root, focusRing);
            applyStateLayerColor();
            StateLayer.bind(control, stateLayer);
            layoutThumb(false);
            selectedListener = (obs, oldV, newV) -> {
                applyStateLayerColor();
                layoutThumb(true);
            };
            showIconListener = (obs, oldV, newV) -> layoutThumb(false);
            pressedListener = (obs, oldV, pressed) -> applyHandleRadius(true);
            control.selectedProperty().addListener(selectedListener);
            control.showIconProperty().addListener(showIconListener);
            control.pressedProperty().addListener(pressedListener);
            clickHandler = e -> {
                if (!control.isDisabled()) {
                    control.toggle();
                }
            };
            keyHandler = e -> {
                if (!control.isDisabled()
                        && (e.getCode() == KeyCode.SPACE || e.getCode() == KeyCode.ENTER)) {
                    control.toggle();
                    e.consume();
                }
            };
            control.addEventHandler(MouseEvent.MOUSE_CLICKED, clickHandler);
            control.addEventHandler(KeyEvent.KEY_PRESSED, keyHandler);
        }

        @Override
        protected void layoutChildren(double x, double y, double w, double h) {
            super.layoutChildren(x, y, w, h);
            focusRing.resizeRelocate(-5, -5,
                    getSkinnable().getWidth() + 10, getSkinnable().getHeight() + 10);
        }

        @Override
        public void dispose() {
            M3Switch control = getSkinnable();
            if (control != null) {
                control.selectedProperty().removeListener(selectedListener);
                control.showIconProperty().removeListener(showIconListener);
                control.pressedProperty().removeListener(pressedListener);
                control.removeEventHandler(MouseEvent.MOUSE_CLICKED, clickHandler);
                control.removeEventHandler(KeyEvent.KEY_PRESSED, keyHandler);
                StateLayer.unbind(control, stateLayer);
            }
            io.m3fx.controls.internal.SpringAnimation.stop(thumbHolder.translateXProperty());
            io.m3fx.controls.internal.SpringAnimation.stop(thumb.radiusProperty());
            super.dispose();
        }

        private void applyStateLayerColor() {
            M3Switch control = getSkinnable();
            if (control == null) {
                return;
            }
            Color layerColor =
                    ThemeColors.resolve(
                            control,
                            control.isSelected() ? ColorRole.ON_PRIMARY : ColorRole.ON_SURFACE);
            stateLayer.setBackground(
                    new Background(
                            new BackgroundFill(
                                    layerColor, new CornerRadii(STATE_LAYER_SIZE / 2), Insets.EMPTY)));
        }

        private void layoutThumb(boolean animate) {
            M3Switch control = getSkinnable();
            double targetX = control.isSelected() ? 10 : -10;
            iconCheck.setVisible(control.isShowIcon() && control.isSelected());
            if (animate) {
                io.m3fx.controls.internal.SpringAnimation.animate(
                        thumbHolder.translateXProperty(),
                        targetX,
                        io.m3fx.controls.internal.SpringAnimation.DEFAULT,
                        null);
            } else {
                thumbHolder.setTranslateX(targetX);
            }
            applyHandleRadius(animate);
        }

        private void applyHandleRadius(boolean animate) {
            M3Switch control = getSkinnable();
            double target =
                    control.isPressed()
                            ? RADIUS_PRESSED
                            : control.isSelected() ? RADIUS_SELECTED : RADIUS_UNSELECTED;
            if (animate) {
                io.m3fx.controls.internal.SpringAnimation.animate(
                        thumb.radiusProperty(),
                        target,
                        io.m3fx.controls.internal.SpringAnimation.GENTLE,
                        null);
            } else {
                thumb.setRadius(target);
            }
        }
    }
}
