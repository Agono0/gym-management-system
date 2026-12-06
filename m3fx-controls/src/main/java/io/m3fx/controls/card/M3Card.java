package io.m3fx.controls.card;

import java.util.Locale;
import javafx.beans.DefaultProperty;
import io.m3fx.core.token.ShapeTokens;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import javafx.scene.control.SkinBase;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;

/**
 * M3 card: elevated, filled, outlined and liquid glass variants with clickable support.
 *
 * <p>See <a href="https://m3.material.io/components/cards/overview">M3 cards</a>. Medium shape
 * (12dp), label/body type for content. Clickable cards fire an action on click, Space and Enter.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
@DefaultProperty("content")
public class M3Card extends Control {

    private final ObjectProperty<CardVariant> variant =
            new SimpleObjectProperty<>(this, "variant", CardVariant.ELEVATED);
    private final BooleanProperty clickable = new SimpleBooleanProperty(this, "clickable", false);

    /** Content holder filled by the skin. */
    final StackPane contentHolder = new StackPane();

    /** Creates an elevated card. */
    public M3Card() {
        this(CardVariant.ELEVATED);
    }

    /**
     * Creates a card with a variant.
     *
     * @param variant the card variant
     */
    public M3Card(CardVariant variant) {
        getStyleClass().add("m3-card");
        setVariant(variant);
        variantProperty().addListener((obs, oldV, newV) -> updateStyleClass(oldV, newV));
        clickableProperty().addListener((obs, oldV, nowClickable) -> {
            setFocusTraversable(nowClickable);
            // A clickable card behaves (and announces) like a button; a static one stays a node.
            setAccessibleRole(nowClickable ? AccessibleRole.BUTTON : AccessibleRole.NODE);
            pseudoClassStateChanged(
                    javafx.css.PseudoClass.getPseudoClass("clickable"), nowClickable);
        });
        setAccessibleRole(AccessibleRole.NODE);
        setFocusTraversable(false);
    }

    /**
     * Creates a card wrapping content.
     *
     * @param variant the variant
     * @param content the card content
     * @return the card
     */
    public static M3Card of(CardVariant variant, Node content) {
        M3Card card = new M3Card(variant);
        card.setContent(content);
        return card;
    }

    /**
     * Creates a liquid glass card.
     *
     * @return the glass card
     */
    public static M3Card glass() {
        return new M3Card(CardVariant.GLASS);
    }

    /**
     * Creates a liquid glass card wrapping content.
     *
     * @param content the card content
     * @return the glass card
     */
    public static M3Card glass(Node content) {
        return of(CardVariant.GLASS, content);
    }

    /** Returns the variant property. */
    public ObjectProperty<CardVariant> variantProperty() {
        return variant;
    }

    /** Returns the variant. */
    public CardVariant getVariant() {
        return variant.get();
    }

    /**
     * Sets the variant.
     *
     * @param variant the new variant
     */
    public void setVariant(CardVariant variant) {
        CardVariant old = this.variant.get();
        this.variant.set(variant == null ? CardVariant.ELEVATED : variant);
        updateStyleClass(old, this.variant.get());
    }

    /** Returns the clickable property. */
    public BooleanProperty clickableProperty() {
        return clickable;
    }

    /** Returns whether the card is clickable. */
    public boolean isClickable() {
        return clickable.get();
    }

    /**
     * Sets whether the card reacts to click/keyboard activation like a button.
     *
     * @param clickable {@code true} to make the card clickable
     */
    public void setClickable(boolean clickable) {
        this.clickable.set(clickable);
    }

    /** Content node property (FXML-settable). */
    private final ObjectProperty<Node> content = new SimpleObjectProperty<>(this, "content");

    /** Returns the content property. */
    public ObjectProperty<Node> contentProperty() {
        return content;
    }

    /** Returns the card content, may be {@code null}. */
    public Node getContent() {
        return content.get();
    }

    /**
     * Sets the card content.
     *
     * @param content content node
     */
    public void setContent(Node content) {
        this.content.set(content);
        contentHolder.getChildren().setAll(content);
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new CardSkin(this);
    }

    private void updateStyleClass(CardVariant oldV, CardVariant newV) {
        if (oldV != null) {
            getStyleClass().remove("m3-card-" + oldV.name().toLowerCase(Locale.ROOT));
            if (oldV == CardVariant.GLASS) {
                getStyleClass().remove("glass-card");
            }
        }
        if (newV != null) {
            if (!getStyleClass().contains("m3-card-" + newV.name().toLowerCase(Locale.ROOT))) {
                getStyleClass().add("m3-card-" + newV.name().toLowerCase(Locale.ROOT));
            }
            if (newV == CardVariant.GLASS && !getStyleClass().contains("glass-card")) {
                getStyleClass().add("glass-card");
            }
        }
    }

    /** Skin laying out the card content with padding, ripple and hover elevation. */
    static final class CardSkin extends SkinBase<M3Card> {
        private final StackPane root = new StackPane();
        /** Focus indicator drawn outside the container: secondary, 3dp, 2dp offset. */
        private final Region focusRing = new Region();
        private final Pane ripplePane = new Pane();
        private io.m3fx.core.token.ElevationLevel currentElevation =
                io.m3fx.core.token.ElevationLevel.LEVEL1;
        private final javafx.event.EventHandler<javafx.scene.input.MouseEvent> clickHandler;
        private final javafx.event.EventHandler<javafx.scene.input.KeyEvent> keyHandler;
        private final javafx.beans.value.ChangeListener<Boolean> hoverListener;
        private final javafx.beans.value.ChangeListener<CardVariant> variantListener;
        private final javafx.beans.value.ChangeListener<Boolean> clickableListener;

        CardSkin(M3Card card) {
            super(card);
            card.contentHolder.getStyleClass().add("m3-card-content");
            ripplePane.getStyleClass().add("m3-card-ripple");
            // Paint order: ripple under content — the card background shows the ripple,
            // the content text stays on top.
            root.getChildren().addAll(ripplePane, card.contentHolder);
            focusRing.getStyleClass().add("m3-card-focus-ring");
            focusRing.setMouseTransparent(true);
            focusRing.setManaged(false);
            getChildren().addAll(root, focusRing);
            Rectangle clip = new Rectangle();
            // Card shape = medium corner (md.sys.shape.corner-medium, 12dp) — the ShapeTokens
            // lookup agrees with .m3-card's 12px CSS radius.
            clip.setArcWidth(ShapeTokens.MEDIUM);
            clip.setArcHeight(ShapeTokens.MEDIUM);
            clip.widthProperty().bind(root.widthProperty());
            clip.heightProperty().bind(root.heightProperty());
            ripplePane.setClip(clip);
            io.m3fx.controls.internal.Ripple.attach(
                    card,
                    ripplePane,
                    () -> io.m3fx.controls.internal.ThemeColors.resolve(
                            card, io.m3fx.core.theme.ColorRole.ON_SURFACE));
            hoverListener = (obs, oldV, hover) -> updateElevation();
            variantListener = (obs, oldV, newV) -> updateElevation();
            // No press scale: M3 has no geometric squash on press. .m3-card-*:clickable:hover
            // and :pressed already paint the on-surface 8%/10% state layer over the variant
            // surface, and the 0.97 this applied shrank the card's content with it.
            clickableListener = (obs, oldV, nowClickable) -> updateElevation();
            card.hoverProperty().addListener(hoverListener);
            card.variantProperty().addListener(variantListener);
            card.clickableProperty().addListener(clickableListener);
            updateElevation();
            clickHandler = e -> {
                if (card.isClickable()) {
                    card.fireEvent(new javafx.event.ActionEvent(card, null));
                }
            };
            keyHandler = e -> {
                if (card.isClickable()
                        && (e.getCode() == javafx.scene.input.KeyCode.SPACE
                                || e.getCode() == javafx.scene.input.KeyCode.ENTER)) {
                    card.fireEvent(new javafx.event.ActionEvent(card, null));
                    e.consume();
                }
            };
            card.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, clickHandler);
            card.addEventHandler(javafx.scene.input.KeyEvent.KEY_PRESSED, keyHandler);
        }

        @Override
        protected void layoutChildren(double x, double y, double w, double h) {
            super.layoutChildren(x, y, w, h);
            // Ring sits 2dp off the container edge with a 3dp line: 5dp outside the card bounds,
            // so the card's own size and any parent padding stay exactly as they were.
            focusRing.resizeRelocate(-5, -5,
                    getSkinnable().getWidth() + 10, getSkinnable().getHeight() + 10);
        }

        @Override
        public void dispose() {
            M3Card card = getSkinnable();
            if (card != null) {
                card.removeEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, clickHandler);
                card.removeEventHandler(javafx.scene.input.KeyEvent.KEY_PRESSED, keyHandler);
                card.hoverProperty().removeListener(hoverListener);
                card.variantProperty().removeListener(variantListener);
                card.clickableProperty().removeListener(clickableListener);
                io.m3fx.controls.internal.MotionUtil.removePressScale(card);
                io.m3fx.controls.internal.Ripple.detach(card, ripplePane);
            }
            super.dispose();
        }

        private void updateElevation() {
            M3Card card = getSkinnable();
            io.m3fx.core.token.ElevationLevel next;
            if (card.getVariant() == CardVariant.ELEVATED) {
                // Spec: elevated card level 1 at rest, level 2 on hover, level 1 pressed
                // (docs/SPEC_NOTES/card-field-selection-chips.md).
                if (card.isClickable() && card.isPressed()) {
                    next = io.m3fx.core.token.ElevationLevel.LEVEL1;
                } else if (card.isClickable() && card.isHover()) {
                    next = io.m3fx.core.token.ElevationLevel.LEVEL2;
                } else {
                    next = io.m3fx.core.token.ElevationLevel.LEVEL1;
                }
            } else {
                next = io.m3fx.core.token.ElevationLevel.LEVEL0;
            }
            javafx.scene.paint.Color shadow =
                    io.m3fx.controls.internal.ThemeColors.resolve(
                            card, io.m3fx.core.theme.ColorRole.SHADOW);
            io.m3fx.controls.internal.ElevationShadow.animateTo(
                    card, currentElevation, next, shadow);
            currentElevation = next;
        }
    }
}
