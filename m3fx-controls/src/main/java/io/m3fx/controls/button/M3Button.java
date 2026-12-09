package io.m3fx.controls.button;

import io.m3fx.controls.internal.ElevationShadow;
import io.m3fx.controls.internal.MotionUtil;
import io.m3fx.controls.common.PressableControl;
import io.m3fx.controls.internal.Ripple;
import io.m3fx.controls.internal.StateLayer;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.internal.ThemeColors;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.token.ElevationLevel;
import java.util.Locale;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Skin;
import javafx.scene.control.SkinBase;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

@SuppressWarnings("this-escape")
public class M3Button extends PressableControl {

    private final BooleanProperty wrapLabel = new SimpleBooleanProperty(this, "wrapLabel", false);

    public static final double MIN_HEIGHT = ButtonSize.SMALL.height();

    private final ObjectProperty<ButtonSize> size =
            new SimpleObjectProperty<>(this, "size", ButtonSize.SMALL);
    private final ObjectProperty<ButtonShape> shape =
            new SimpleObjectProperty<>(this, "shape", ButtonShape.ROUND);

    private final StringProperty text = new SimpleStringProperty(this, "text", "");
    private final ObjectProperty<Node> graphic = new SimpleObjectProperty<>(this, "graphic");
    private final ObjectProperty<ButtonVariant> variant =
            new SimpleObjectProperty<>(this, "variant", ButtonVariant.FILLED);

    public M3Button() {
        this("", ButtonVariant.FILLED);
    }

    public M3Button(String text, ButtonVariant variant) {
        super();
        getStyleClass().add("m3-button");
        setMinWidth(Region.USE_PREF_SIZE);
        setText(text);
        setVariant(variant == null ? ButtonVariant.FILLED : variant);
        variantProperty().addListener((obs, oldV, newV) -> updateStyleClass(oldV, newV));
        accessibleTextProperty().bind(textProperty());
        wrapLabel.addListener((obs, oldV, on) -> setMinWidth(on ? Region.USE_COMPUTED_SIZE : Region.USE_PREF_SIZE));
        getStyleClass().add(size.get().styleClass());
        getStyleClass().add(shape.get().styleClass());
        size.addListener((obs, oldV, newV) -> {
            ButtonSize next = newV == null ? ButtonSize.SMALL : newV;
            if (oldV != null) {
                getStyleClass().remove(oldV.styleClass());
            }
            if (!getStyleClass().contains(next.styleClass())) {
                getStyleClass().add(next.styleClass());
            }
            applySize();
        });
        shape.addListener((obs, oldV, newV) -> {
            ButtonShape next = newV == null ? ButtonShape.ROUND : newV;
            if (oldV != null) {
                getStyleClass().remove(oldV.styleClass());
            }
            if (!getStyleClass().contains(next.styleClass())) {
                getStyleClass().add(next.styleClass());
            }
        });
        applySize();
    }

    public static M3Button filled(String text) {
        return new M3Button(text, ButtonVariant.FILLED);
    }

    public static M3Button tonal(String text) {
        return new M3Button(text, ButtonVariant.TONAL);
    }

    public static M3Button outlined(String text) {
        return new M3Button(text, ButtonVariant.OUTLINED);
    }

    public static M3Button elevated(String text) {
        return new M3Button(text, ButtonVariant.ELEVATED);
    }

    public static M3Button text(String text) {
        return new M3Button(text, ButtonVariant.TEXT);
    }

    public static M3Button glass(String text) {
        return new M3Button(text, ButtonVariant.GLASS);
    }

    public static M3Button glassProminent(String text) {
        return new M3Button(text, ButtonVariant.GLASS_PROMINENT);
    }

    public M3Button withIcon(Node icon) {
        setGraphic(icon);
        return this;
    }

    public StringProperty textProperty() {
        return text;
    }

    public String getText() {
        return text.get();
    }

    public void setText(String text) {
        this.text.set(text == null ? "" : text);
    }

    public ObjectProperty<Node> graphicProperty() {
        return graphic;
    }

    public Node getGraphic() {
        return graphic.get();
    }

    public void setGraphic(Node graphic) {
        this.graphic.set(graphic);
    }

    public ObjectProperty<ButtonVariant> variantProperty() {
        return variant;
    }

    public ButtonVariant getVariant() {
        return variant.get();
    }

    public void setVariant(ButtonVariant variant) {
        ButtonVariant old = this.variant.get();
        this.variant.set(variant == null ? ButtonVariant.FILLED : variant);
        updateStyleClass(old, this.variant.get());
    }

    public ObjectProperty<ButtonSize> sizeProperty() {
        return size;
    }

    public ButtonSize getSize() {
        ButtonSize current = size.get();
        return current == null ? ButtonSize.SMALL : current;
    }

    public void setSize(ButtonSize value) {
        size.set(value == null ? ButtonSize.SMALL : value);
    }

    public ObjectProperty<ButtonShape> buttonShapeProperty() {
        return shape;
    }

    public ButtonShape getButtonShape() {
        ButtonShape current = shape.get();
        return current == null ? ButtonShape.ROUND : current;
    }

    public void setButtonShape(ButtonShape value) {
        shape.set(value == null ? ButtonShape.ROUND : value);
    }

    private void applySize() {
        setMinHeight(getSize().height());
        requestLayout();
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new ButtonSkin(this);
    }

    private void updateStyleClass(ButtonVariant oldV, ButtonVariant newV) {
        if (oldV != null) {
            getStyleClass().remove("m3-button-" + oldV.name().toLowerCase(Locale.ROOT));
            if (oldV == ButtonVariant.GLASS) {
                getStyleClass().remove("glass-button");
            } else if (oldV == ButtonVariant.GLASS_PROMINENT) {
                getStyleClass().remove("glass-button-prominent");
            }
        }
        if (newV != null) {
            if (!getStyleClass().contains("m3-button-" + newV.name().toLowerCase(Locale.ROOT))) {
                getStyleClass().add("m3-button-" + newV.name().toLowerCase(Locale.ROOT));
            }
            if (newV == ButtonVariant.GLASS && !getStyleClass().contains("glass-button")) {
                getStyleClass().add("glass-button");
            } else if (newV == ButtonVariant.GLASS_PROMINENT
                    && !getStyleClass().contains("glass-button-prominent")) {
                getStyleClass().add("glass-button-prominent");
            }
        }
    }

    public BooleanProperty wrapLabelProperty() {
        return wrapLabel;
    }

    public boolean isWrapLabel() {
        return wrapLabel.get();
    }

    public void setWrapLabel(boolean wrapLabel) {
        this.wrapLabel.set(wrapLabel);
    }

    static final class ButtonSkin extends SkinBase<M3Button> {
        private static final javafx.css.PseudoClass KEY_ARMED_PC =
                javafx.css.PseudoClass.getPseudoClass("key-armed");

        private final StackPane root = new StackPane();
        private final Region focusRing = new Region();
        private final Region background = new Region();
        private final Region stateLayer = new Region();
        private final HBox content = new HBox(8);
        private final StackPane iconSlot = new StackPane();
        private final javafx.scene.control.Label label = new javafx.scene.control.Label();
        private final Pane ripplePane = new Pane();
        private ElevationLevel currentElevation = ElevationLevel.LEVEL0;
        private final javafx.event.EventHandler<MouseEvent> pressHandler;
        private final javafx.event.EventHandler<MouseEvent> releaseHandler;
        private final javafx.event.EventHandler<KeyEvent> keyHandler;
        private final javafx.beans.value.ChangeListener<Boolean> hoverListener;
        private final javafx.beans.value.ChangeListener<Boolean> pressedListener;
        private final javafx.beans.value.ChangeListener<ButtonVariant> variantListener;
        private final javafx.beans.value.ChangeListener<Boolean> disabledListener;
        private final javafx.beans.value.ChangeListener<Node> graphicListener;
        private final javafx.event.EventHandler<KeyEvent> keyArmPressed;
        private final javafx.event.EventHandler<KeyEvent> keyArmReleased;
        private final javafx.beans.value.ChangeListener<Boolean> keyArmFocusListener;
        private final javafx.beans.value.ChangeListener<Boolean> wrapListener;
        private final javafx.beans.value.ChangeListener<ButtonSize> sizeListener;
        private final javafx.beans.value.ChangeListener<ButtonShape> shapeListener;
        private final Rectangle clip = new Rectangle();

        ButtonSkin(M3Button control) {
            super(control);
            background.getStyleClass().add("m3-button-bg");
            background.setMouseTransparent(true);
            focusRing.getStyleClass().add("m3-button-focus-ring");
            focusRing.setMouseTransparent(true);
            StackPane.setMargin(focusRing, new Insets(-5));
            stateLayer.getStyleClass().add("m3-button-state");
            content.getStyleClass().add("m3-button-content");
            content.setAlignment(Pos.CENTER);
            content.setMouseTransparent(true);
            content.setMinWidth(Region.USE_PREF_SIZE);
            root.setMinWidth(Region.USE_PREF_SIZE);
            HBox.setHgrow(label, javafx.scene.layout.Priority.ALWAYS);
            iconSlot.getStyleClass().add("m3-button-icon");
            label.getStyleClass().add("m3-button-label");
            label.textProperty().bind(control.textProperty());
            label.setMouseTransparent(true);
            label.setMinWidth(Region.USE_PREF_SIZE);
            label.setTextOverrun(javafx.scene.control.OverrunStyle.CLIP);
            label.setEllipsisString("");
            ripplePane.getStyleClass().add("m3-button-ripple");
            content.getChildren().addAll(iconSlot, label);
            root.getChildren().addAll(focusRing, background, ripplePane, content, stateLayer);
            getChildren().add(root);
            syncGraphic();
            clip.widthProperty().bind(root.widthProperty());
            clip.heightProperty().bind(root.heightProperty());
            ripplePane.setClip(clip);
            StateLayer.bind(control, stateLayer);
            Ripple.attach(control, ripplePane, this::resolveInk);
            hoverListener = (obs, oldV, hover) -> updateElevation(true);
            pressedListener = (obs, oldV, pressed) -> updateElevation(true);
            variantListener = (obs, oldV, newV) -> updateElevation(false);
            disabledListener = (obs, oldV, disabled) -> updateElevation(false);
            graphicListener = (obs, oldV, newV) -> syncGraphic();
            control.hoverProperty().addListener(hoverListener);
            control.pressedProperty().addListener(pressedListener);
            control.variantProperty().addListener(variantListener);
            control.disabledProperty().addListener(disabledListener);
            control.graphicProperty().addListener(graphicListener);
            updateElevation(false);
            pressHandler = control::pressBegin;
            releaseHandler = control::pressEnd;
            keyHandler = control::keyActivate;
            keyArmPressed = e -> {
                if (!control.isDisabled()
                        && (e.getCode() == KeyCode.SPACE || e.getCode() == KeyCode.ENTER)) {
                    control.pseudoClassStateChanged(KEY_ARMED_PC, true);
                }
            };
            keyArmReleased = e -> {
                if (e.getCode() == KeyCode.SPACE || e.getCode() == KeyCode.ENTER) {
                    control.pseudoClassStateChanged(KEY_ARMED_PC, false);
                }
            };
            keyArmFocusListener = (obs, oldV, focused) -> {
                if (!focused) {
                    control.pseudoClassStateChanged(KEY_ARMED_PC, false);
                }
            };
            wrapListener = (obs, oldV, on) -> applyWrap(on);
            control.wrapLabelProperty().addListener(wrapListener);
            applyWrap(control.isWrapLabel());
            sizeListener = (obs, oldV, newV) -> {
                updateClipRadius();
                applyIconSize();
            };
            shapeListener = (obs, oldV, newV) -> updateClipRadius();
            control.sizeProperty().addListener(sizeListener);
            control.buttonShapeProperty().addListener(shapeListener);
            updateClipRadius();
            control.addEventHandler(MouseEvent.MOUSE_PRESSED, pressHandler);
            control.addEventHandler(MouseEvent.MOUSE_RELEASED, releaseHandler);
            control.addEventHandler(KeyEvent.KEY_PRESSED, keyHandler);
            control.addEventHandler(KeyEvent.KEY_PRESSED, keyArmPressed);
            control.addEventHandler(KeyEvent.KEY_RELEASED, keyArmReleased);
            control.focusedProperty().addListener(keyArmFocusListener);
        }

        @Override
        public void dispose() {
            M3Button control = getSkinnable();
            if (control != null) {
                control.removeEventHandler(MouseEvent.MOUSE_PRESSED, pressHandler);
                control.removeEventHandler(MouseEvent.MOUSE_RELEASED, releaseHandler);
                control.removeEventHandler(KeyEvent.KEY_PRESSED, keyHandler);
                control.removeEventHandler(KeyEvent.KEY_PRESSED, keyArmPressed);
                control.removeEventHandler(KeyEvent.KEY_RELEASED, keyArmReleased);
                control.focusedProperty().removeListener(keyArmFocusListener);
                control.wrapLabelProperty().removeListener(wrapListener);
                control.sizeProperty().removeListener(sizeListener);
                control.buttonShapeProperty().removeListener(shapeListener);
                control.pseudoClassStateChanged(KEY_ARMED_PC, false);
                control.hoverProperty().removeListener(hoverListener);
                control.pressedProperty().removeListener(pressedListener);
                control.variantProperty().removeListener(variantListener);
                control.disabledProperty().removeListener(disabledListener);
                control.graphicProperty().removeListener(graphicListener);
                label.textProperty().unbind();
                MotionUtil.removePressScale(control);
                StateLayer.unbind(control, stateLayer);
                Ripple.detach(control, ripplePane);
            }
            super.dispose();
        }

        private void applyWrap(boolean wrap) {
            double min = wrap ? Region.USE_COMPUTED_SIZE : Region.USE_PREF_SIZE;
            label.setWrapText(wrap);
            label.setMinWidth(min);
            content.setMinWidth(min);
            root.setMinWidth(min);
            getSkinnable().requestLayout();
        }

        private void syncGraphic() {
            Node graphic = getSkinnable().getGraphic();
            iconSlot.getChildren().setAll(graphic == null ? new Region() : graphic);
            iconSlot.setVisible(graphic != null);
            iconSlot.setManaged(graphic != null);
            applyIconSize();
        }

        private void applyIconSize() {
            ButtonSize s = getSkinnable().getSize();
            double edge = s.iconSize();
            iconSlot.setMinSize(edge, edge);
            iconSlot.setPrefSize(edge, edge);
            iconSlot.setMaxSize(edge, edge);
            if (getSkinnable().getGraphic() instanceof M3Icon icon) {
                icon.setSize(edge);
            }
        }

        private void updateClipRadius() {
            M3Button control = getSkinnable();
            ButtonSize s = control.getSize();
            double radius = control.getButtonShape() == ButtonShape.SQUARE ? s.squareCorner() : s.roundCorner();
            clip.setArcWidth(radius * 2);
            clip.setArcHeight(radius * 2);
        }

        private Color resolveInk() {
            M3Button control = getSkinnable();
            ColorRole role =
                    switch (control.getVariant()) {
                        case FILLED ->
                                control.isSelected()
                                        ? ColorRole.ON_SECONDARY_CONTAINER
                                        : ColorRole.ON_PRIMARY;
                        case TONAL -> ColorRole.ON_SECONDARY_CONTAINER;
                        case OUTLINED, TEXT -> ColorRole.PRIMARY;
                        case ELEVATED -> ColorRole.PRIMARY;
                        case GLASS -> ColorRole.ON_SURFACE;
                        case GLASS_PROMINENT -> ColorRole.ON_PRIMARY;
                    };
            return ThemeColors.resolve(control, role);
        }

        private void updateElevation(boolean animate) {
            M3Button control = getSkinnable();
            ElevationLevel next =
                    switch (control.getVariant()) {
                        case FILLED -> control.isPressed()
                                ? ElevationLevel.LEVEL0
                                : control.isHover()
                                        ? ElevationLevel.LEVEL1
                                        : ElevationLevel.LEVEL0;
                        case ELEVATED -> control.isPressed()
                                ? ElevationLevel.LEVEL1
                                : control.isHover()
                                        ? ElevationLevel.LEVEL2
                                        : ElevationLevel.LEVEL1;
                        default -> ElevationLevel.LEVEL0;
                    };
            if (control.isDisabled()) {
                next = ElevationLevel.LEVEL0;
            }
            Color shadow = ThemeColors.resolve(control, ColorRole.SHADOW);
            if (animate) {
                ElevationShadow.animateTo(root, currentElevation, next, shadow);
            } else if (next == ElevationLevel.LEVEL0) {
                root.setEffect(null);
            } else {
                root.setEffect(next.toEffect(shadow));
            }
            currentElevation = next;
        }

        @Override
        protected double computeMinWidth(
                double height, double topInset, double rightInset, double bottomInset, double leftInset) {
            if (getSkinnable().isWrapLabel()) {
                return root.minWidth(height) + leftInset + rightInset;
            }
            return computePrefWidth(height, topInset, rightInset, bottomInset, leftInset);
        }

        @Override
        protected double computePrefWidth(
                double height, double topInset, double rightInset, double bottomInset, double leftInset) {
            return root.prefWidth(height) + leftInset + rightInset;
        }

        @Override
        protected double computeMinHeight(
                double width, double topInset, double rightInset, double bottomInset, double leftInset) {
            return Math.max(getSkinnable().getSize().height(), root.prefHeight(width) + topInset + bottomInset);
        }

        @Override
        protected double computePrefHeight(
                double width, double topInset, double rightInset, double bottomInset, double leftInset) {
            return Math.max(getSkinnable().getSize().height(), root.prefHeight(width) + topInset + bottomInset);
        }
    }
}
