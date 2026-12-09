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

@SuppressWarnings("this-escape")
public class M3Carousel extends Region {

    public enum CarouselLayout {
        MULTI_BROWSE,
        HERO
    }

    private final ObjectProperty<CarouselLayout> layoutMode =
            new SimpleObjectProperty<>(this, "layoutMode", CarouselLayout.MULTI_BROWSE);
    private final IntegerProperty activeIndex =
            new SimpleIntegerProperty(this, "activeIndex", 0);

    private final ReadOnlyBooleanWrapper canScrollPrev =
            new ReadOnlyBooleanWrapper(this, "canScrollPrev", false);

    private final ReadOnlyBooleanWrapper canScrollNext =
            new ReadOnlyBooleanWrapper(this, "canScrollNext", false);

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

    public M3Carousel() {
        this(CarouselLayout.MULTI_BROWSE);
    }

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
            javafx.application.Platform.runLater(this::updateNavState);
            updateCarouselAccessibleText();
        });
        viewport.widthProperty().addListener((obs, oldW, newW) -> updateNavState());

        prevButton.setOnAction(e -> scrollPrev());
        nextButton.setOnAction(e -> scrollNext());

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
                }
            }
        });
        activeIndex.addListener((obs, oldV, newV) -> updateCarouselAccessibleText());

        initDragGestures();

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

    public ObservableList<Node> getItems() {
        return items;
    }

    public ObjectProperty<CarouselLayout> layoutModeProperty() {
        return layoutMode;
    }

    public CarouselLayout getLayoutMode() {
        return layoutMode.get();
    }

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

    public void scrollPrev() {
        if (getActiveIndex() > 0) {
            setActiveIndex(getActiveIndex() - 1);
        }
    }

    public void scrollNext() {
        if (getActiveIndex() < items.size() - 1) {
            setActiveIndex(getActiveIndex() + 1);
        }
    }

    public ReadOnlyBooleanProperty canScrollPrevProperty() {
        return canScrollPrev.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty canScrollNextProperty() {
        return canScrollNext.getReadOnlyProperty();
    }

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
        return contentHeight(180);
    }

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

