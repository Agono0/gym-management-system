package io.m3fx.controls.iconbutton;

import io.m3fx.controls.common.M3Tooltip;
import io.m3fx.controls.internal.MotionUtil;
import io.m3fx.controls.common.PressableControl;
import io.m3fx.controls.internal.Ripple;
import io.m3fx.controls.internal.StateLayer;
import io.m3fx.controls.internal.ThemeColors;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.core.theme.ColorRole;
import java.util.Locale;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Skin;
import javafx.scene.control.SkinBase;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import java.util.Objects;

@SuppressWarnings("this-escape")
public class M3IconButton extends PressableControl {

    public static final double TOUCH_TARGET = 48;

    private final ObjectProperty<Node> graphic = new SimpleObjectProperty<>(this, "graphic");
    private final ObjectProperty<IconButtonVariant> variant =
            new SimpleObjectProperty<>(this, "variant", IconButtonVariant.STANDARD);
    private final ObjectProperty<IconButtonSize> size =
            new SimpleObjectProperty<>(this, "size", IconButtonSize.SMALL);
    private final ObjectProperty<IconButtonShape> shape =
            new SimpleObjectProperty<>(this, "shape", IconButtonShape.ROUND);
    private final ObjectProperty<IconButtonWidth> width =
            new SimpleObjectProperty<>(this, "width", IconButtonWidth.DEFAULT);

    private String lastDerivedText;
    private boolean accessibleTextOverridden;
    private Tooltip autoTooltip;
    private M3Icon watchedIcon;
    private ChangeListener<String> symbolListener;

    public M3IconButton() {
        this(null, IconButtonVariant.STANDARD);
    }

    public M3IconButton(Node graphic, IconButtonVariant variant) {
        super();
        getStyleClass().add("m3-icon-button");
        getStyleClass().add(size.get().styleClass());
        getStyleClass().add(shape.get().styleClass());
        getStyleClass().add(width.get().styleClass());
        size.addListener((obs, oldV, newV) -> {
            swapStyleClass(oldV == null ? null : oldV.styleClass(),
                    (newV == null ? IconButtonSize.SMALL : newV).styleClass());
            applyMetrics();
        });
        shape.addListener((obs, oldV, newV) -> swapStyleClass(
                oldV == null ? null : oldV.styleClass(),
                (newV == null ? IconButtonShape.ROUND : newV).styleClass()));
        width.addListener((obs, oldV, newV) -> {
            swapStyleClass(oldV == null ? null : oldV.styleClass(),
                    (newV == null ? IconButtonWidth.DEFAULT : newV).styleClass());
            applyMetrics();
        });
        applyMetrics();
        setGraphic(graphic);
        setVariant(variant == null ? IconButtonVariant.STANDARD : variant);
        variantProperty().addListener((obs, oldV, newV) -> updateStyleClass(oldV, newV));
        accessibleTextProperty().addListener((obs, oldV, newV) -> {
            if (!Objects.equals(newV, lastDerivedText)) {
                accessibleTextOverridden = true;
            }
            refreshAutoTooltip();
        });
        graphicProperty().addListener((obs, oldGraphic, newGraphic) -> watchGraphicIcon(newGraphic));
        watchGraphicIcon(graphic);
    }

    public static M3IconButton standard(Node graphic) {
        return new M3IconButton(graphic, IconButtonVariant.STANDARD);
    }

    public static M3IconButton filled(Node graphic) {
        return new M3IconButton(graphic, IconButtonVariant.FILLED);
    }

    public static M3IconButton tonal(Node graphic) {
        return new M3IconButton(graphic, IconButtonVariant.TONAL);
    }

    public static M3IconButton outlined(Node graphic) {
        return new M3IconButton(graphic, IconButtonVariant.OUTLINED);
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

    public ObjectProperty<IconButtonVariant> variantProperty() {
        return variant;
    }

    public IconButtonVariant getVariant() {
        return variant.get();
    }

    public void setVariant(IconButtonVariant variant) {
        IconButtonVariant old = this.variant.get();
        this.variant.set(variant == null ? IconButtonVariant.STANDARD : variant);
        updateStyleClass(old, this.variant.get());
    }

    public ObjectProperty<IconButtonSize> sizeProperty() {
        return size;
    }

    public IconButtonSize getSize() {
        IconButtonSize current = size.get();
        return current == null ? IconButtonSize.SMALL : current;
    }

    public void setSize(IconButtonSize value) {
        size.set(value == null ? IconButtonSize.SMALL : value);
    }

    public ObjectProperty<IconButtonShape> iconShapeProperty() {
        return shape;
    }

    public IconButtonShape getIconShape() {
        IconButtonShape current = shape.get();
        return current == null ? IconButtonShape.ROUND : current;
    }

    public void setIconShape(IconButtonShape value) {
        shape.set(value == null ? IconButtonShape.ROUND : value);
    }

    public ObjectProperty<IconButtonWidth> iconWidthProperty() {
        return width;
    }

    public IconButtonWidth getIconWidth() {
        IconButtonWidth current = width.get();
        return current == null ? IconButtonWidth.DEFAULT : current;
    }

    public void setIconWidth(IconButtonWidth value) {
        width.set(value == null ? IconButtonWidth.DEFAULT : value);
    }

    private void swapStyleClass(String oldClass, String newClass) {
        if (oldClass != null) {
            getStyleClass().remove(oldClass);
        }
        if (newClass != null && !getStyleClass().contains(newClass)) {
            getStyleClass().add(newClass);
        }
    }

    private void applyMetrics() {
        IconButtonSize s = getSize();
        double height = Math.max(TOUCH_TARGET, s.containerSize());
        double width = Math.max(TOUCH_TARGET, s.containerWidth(getIconWidth()));
        setMinSize(width, height);
        setPrefSize(width, height);
        setMaxSize(width, height);
        requestLayout();
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new IconButtonSkin(this);
    }

    private void deriveAccessibleText() {
        if (accessibleTextOverridden) {
            return;
        }
        String derived = null;
        if (watchedIcon != null) {
            String announced = watchedIcon.getSymbolName() != null
                    ? watchedIcon.getSymbolName()
                    : watchedIcon.getAccessibleText();
            if (announced != null && !announced.startsWith(UNKNOWN_ICON_PREFIX)) {
                derived = capitalize(announced);
            }
        }
        lastDerivedText = derived;
        setAccessibleText(derived);
        refreshAutoTooltip();
    }

    private void watchGraphicIcon(Node graphic) {
        if (watchedIcon != null && symbolListener != null) {
            watchedIcon.symbolNameProperty().removeListener(symbolListener);
        }
        watchedIcon = graphic instanceof M3Icon icon ? icon : null;
        if (watchedIcon != null) {
            symbolListener = (obs, oldV, newV) -> deriveAccessibleText();
            watchedIcon.symbolNameProperty().addListener(symbolListener);
        } else {
            symbolListener = null;
        }
        deriveAccessibleText();
    }

    private void refreshAutoTooltip() {
        if (autoTooltip != null && getTooltip() != autoTooltip) {
            autoTooltip = null;
        }
        String text = getAccessibleText();
        if (text == null || text.isBlank()) {
            return;
        }
        if (autoTooltip == null) {
            if (getTooltip() != null) {
                return;
            }
            autoTooltip = M3Tooltip.plain(text);
            setTooltip(autoTooltip);
        } else {
            autoTooltip.setText(text);
        }
    }

    private static final String UNKNOWN_ICON_PREFIX = "unknown icon: ";

    private static String capitalize(String symbolName) {
        if (symbolName == null || symbolName.isEmpty()) {
            return symbolName;
        }
        return Character.toUpperCase(symbolName.charAt(0)) + symbolName.substring(1);
    }

    private void updateStyleClass(IconButtonVariant oldV, IconButtonVariant newV) {
        if (oldV != null) {
            getStyleClass().remove("m3-icon-button-" + oldV.name().toLowerCase(Locale.ROOT));
        }
        if (newV != null && !getStyleClass().contains("m3-icon-button-" + newV.name().toLowerCase(Locale.ROOT))) {
            getStyleClass().add("m3-icon-button-" + newV.name().toLowerCase(Locale.ROOT));
        }
    }

    static final class IconButtonSkin extends SkinBase<M3IconButton> {
        private static final javafx.css.PseudoClass KEY_ARMED_PC =
                javafx.css.PseudoClass.getPseudoClass("key-armed");

        private final StackPane root = new StackPane();
        private final Region focusRing = new Region();
        private final Region background = new Region();
        private final Region stateLayer = new Region();
        private final StackPane iconSlot = new StackPane();
        private final Pane ripplePane = new Pane();
        private final javafx.event.EventHandler<MouseEvent> pressHandler;
        private final javafx.event.EventHandler<MouseEvent> releaseHandler;
        private final javafx.event.EventHandler<KeyEvent> keyHandler;
        private final javafx.event.EventHandler<KeyEvent> keyArmPressed;
        private final javafx.event.EventHandler<KeyEvent> keyArmReleased;
        private final javafx.beans.value.ChangeListener<Boolean> keyArmFocusListener;
        private final javafx.beans.value.ChangeListener<Node> graphicListener;
        private final javafx.beans.value.ChangeListener<IconButtonSize> sizeListener;
        private final javafx.beans.value.ChangeListener<IconButtonShape> shapeListener;
        private final javafx.beans.value.ChangeListener<IconButtonWidth> widthListener;
        private final Rectangle clip = new Rectangle();

        IconButtonSkin(M3IconButton control) {
            super(control);
            focusRing.getStyleClass().add("m3-icon-button-focus-ring");
            focusRing.setMouseTransparent(true);
            focusRing.setManaged(false);
            background.getStyleClass().add("m3-icon-button-bg");
            background.setMouseTransparent(true);
            stateLayer.getStyleClass().add("m3-icon-button-state");
            iconSlot.getStyleClass().add("m3-icon-button-icon");
            iconSlot.setAlignment(Pos.CENTER);
            iconSlot.setMouseTransparent(true);
            ripplePane.getStyleClass().add("m3-icon-button-ripple");
            root.setAlignment(Pos.CENTER);
            root.getChildren().addAll(focusRing, background, ripplePane, iconSlot, stateLayer);
            root.layoutBoundsProperty().addListener((o, ov, nv) -> placeRing(nv.getWidth(), nv.getHeight()));
            getChildren().add(root);
            syncGraphic();
            graphicListener = (obs, oldV, newV) -> syncGraphic();
            control.graphicProperty().addListener(graphicListener);
            sizeListener = (obs, oldV, newV) -> applyMetrics();
            shapeListener = (obs, oldV, newV) -> applyMetrics();
            widthListener = (obs, oldV, newV) -> applyMetrics();
            control.sizeProperty().addListener(sizeListener);
            control.iconShapeProperty().addListener(shapeListener);
            control.iconWidthProperty().addListener(widthListener);
            applyMetrics();
            clip.widthProperty().bind(root.widthProperty());
            clip.heightProperty().bind(root.heightProperty());
            ripplePane.setClip(clip);
            StateLayer.bind(control, stateLayer);
            Ripple.attach(control, ripplePane, this::resolveInk);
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
            control.addEventHandler(MouseEvent.MOUSE_PRESSED, pressHandler);
            control.addEventHandler(MouseEvent.MOUSE_RELEASED, releaseHandler);
            control.addEventHandler(KeyEvent.KEY_PRESSED, keyHandler);
            control.addEventHandler(KeyEvent.KEY_PRESSED, keyArmPressed);
            control.addEventHandler(KeyEvent.KEY_RELEASED, keyArmReleased);
            control.focusedProperty().addListener(keyArmFocusListener);
        }

        @Override
        public void dispose() {
            M3IconButton control = getSkinnable();
            if (control != null) {
                control.removeEventHandler(MouseEvent.MOUSE_PRESSED, pressHandler);
                control.removeEventHandler(MouseEvent.MOUSE_RELEASED, releaseHandler);
                control.removeEventHandler(KeyEvent.KEY_PRESSED, keyHandler);
                control.removeEventHandler(KeyEvent.KEY_PRESSED, keyArmPressed);
                control.removeEventHandler(KeyEvent.KEY_RELEASED, keyArmReleased);
                control.focusedProperty().removeListener(keyArmFocusListener);
                control.pseudoClassStateChanged(KEY_ARMED_PC, false);
                control.graphicProperty().removeListener(graphicListener);
                control.sizeProperty().removeListener(sizeListener);
                control.iconShapeProperty().removeListener(shapeListener);
                control.iconWidthProperty().removeListener(widthListener);
                MotionUtil.removePressScale(control);
                StateLayer.unbind(control, stateLayer);
                Ripple.detach(control, ripplePane);
            }
            super.dispose();
        }

        private void placeRing(double w, double h) {
            double ringW = containerWidth() + 10;
            double ringH = containerHeight() + 10;
            focusRing.resizeRelocate((w - ringW) / 2, (h - ringH) / 2, ringW, ringH);
        }

        private double containerHeight() {
            return getSkinnable().getSize().containerSize();
        }

        private double containerWidth() {
            return getSkinnable().getSize().containerWidth(getSkinnable().getIconWidth());
        }

        private void applyMetrics() {
            double w = containerWidth();
            double h = containerHeight();
            background.setPrefSize(w, h);
            background.setMaxSize(w, h);
            stateLayer.setPrefSize(w, h);
            stateLayer.setMaxSize(w, h);
            double radius = getSkinnable().getIconShape() == IconButtonShape.SQUARE
                    ? getSkinnable().getSize().squareCorner()
                    : h / 2;
            clip.setArcWidth(radius * 2);
            clip.setArcHeight(radius * 2);
            focusRing.setPrefSize(w + 10, h + 10);
            placeRing(root.getWidth(), root.getHeight());
            if (getSkinnable().getGraphic() instanceof M3Icon icon) {
                icon.setSize(getSkinnable().getSize().iconSize());
            }
        }

        private void syncGraphic() {
            Node graphic = getSkinnable().getGraphic();
            iconSlot.getChildren().setAll(graphic == null ? new Region() : graphic);
        }

        private Color resolveInk() {
            M3IconButton control = getSkinnable();
            ColorRole role =
                    switch (control.getVariant()) {
                        case FILLED -> ColorRole.ON_PRIMARY;
                        case TONAL -> ColorRole.ON_SECONDARY_CONTAINER;
                        case OUTLINED, STANDARD -> ColorRole.ON_SURFACE_VARIANT;
                    };
            if (control.isSelected()) {
                role = ColorRole.ON_PRIMARY;
            }
            return ThemeColors.resolve(control, role);
        }
    }
}
