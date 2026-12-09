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

/**
 * M3 button with five variants (filled, tonal, outlined, elevated, text) plus the liquid glass
 * pair (glass, glass-prominent; styles in glass.css), optional icon and toggle support.
 *
 * <p>See <a href="https://m3.material.io/components/buttons/overview">M3 buttons spec</a>. A real
 * {@code Control} + {@code Skin}: the five Expressive sizes ({@link ButtonSize}), two shapes
 * ({@link ButtonShape}), a live ripple on press, state-layer overlays and animated elevation — all
 * colors resolved from the theme (correct in dark mode). Keyboard operable via Space/Enter, with
 * accessible text set from the label. The default is the 40dp small button with a label-large
 * pill, which is what this control rendered before the Expressive size scale existed.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3Button extends PressableControl {

    private final BooleanProperty wrapLabel = new SimpleBooleanProperty(this, "wrapLabel", false);

    /** Minimum interactive height in px of the default size (40dp container). */
    public static final double MIN_HEIGHT = ButtonSize.SMALL.height();

    private final ObjectProperty<ButtonSize> size =
            new SimpleObjectProperty<>(this, "size", ButtonSize.SMALL);
    private final ObjectProperty<ButtonShape> shape =
            new SimpleObjectProperty<>(this, "shape", ButtonShape.ROUND);

    private final StringProperty text = new SimpleStringProperty(this, "text", "");
    private final ObjectProperty<Node> graphic = new SimpleObjectProperty<>(this, "graphic");
    private final ObjectProperty<ButtonVariant> variant =
            new SimpleObjectProperty<>(this, "variant", ButtonVariant.FILLED);

    /** Creates a filled button with empty text. */
    public M3Button() {
        this("", ButtonVariant.FILLED);
    }

    /**
     * Creates a button with text and a variant.
     *
     * @param text label text
     * @param variant button variant
     */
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

    /**
     * Creates a filled button.
     *
     * @param text label text
     * @return the button
     */
    public static M3Button filled(String text) {
        return new M3Button(text, ButtonVariant.FILLED);
    }

    /**
     * Creates a filled tonal button.
     *
     * @param text label text
     * @return the button
     */
    public static M3Button tonal(String text) {
        return new M3Button(text, ButtonVariant.TONAL);
    }

    /**
     * Creates an outlined button.
     *
     * @param text label text
     * @return the button
     */
    public static M3Button outlined(String text) {
        return new M3Button(text, ButtonVariant.OUTLINED);
    }

    /**
     * Creates an elevated button.
     *
     * @param text label text
     * @return the button
     */
    public static M3Button elevated(String text) {
        return new M3Button(text, ButtonVariant.ELEVATED);
    }

    /**
     * Creates a text button.
     *
     * @param text label text
     * @return the button
     */
    public static M3Button text(String text) {
        return new M3Button(text, ButtonVariant.TEXT);
    }

    /**
     * Creates a liquid glass button (translucent surface, specular rim; styles in glass.css).
     *
     * @param text label text
     * @return the button
     */
    public static M3Button glass(String text) {
        return new M3Button(text, ButtonVariant.GLASS);
    }

    /**
     * Creates a prominent liquid glass button (vibrant primary-container tint).
     *
     * @param text label text
     * @return the button
     */
    public static M3Button glassProminent(String text) {
        return new M3Button(text, ButtonVariant.GLASS_PROMINENT);
    }

    /**
     * Sets the leading icon graphic.
     *
     * @param icon the icon node (use {@code M3Icon})
     * @return this button, for chaining
     */
    public M3Button withIcon(Node icon) {
        setGraphic(icon);
        return this;
    }

    /** Returns the text property. */
    public StringProperty textProperty() {
        return text;
    }

    /** Returns the label text. */
    public String getText() {
        return text.get();
    }

    /**
     * Sets the label text.
     *
     * @param text label text
     */
    public void setText(String text) {
        this.text.set(text == null ? "" : text);
    }

    /** Returns the graphic property. */
    public ObjectProperty<Node> graphicProperty() {
        return graphic;
    }

    /** Returns the icon graphic. */
    public Node getGraphic() {
        return graphic.get();
    }

    /**
     * Sets the icon graphic.
     *
     * @param graphic icon node
     */
    public void setGraphic(Node graphic) {
        this.graphic.set(graphic);
    }

    /** Returns the variant property. */
    public ObjectProperty<ButtonVariant> variantProperty() {
        return variant;
    }

    /** Returns the variant. */
    public ButtonVariant getVariant() {
        return variant.get();
    }

    /**
     * Sets the variant and updates the style class.
     *
     * @param variant the new variant
     */
    public void setVariant(ButtonVariant variant) {
        ButtonVariant old = this.variant.get();
        this.variant.set(variant == null ? ButtonVariant.FILLED : variant);
        updateStyleClass(old, this.variant.get());
    }

    /** Returns the size property. */
    public ObjectProperty<ButtonSize> sizeProperty() {
        return size;
    }

    /**
     * Returns the Expressive size step.
     *
     * @return the size, never {@code null}
     */
    public ButtonSize getSize() {
        ButtonSize current = size.get();
        return current == null ? ButtonSize.SMALL : current;
    }

    /**
     * Sets the Expressive size step.
     *
     * @param value the size, {@code null} restores {@link ButtonSize#SMALL}
     */
    public void setSize(ButtonSize value) {
        size.set(value == null ? ButtonSize.SMALL : value);
    }

    /** Returns the button-shape property (named apart from {@code Region.shape}). */
    public ObjectProperty<ButtonShape> buttonShapeProperty() {
        return shape;
    }

    /**
     * Returns the Expressive button shape.
     *
     * @return the shape, never {@code null}
     */
    public ButtonShape getButtonShape() {
        ButtonShape current = shape.get();
        return current == null ? ButtonShape.ROUND : current;
    }

    /**
     * Sets the Expressive button shape.
     *
     * @param value the shape, {@code null} restores {@link ButtonShape#ROUND}
     */
    public void setButtonShape(ButtonShape value) {
        shape.set(value == null ? ButtonShape.ROUND : value);
    }

    /**
     * Applies the size's container height as the control's minimum height. The stylesheet carries
     * the same number (pinned by {@code ButtonSizeCssTest}); this keeps the geometry right when a
     * skin is built before the scene applies CSS.
     */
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

    /**
     * Returns the wrapLabel property. When {@code true} the label may wrap onto several lines and
     * the button can shrink below its single-line width. Default {@code false} (min width equals
     * the preferred width, label never wraps).
     *
     * @return the wrapLabel property
     */
    public BooleanProperty wrapLabelProperty() {
        return wrapLabel;
    }

    /**
     * Returns whether the label may wrap.
     *
     * @return {@code true} if wrapping is enabled
     */
    public boolean isWrapLabel() {
        return wrapLabel.get();
    }

    /**
     * Sets whether the label may wrap onto several lines (opt-in, default {@code false}).
     *
     * @param wrapLabel {@code true} to allow wrapping and shrinking
     */
    public void setWrapLabel(boolean wrapLabel) {
        this.wrapLabel.set(wrapLabel);
    }

    /** Skin: background + state layer + icon/label content + clipped ripple. */
    static final class ButtonSkin extends SkinBase<M3Button> {
        /** Keyboard-press feedback: mirrors the pressed state-layer while Space/Enter is held. */
        private static final javafx.css.PseudoClass KEY_ARMED_PC =
                javafx.css.PseudoClass.getPseudoClass("key-armed");

        private final StackPane root = new StackPane();
        /** Focus indicator, drawn outside the container: secondary, 3dp, 2dp offset. */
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
        /** Clips the ripple to the container's corner radius (round or square, per size). */
        private final Rectangle clip = new Rectangle();

        ButtonSkin(M3Button control) {
            super(control);
            background.getStyleClass().add("m3-button-bg");
            background.setMouseTransparent(true);
            // The ring is its own node rather than a border on the background: a border there
            // replaced the outlined variant's 1px outline, and it had to be drawn in the fill
            // colour on filled buttons, which made keyboard focus invisible. A separate node can
            // sit 2px clear of the container in md.sys.color.secondary on every variant.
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
            // Paint order: background, ripple, content, state layer — the ripple spreads over
            // the container but never covers the text.
            root.getChildren().addAll(focusRing, background, ripplePane, content, stateLayer);
            getChildren().add(root);
            syncGraphic();
            // The ripple is clipped to the container's own corner radius: half the height on a
            // round button, the size's square corner on a square one (ButtonSizeCssTest pins the
            // stylesheet to the same numbers).
            clip.widthProperty().bind(root.widthProperty());
            clip.heightProperty().bind(root.heightProperty());
            ripplePane.setClip(clip);
            StateLayer.bind(control, stateLayer);
            Ripple.attach(control, ripplePane, this::resolveInk);
            // No press scale: M3 has no geometric squash on press. The state layer (10% pressed)
            // and the ripple are the whole press feedback, and the 0.97 this used to apply was a
            // library invention that shrank the button's text with it.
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
            // The shared state layer tracks mouse presses only; mirror Space/Enter holds onto a
            // pseudo-class so keyboard activation shows the same pressed feedback.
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

        /**
         * Sizes the icon slot, and an {@code M3Icon} graphic with it, to the size's token icon
         * edge. A caller that hands in an {@code M3Icon} is asking this button to lay it out, so
         * the icon follows the size step instead of keeping whatever size it was built with.
         */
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

        /** Sets the ripple clip to the resting corner radius of the current size and shape. */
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
