package io.m3fx.controls.overlay;

import io.m3fx.controls.internal.MotionUtil;
import io.m3fx.core.token.MotionTokens;

import io.m3fx.controls.overlay.OverlayHost;
import io.m3fx.core.token.StateOpacity;
import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;

public final class OverlayLayer extends StackPane implements OverlayHost {

    private static final double TRANSIENT_MAX_WIDTH = 560;

    private final Pane scrim = new Pane();
    private final StackPane sheetLayer = new StackPane();
    private final StackPane modalLayer = new StackPane();
    private final Pane anchoredLayer = new Pane();
    private final StackPane transientLayer = new StackPane();
    private Node anchoredPanel;
    private Runnable anchoredDismiss;
    private Node anchoredAnchor;
    private final List<Observable> anchoredNodeWatchers = new ArrayList<>();
    private final List<Observable> anchoredWindowWatchers = new ArrayList<>();
    private final InvalidationListener anchoredRepositionListener = obs -> {
        if (obs instanceof javafx.beans.value.ObservableValue<?> value) {
            value.getValue();
        }
        repositionAnchoredPanel();
    };

    public OverlayLayer() {
        getStyleClass().add("m3-overlay");
        scrim.getStyleClass().add("m3-scrim");
        scrim.setVisible(false);
        scrim.setOpacity(StateOpacity.SCRIM);

        sheetLayer.setAlignment(Pos.BOTTOM_CENTER);
        sheetLayer.setPickOnBounds(false);

        modalLayer.setAlignment(Pos.CENTER);
        modalLayer.setPickOnBounds(false);

        anchoredLayer.setPickOnBounds(false);

        transientLayer.setAlignment(Pos.BOTTOM_CENTER);
        transientLayer.setPickOnBounds(false);

        getChildren().addAll(scrim, sheetLayer, modalLayer, anchoredLayer, transientLayer);
        setPickOnBounds(false);
    }

    public void showModal(Node node) {
        modalLayer.getChildren().setAll(node);
        scrim.setVisible(true);
        scrim.setOnMouseClicked(e -> hideModal());
        MotionUtil.slideInSpring(node, 24);
        node.requestFocus();
    }

    public void hideModal() {
        modalLayer.getChildren().clear();
        updateScrim();
    }

    public void showTransient(Node node) {
        if (node instanceof Region region) {
            region.setMaxWidth(TRANSIENT_MAX_WIDTH);
            region.setMaxHeight(Region.USE_PREF_SIZE);
        }
        node.setPickOnBounds(false);
        transientLayer.getChildren().setAll(node);
        StackPane.setAlignment(node, Pos.BOTTOM_CENTER);
        MotionUtil.slideIn(node, 16, MotionTokens.DURATION_SHORT_4);
    }

    public void hideTransient() {
        transientLayer.getChildren().clear();
    }

    public void showSheet(Node node) {
        sheetLayer.getChildren().setAll(node);
        StackPane.setAlignment(node, Pos.BOTTOM_CENTER);
        scrim.setVisible(true);
        scrim.setOnMouseClicked(e -> hideSheet());
        if (node instanceof Region region) {
            region.setMaxWidth(Double.MAX_VALUE);
        }
        MotionUtil.slideInSpring(node, 48);
        node.requestFocus();
    }

    public void hideSheet() {
        sheetLayer.getChildren().clear();
        updateScrim();
    }

    public void hide() {
        hideAnchored();
        hideModal();
        hideSheet();
        hideTransient();
        updateScrim();
    }

    private void updateScrim() {
        boolean hasModal = !modalLayer.getChildren().isEmpty()
                || !sheetLayer.getChildren().isEmpty()
                || anchoredPanel != null;
        scrim.setVisible(hasModal);
        if (hasModal) {
            scrim.setOnMouseClicked(e -> {
                if (!modalLayer.getChildren().isEmpty()) {
                    hideModal();
                } else if (!sheetLayer.getChildren().isEmpty()) {
                    hideSheet();
                } else {
                    hideAnchored();
                }
            });
        } else {
            scrim.setOnMouseClicked(null);
        }
    }

    public void showAnchored(Node anchor, Node panel, Runnable onDismiss) {
        hideAnchored();
        scrim.setVisible(true);
        anchoredDismiss = onDismiss;
        scrim.setOnMouseClicked(e -> hideAnchored());
        anchoredPanel = panel;
        anchoredAnchor = anchor;
        anchoredLayer.getChildren().setAll(panel);
        positionAnchoredPanel(anchor, panel);
        watchAnchor(anchor);
        panel.requestFocus();
    }

    public void hideAnchored() {
        unwatchAnchor();
        if (anchoredPanel != null) {
            anchoredLayer.getChildren().remove(anchoredPanel);
            anchoredPanel = null;
            Runnable dismissed = anchoredDismiss;
            anchoredDismiss = null;
            updateScrim();
            if (dismissed != null) {
                dismissed.run();
            }
        }
    }

    boolean anchoredPanelIsWatched() {
        return !anchoredNodeWatchers.isEmpty() || !anchoredWindowWatchers.isEmpty();
    }

    public int transientChildrenCountForTesting() {
        return transientLayer.getChildren().size();
    }

    public int modalCountForTesting() {
        return modalLayer.getChildren().size();
    }

    public int sheetCountForTesting() {
        return sheetLayer.getChildren().size();
    }

    public Node transientNodeForTesting() {
        return transientLayer.getChildren().isEmpty()
                ? null : transientLayer.getChildren().get(0);
    }

    private void positionAnchoredPanel(Node anchor, Node panel) {
        Bounds bounds = anchor.localToScreen(anchor.getBoundsInLocal());
        if (bounds == null) {
            return;
        }
        Point2D origin = anchoredLayer.screenToLocal(bounds.getMinX(), bounds.getMinY());
        if (origin == null) {
            return;
        }
        panel.setTranslateX(origin.getX());
        panel.setTranslateY(origin.getY() + bounds.getHeight() + 4);
        if (panel instanceof Region region) {
            region.setMinWidth(bounds.getWidth());
            region.setMaxWidth(bounds.getWidth());
        }
    }

    private void watchAnchor(Node anchor) {
        unwatchAnchor();
        anchoredAnchor = anchor;
        watch(anchor.layoutBoundsProperty(), anchoredNodeWatchers, anchoredRepositionListener);
        watch(anchor.boundsInParentProperty(), anchoredNodeWatchers, anchoredRepositionListener);
        anchor.sceneProperty().addListener(this::anchoredSceneChanged);
        anchoredNodeWatchers.add(anchor.sceneProperty());
        anchoredSceneChanged(null, null, anchor.getScene());
    }

    private void unwatchAnchor() {
        for (Observable observable : anchoredNodeWatchers) {
            observable.removeListener(anchoredRepositionListener);
        }
        for (Observable observable : anchoredWindowWatchers) {
            observable.removeListener(anchoredRepositionListener);
        }
        anchoredNodeWatchers.clear();
        anchoredWindowWatchers.clear();
        if (anchoredAnchor != null) {
            anchoredAnchor.sceneProperty().removeListener(this::anchoredSceneChanged);
            anchoredAnchor = null;
        }
    }

    private void watch(Observable observable, List<Observable> into, InvalidationListener listener) {
        observable.addListener(listener);
        into.add(observable);
    }

    private void anchoredSceneChanged(Observable observable, Scene oldScene, Scene newScene) {
        for (Observable watcher : anchoredWindowWatchers) {
            watcher.removeListener(anchoredRepositionListener);
        }
        anchoredWindowWatchers.clear();
        Scene scene = newScene != null ? newScene : anchoredAnchor.getScene();
        if (scene == null) {
            repositionAnchoredPanel();
            return;
        }
        watch(scene.windowProperty(), anchoredWindowWatchers, anchoredRepositionListener);
        if (scene.getWindow() instanceof Window window) {
            watch(window.widthProperty(), anchoredWindowWatchers, anchoredRepositionListener);
            watch(window.heightProperty(), anchoredWindowWatchers, anchoredRepositionListener);
        }
        repositionAnchoredPanel();
    }

    private void repositionAnchoredPanel() {
        if (anchoredPanel != null && anchoredAnchor != null) {
            positionAnchoredPanel(anchoredAnchor, anchoredPanel);
        }
    }

    public boolean isShowing() {
        return !modalLayer.getChildren().isEmpty()
                || !sheetLayer.getChildren().isEmpty()
                || !transientLayer.getChildren().isEmpty()
                || anchoredPanel != null;
    }
}
