package io.m3fx.controls.overlay;

import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.overlay.OverlayLayer;
import io.m3fx.controls.sheet.M3BottomSheet;
import io.m3fx.controls.sheet.M3SideSheet;
import io.m3fx.controls.status.M3StatusBar;
import io.m3fx.controls.status.M3StatusStrip;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

@SuppressWarnings("this-escape")
public class M3Overlay extends StackPane {

    private final OverlayLayer layer = new OverlayLayer();

    private M3StatusBar floatingStatusBar;

    private Node statusAnchor;

    private static final double STATUS_MARGIN = 24;

    private static final double STATUS_BOTTOM_MARGIN = 32;

    private double statusBottomMargin = STATUS_BOTTOM_MARGIN;

    public M3Overlay() {
        getChildren().add(layer);
        setPickOnBounds(false);
    }

    public OverlayHost getLayer() {
        return layer;
    }

    public void showDialog(M3Dialog dialog) {
        dialog.showIn(layer);
    }

    public void showSheet(M3BottomSheet sheet) {
        sheet.showIn(layer);
    }

    public void showSheet(M3SideSheet sheet) {
        sheet.showIn(layer);
    }

    public void showStatus(String message) {
        statusBar().show(message);
    }

    public void showStatus(String message, M3StatusStrip.Variant variant) {
        statusBar().show(message, variant);
    }

    public void showStatus(String message, String actionLabel, Runnable onAction) {
        statusBar().show(message, actionLabel, onAction);
    }

    public void showStatus(String message, M3StatusStrip.Variant variant, String actionLabel,
                           Runnable onAction) {
        statusBar().show(message, variant, actionLabel, onAction);
    }

    public void showError(String message) {
        statusBar().show(message, M3StatusStrip.Variant.ERROR);
    }

    public void showSuccess(String message) {
        statusBar().show(message, M3StatusStrip.Variant.SUCCESS);
    }

    private M3StatusBar statusBar() {
        M3StatusBar presenter = M3StatusBar.findIn(getScene());
        if (presenter != null) {
            return presenter;
        }
        if (floatingStatusBar == null) {
            floatingStatusBar = new M3StatusBar();
            floatingStatusBar.markAsFloatingFallback();
            floatingStatusBar.setMaxWidth(M3StatusBar.FLOATING_MAX_WIDTH);
            floatingStatusBar.setMaxHeight(Region.USE_PREF_SIZE);
            StackPane.setAlignment(floatingStatusBar, Pos.BOTTOM_CENTER);
            floatingStatusBar.layoutBoundsProperty().addListener(
                    (obs, oldBounds, bounds) -> alignStatusBar());
            StackPane.setMargin(floatingStatusBar, new Insets(
                    0, STATUS_MARGIN, statusBottomMargin, STATUS_MARGIN));
            getChildren().add(floatingStatusBar);
        }
        return floatingStatusBar;
    }

    public void setStatusBottomMargin(double bottomMargin) {
        statusBottomMargin = Math.max(0, bottomMargin);
        if (floatingStatusBar != null && statusAnchor == null) {
            StackPane.setMargin(floatingStatusBar, new Insets(
                    0, STATUS_MARGIN, statusBottomMargin, STATUS_MARGIN));
        }
    }

    public void setStatusAnchor(Node anchor) {
        statusAnchor = anchor;
        if (anchor != null) {
            anchor.layoutBoundsProperty().addListener((obs, oldBounds, bounds) -> alignStatusBar());
        }
        alignStatusBar();
    }

    private void alignStatusBar() {
        if (floatingStatusBar == null) {
            return;
        }
        if (statusAnchor == null || getScene() == null || getHeight() <= 0) {
            if (floatingStatusBar.getTranslateY() != 0) {
                floatingStatusBar.setTranslateY(0);
            }
            return;
        }
        Bounds anchor = sceneToLocal(statusAnchor.localToScene(statusAnchor.getLayoutBounds()));
        double barHeight = floatingStatusBar.getHeight() > 0
                ? floatingStatusBar.getHeight()
                : floatingStatusBar.prefHeight(-1);
        if (anchor.getHeight() <= 0 || barHeight <= 0 || floatingStatusBar.getHeight() <= 0) {
            return;
        }
        double anchorCentre = anchor.getMinY() + anchor.getHeight() / 2;
        double barCentre = floatingStatusBar.getLayoutY() + floatingStatusBar.getHeight() / 2;
        double offset = anchorCentre - barCentre;
        if (Math.abs(floatingStatusBar.getTranslateY() - offset) > 0.5) {
            floatingStatusBar.setTranslateY(offset);
        }
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        alignStatusBar();
    }

    public void showModal(Node node) {
        layer.showModal(node);
    }

    public void dismiss() {
        layer.hide();
    }

    public boolean isShowing() {
        return layer.isShowing();
    }
}
