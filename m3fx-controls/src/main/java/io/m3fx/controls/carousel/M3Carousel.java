package io.m3fx.controls.carousel;

import io.m3fx.controls.common.M3ControlText;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.IconButtonVariant;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.internal.SpringAnimation;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;

/**
 * M3 Carousel component displaying scrollable cards with dynamic sizing, rounded corners,
 * and spring-driven snapping physics.
 *
 * <p>See <a href="https://m3.material.io/components/carousel/overview">M3 Carousels</a>.
 * Supports Multi-browse and Hero configurations with interactive drag, button scrolling and
 * keyboard navigation (Left/Right move the active item, Home/End jump to the first/last).
 * Uses the pagination accessibility role and announces {@code "Slide <n> of <m>"} so screen
 * readers report the position.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3Carousel extends Region {

    /** Carousel layout configurations. */
    public enum CarouselLayout {
        MULTI_BROWSE,
        HERO
    }

    private final ObjectProperty<CarouselLayout> layoutMode =
            new SimpleObjectProperty<>(this, "layoutMode", CarouselLayout.MULTI_BROWSE);
    private final IntegerProperty activeIndex =
            new SimpleIntegerProperty(this, "activeIndex", 0);

    /**
     * Whether the strip has content beyond its left edge. A page that drives this carousel from
     * its own controls mirrors this instead of leaving an arrow that looks live and moves nothing.
     */
    private final ReadOnlyBooleanWrapper canScrollPrev =
            new ReadOnlyBooleanWrapper(this, "canScrollPrev", false);

    /**
     * Whether the strip has content beyond its right edge, the same condition the carousel's own
     * next arrow uses.
     */
    private final ReadOnlyBooleanWrapper canScrollNext =
            new ReadOnlyBooleanWrapper(this, "canScrollNext", false);

    /**
     * Vertical breathing room inside the track. The viewport clip follows the control bounds,
     * so without this the cards sit flush against the clip and lose their top/bottom borders
     * and rounded corners. Counted in the computed heights so cards still get their full
     * preferred height instead of being squeezed by the padding.
     */
    private static final double TRACK_VERTICAL_PADDING = 8;

    private final ObservableList<Node> items = FXCollections.observableArrayList();
    private final HBox track = new HBox(12);
    private final Pane viewport = new Pane(track);
    private final Rectangle clipRect = new Rectangle();

    private final M3IconButton prevButton =
            new M3IconButton(M3Icon.symbol("arrow_back"), IconButtonVariant.FILLED);
    private final M3IconButton nextButton =
            new M3IconButton(M3Icon.symbol("arrow_forward"), IconButtonVariant.FILLED);

    private double dragStartX;
    private double trackStartTranslateX;

    /** Creates an empty carousel with Multi-browse layout. */
    public M3Carousel() {
        this(CarouselLayout.MULTI_BROWSE);
    }

    /**
     * Creates an empty carousel with a specific layout.
     *
     * @param layout layout configuration
     */
    public M3Carousel(CarouselLayout layout) {
        getStyleClass().add("m3-carousel");
        setLayoutMode(layout);

        track.setAlignment(Pos.CENTER_LEFT);
        track.getStyleClass().add("m3-carousel-track");

        viewport.setClip(clipRect);
        clipRect.widthProperty().bind(viewport.widthProperty());
        clipRect.heightProperty().bind(viewport.heightProperty());

        prevButton.setAccessibleText(
                M3ControlText.text("control.carousel.previous", "Previous carousel item"));
        nextButton.setAccessibleText(M3ControlText.text("control.carousel.next", "Next carousel item"));
        prevButton.getStyleClass().add("m3-carousel-nav-prev");
        nextButton.getStyleClass().add("m3-carousel-nav-next");

        StackPane.setAlignment(prevButton, Pos.CENTER_LEFT);
        StackPane.setAlignment(nextButton, Pos.CENTER_RIGHT);
        StackPane.setMargin(prevButton, new javafx.geometry.Insets(0, 0, 0, 4));
        StackPane.setMargin(nextButton, new javafx.geometry.Insets(0, 4, 0, 0));

        StackPane overlayContainer = new StackPane(viewport, prevButton, nextButton);
        overlayContainer.setPickOnBounds(false);
        getChildren().add(overlayContainer);

        items.addListener((ListChangeListener<Node>) c -> {
            track.getChildren().setAll(items);
            updateNavState();
            // The cards have no measured width until the next layout pass, and getTotalTrackWidth()
            // falls back to their pref width until then. So the state computed here can report
            // "nothing to scroll" — both arrows hidden and disabled — while the strip is already
            // wider than the viewport and a card is clipped at the edge. Recompute once the layout
            // has run, and again whenever the viewport itself resizes.
            javafx.application.Platform.runLater(this::updateNavState);
            updateCarouselAccessibleText();
        });
        viewport.widthProperty().addListener((obs, oldW, newW) -> updateNavState());

        prevButton.setOnAction(e -> scrollPrev());
        nextButton.setOnAction(e -> scrollNext());

        // Keyboard navigation + a11y: the carousel is one focusable group; arrow keys move the
        // active item like the arrow buttons, Home/End jump to the ends, and the accessible text
        // announces the position ("Slide 2 of 5") whenever it changes.
        setFocusTraversable(true);
        setAccessibleRole(AccessibleRole.PAGINATION);
        addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (items.isEmpty()) {
                return;
            }
            switch (e.getCode()) {
                case LEFT -> {
                    e.consume();
                    scrollPrev();
                }
                case RIGHT -> {
                    e.consume();
                    scrollNext();
                }
                case HOME -> {
                    e.consume();
                    setActiveIndex(0);
                }
                case END -> {
                    e.consume();
                    setActiveIndex(items.size() - 1);
                }
                default -> {
                    // other keys are not carousel navigation
                }
            }
        });
        activeIndex.addListener((obs, oldV, newV) -> updateCarouselAccessibleText());

        initDragGestures();

        // Height is content-driven: computeMinHeight/computePrefHeight measure the tallest item.
        // Pinning the properties here (180/260) overrode both and clipped taller cards, which is
        // how the Arabic membership tier cards lost their title row.
        setPrefWidth(600);

        activeIndexProperty().addListener((obs, oldV, newV) -> snapToIndex(newV.intValue()));
        widthProperty().addListener((obs, o, n) -> snapToIndex(getActiveIndex()));
        updateNavState();
    }

    private void initDragGestures() {
        viewport.addEventHandler(MouseEvent.MOUSE_PRESSED, e -> {
            dragStartX = e.getX();
            trackStartTranslateX = track.getTranslateX();
            SpringAnimation.stop(track.translateXProperty());
        });

        viewport.addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> {
            double maxScroll = getMaxScroll();
            if (maxScroll <= 0) return;
            double dx = e.getX() - dragStartX;
            double candidate = trackStartTranslateX + dx;
            if (candidate > 0) {
                candidate = candidate * 0.3;
            } else if (candidate < -maxScroll) {
                double over = candidate + maxScroll;
                candidate = -maxScroll + over * 0.3;
            }
            track.setTranslateX(candidate);
        });

        viewport.addEventHandler(MouseEvent.MOUSE_RELEASED, e -> {
            double maxScroll = getMaxScroll();
            if (maxScroll <= 0) {
                snapToIndex(0);
                return;
            }
            double currentX = track.getTranslateX();
            int bestIndex = 0;
            double bestDist = Double.MAX_VALUE;
            for (int i = 0; i < items.size(); i++) {
                double offset = -getItemOffset(i);
                offset = Math.max(-maxScroll, Math.min(0, offset));
                double dist = Math.abs(currentX - offset);
                if (dist < bestDist) {
                    bestDist = dist;
                    bestIndex = i;
                }
            }
            setActiveIndex(bestIndex);
            snapToIndex(bestIndex);
        });
    }

    /** Returns the observable list of carousel items. */
    public ObservableList<Node> getItems() {
        return items;
    }

    public ObjectProperty<CarouselLayout> layoutModeProperty() {
        return layoutMode;
    }

    public CarouselLayout getLayoutMode() {
        return layoutMode.get();
    }

    /**
     * Applies the layout style class: {@code m3-carousel-} plus the layout name, lower-cased and
     * hyphenated — {@code m3-carousel-multi-browse}, {@code m3-carousel-hero}.
     *
     * <p>The underscore form {@code m3-carousel-multi_browse} stays on the control as an alias.
     * That was the published name while the slug was the raw enum name, so app stylesheets that
     * target it keep matching; new code should target the hyphenated name. The alias is dropped
     * and re-added with the layout, so only the active layout's two classes are ever present.
     *
     * @param layout layout configuration
     */
    public void setLayoutMode(CarouselLayout layout) {
        this.layoutMode.set(layout);
        getStyleClass().removeIf(s -> s.startsWith("m3-carousel-"));
        String legacy = layout.name().toLowerCase(java.util.Locale.ROOT);
        String slug = legacy.replace('_', '-');
        getStyleClass().add("m3-carousel-" + slug);
        if (!slug.equals(legacy)) {
            getStyleClass().add("m3-carousel-" + legacy);
        }
    }

    public IntegerProperty activeIndexProperty() {
        return activeIndex;
    }

    public int getActiveIndex() {
        return activeIndex.get();
    }

    public void setActiveIndex(int index) {
        this.activeIndex.set(index);
    }

    /** Scrolls to the previous item. */
    public void scrollPrev() {
        if (getActiveIndex() > 0) {
            setActiveIndex(getActiveIndex() - 1);
        }
    }

    /** Scrolls to the next item. */
    public void scrollNext() {
        if (getActiveIndex() < items.size() - 1) {
            setActiveIndex(getActiveIndex() + 1);
        }
    }

    /**
     * Reports whether the strip can move back. False when every card fits (or there is only one),
     * which is the state a page's own prev control should show as disabled.
     *
     * @return the can-scroll-back property
     */
    public ReadOnlyBooleanProperty canScrollPrevProperty() {
        return canScrollPrev.getReadOnlyProperty();
    }

    /**
     * Reports whether the strip can move forward.
     *
     * @return the can-scroll-forward property
     */
    public ReadOnlyBooleanProperty canScrollNextProperty() {
        return canScrollNext.getReadOnlyProperty();
    }

    /** Announces the carousel position ("Slide <n> of <m>") for screen readers. */
    private void updateCarouselAccessibleText() {
        int count = items.size();
        if (count == 0) {
            setAccessibleText(M3ControlText.text("control.carousel.empty", "Empty carousel"));
            return;
        }
        int index = Math.min(Math.max(getActiveIndex(), 0), count - 1);
        setAccessibleText(M3ControlText.text(
                "control.carousel.slideOf", "Slide {0} of {1}",
                String.valueOf(index + 1), String.valueOf(count)));
    }

    private double getItemOffset(int index) {
        double offset = 0;
        double spacing = track.getSpacing();
        for (int i = 0; i < index && i < items.size(); i++) {
            Node node = items.get(i);
            double w = node instanceof Region r ? (r.getWidth() > 0 ? r.getWidth() : r.getPrefWidth()) : 200.0;
            offset += w + spacing;
        }
        return offset;
    }

    private double getTotalTrackWidth() {
        double total = 0;
        double spacing = track.getSpacing();
        for (int i = 0; i < items.size(); i++) {
            Node node = items.get(i);
            double w = node instanceof Region r ? (r.getWidth() > 0 ? r.getWidth() : r.getPrefWidth()) : 200.0;
            total += w;
            if (i > 0) total += spacing;
        }
        javafx.geometry.Insets insets = track.getInsets();
        if (insets != null) {
            total += insets.getLeft() + insets.getRight();
        }
        return total;
    }

    private double getMaxScroll() {
        double viewportW = viewport.getWidth() > 0 ? viewport.getWidth() : (getWidth() > 0 ? getWidth() : getPrefWidth());
        double totalW = getTotalTrackWidth();
        return Math.max(0, totalW - viewportW);
    }

    private void snapToIndex(int index) {
        double maxScroll = getMaxScroll();
        if (maxScroll <= 1.0) {
            SpringAnimation.animate(track.translateXProperty(), 0.0, SpringAnimation.DEFAULT, this::updateNavState);
            updateNavState();
            return;
        }
        double targetOffset = getItemOffset(index);
        double targetX = -Math.min(targetOffset, maxScroll);
        SpringAnimation.animate(track.translateXProperty(), targetX, SpringAnimation.DEFAULT, this::updateNavState);
        updateNavState();
    }

    private void updateNavState() {
        double maxScroll = getMaxScroll();
        if (maxScroll <= 1.0) {
            prevButton.setVisible(false);
            nextButton.setVisible(false);
            prevButton.setDisable(true);
            nextButton.setDisable(true);
            canScrollPrev.set(false);
            canScrollNext.set(false);
            track.setAlignment(Pos.CENTER);
            track.setPadding(new javafx.geometry.Insets(TRACK_VERTICAL_PADDING, 8, TRACK_VERTICAL_PADDING, 8));
        } else {
            track.setAlignment(Pos.CENTER_LEFT);
            track.setPadding(new javafx.geometry.Insets(TRACK_VERTICAL_PADDING, 36, TRACK_VERTICAL_PADDING, 36));
            double currentX = track.getTranslateX();
            boolean atStart = currentX >= -2.0;
            boolean atEnd = currentX <= -maxScroll + 2.0;

            prevButton.setVisible(true);
            nextButton.setVisible(true);
            prevButton.setDisable(atStart);
            nextButton.setDisable(atEnd);
            prevButton.setOpacity(atStart ? 0.35 : 1.0);
            nextButton.setOpacity(atEnd ? 0.35 : 1.0);
            canScrollPrev.set(!atStart);
            canScrollNext.set(!atEnd);
        }
    }

    @Override
    protected double computePrefWidth(double height) {
        return Math.max(600, getTotalTrackWidth());
    }

    @Override
    protected double computeMinWidth(double height) {
        return 320;
    }

    @Override
    protected double computePrefHeight(double width) {
        return contentHeight(260);
    }

    @Override
    protected double computeMinHeight(double width) {
        // The track is resized to exactly this height in layoutChildren, so a minimum below the
        // tallest card clips its content instead of scrolling it. Arabic tier cards wrap one
        // line taller than the English ones and lost their title row this way.
        return contentHeight(180);
    }

    /**
     * Tallest item preference plus the track's vertical padding, never below {@code floor}:
     * the height the cards actually need. The padding is part of the result because the track
     * is resized to exactly this height, so without it the padding would squeeze the cards
     * (see {@link #TRACK_VERTICAL_PADDING}).
     */
    private double contentHeight(double floor) {
        double maxH = floor;
        for (Node node : items) {
            if (node instanceof Region r) {
                maxH = Math.max(maxH, r.prefHeight(-1));
            }
        }
        return maxH + 2 * TRACK_VERTICAL_PADDING;
    }

    @Override
    protected void layoutChildren() {
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        viewport.resizeRelocate(0, 0, w, h);

        double totalTrackW = getTotalTrackWidth();
        double trackW = Math.max(w, totalTrackW);
        track.resize(trackW, h);
        track.setMinHeight(h);
        track.setPrefHeight(h);
        track.setMaxHeight(h);

        for (Node child : getChildren()) {
            if (child != viewport) {
                child.resizeRelocate(0, 0, w, h);
            }
        }
        updateNavState();
    }
}

