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

@SuppressWarnings("this-escape")
@DefaultProperty("content")
public class M3Card extends Control {

    private final ObjectProperty<CardVariant> variant =
            new SimpleObjectProperty<>(this, "variant", CardVariant.ELEVATED);
    private final BooleanProperty clickable = new SimpleBooleanProperty(this, "clickable", false);

    final StackPane contentHolder = new StackPane();

    public M3Card() {
        this(CardVariant.ELEVATED);
    }

    public M3Card(CardVariant variant) {
        getStyleClass().add("m3-card");
        setVariant(variant);
        variantProperty().addListener((obs, oldV, newV) -> updateStyleClass(oldV, newV));
        clickableProperty().addListener((obs, oldV, nowClickable) -> {
            setFocusTraversable(nowClickable);
            setAccessibleRole(nowClickable ? AccessibleRole.BUTTON : AccessibleRole.NODE);
            pseudoClassStateChanged(
                    javafx.css.PseudoClass.getPseudoClass("clickable"), nowClickable);
        });
        setAccessibleRole(AccessibleRole.NODE);
        setFocusTraversable(false);
    }

    public static M3Card of(CardVariant variant, Node content) {
        M3Card card = new M3Card(variant);
        card.setContent(content);
        return card;
    }

    public static M3Card glass() {
        return new M3Card(CardVariant.GLASS);
    }

    public static M3Card glass(Node content) {
        return of(CardVariant.GLASS, content);
    }

    public ObjectProperty<CardVariant> variantProperty() {
        return variant;
    }

    public CardVariant getVariant() {
        return variant.get();
    }

    public void setVariant(CardVariant variant) {
        CardVariant old = this.variant.get();
        this.variant.set(variant == null ? CardVariant.ELEVATED : variant);
        updateStyleClass(old, this.variant.get());
    }

    public BooleanProperty clickableProperty() {
        return clickable;
    }

    public boolean isClickable() {
        return clickable.get();
    }

    public void setClickable(boolean clickable) {
        this.clickable.set(clickable);
    }

    private final ObjectProperty<Node> content = new SimpleObjectProperty<>(this, "content");

    public ObjectProperty<Node> contentProperty() {
        return content;
    }

    public Node getContent() {
        return content.get();
    }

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

    static final class CardSkin extends SkinBase<M3Card> {
        private final StackPane root = new StackPane();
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
            root.getChildren().addAll(ripplePane, card.contentHolder);
            focusRing.getStyleClass().add("m3-card-focus-ring");
            focusRing.setMouseTransparent(true);
            focusRing.setManaged(false);
            getChildren().addAll(root, focusRing);
            Rectangle clip = new Rectangle();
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
