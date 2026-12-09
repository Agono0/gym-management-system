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

/**
 * Public M3 overlay facade resolving Decision #35.
 *
 * <p>Wraps the library's internal overlay layer to expose a clean public API for showing dialogs,
 * bottom sheets and side sheets without stage popups, plus the status surface an app uses to
 * answer an action. Pass the layer to other components through the public {@link OverlayHost}
 * interface returned by {@link #getLayer()}.
 *
 * <p>Status feedback is not an overlay any more. {@link #showStatus(String)} routes to the
 * {@link M3StatusBar} registered for this overlay's scene (the inline bar the app shell puts in
 * its layout), and only falls back to a bounded bar inside this overlay when the scene has none
 * (standalone screens, previews, tests). The surface it replaces was a snackbar shown in a
 * full-size transient layer: that layer's node was stretched to the whole scene with
 * {@code pickOnBounds} on, so while a message was visible every click in the window landed on it.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3Overlay extends StackPane {

    private final OverlayLayer layer = new OverlayLayer();

    /** The fallback bar, created on first use when the scene has no inline bar. */
    private M3StatusBar floatingStatusBar;

    /** The node the floating strip keeps its centre line level with (a page's FAB), or null. */
    private Node statusAnchor;

    /** The margin a floating strip keeps from the window's sides. */
    private static final double STATUS_MARGIN = 24;

    /**
     * The room a floating strip keeps under it. The strip floats over the page, and at the side
     * margin it came to rest on the dashboard's bottom row of cards; a little more air under it
     * lifts it clear of them. Sideways placement and the strip's own styling are untouched.
     */
    private static final double STATUS_BOTTOM_MARGIN = 32;

    /** The room this overlay's fallback strip keeps under it; a page can raise it. */
    private double statusBottomMargin = STATUS_BOTTOM_MARGIN;

    /** Creates a new public M3 overlay container. */
    public M3Overlay() {
        getChildren().add(layer);
        setPickOnBounds(false);
    }

    /**
     * Returns the underlying overlay layer as the public {@link OverlayHost} interface, usable on
     * the module path (e.g. for {@code M3Dialog.showIn(host)} or {@code M3SearchBar.setOverlay(host)}).
     *
     * @return the overlay host
     */
    public OverlayHost getLayer() {
        return layer;
    }

    /**
     * Shows an {@link M3Dialog} modally above a scrim.
     *
     * @param dialog the dialog to present
     */
    public void showDialog(M3Dialog dialog) {
        dialog.showIn(layer);
    }

    /**
     * Shows a modal bottom sheet.
     *
     * @param sheet the bottom sheet
     */
    public void showSheet(M3BottomSheet sheet) {
        sheet.showIn(layer);
    }

    /**
     * Shows a modal side sheet.
     *
     * @param sheet the side sheet
     */
    public void showSheet(M3SideSheet sheet) {
        sheet.showIn(layer);
    }

    /**
     * Shows a neutral status message.
     *
     * @param message the message
     */
    public void showStatus(String message) {
        statusBar().show(message);
    }

    /**
     * Shows a status message with a tone.
     *
     * @param message the message
     * @param variant the tone, {@code null} means {@link M3StatusStrip.Variant#INFO}
     */
    public void showStatus(String message, M3StatusStrip.Variant variant) {
        statusBar().show(message, variant);
    }

    /**
     * Shows a status message with a single action.
     *
     * @param message the message
     * @param actionLabel the action label
     * @param onAction the action handler
     */
    public void showStatus(String message, String actionLabel, Runnable onAction) {
        statusBar().show(message, actionLabel, onAction);
    }

    /**
     * Shows a status message with a tone and a single action.
     *
     * @param message the message
     * @param variant the tone, {@code null} means {@link M3StatusStrip.Variant#INFO}
     * @param actionLabel the action label, {@code null} for no action
     * @param onAction the action handler, may be {@code null}
     */
    public void showStatus(String message, M3StatusStrip.Variant variant, String actionLabel,
                           Runnable onAction) {
        statusBar().show(message, variant, actionLabel, onAction);
    }

    /**
     * Shows a failure: the action did not happen, and the message says why.
     *
     * @param message the failure message
     */
    public void showError(String message) {
        statusBar().show(message, M3StatusStrip.Variant.ERROR);
    }

    /**
     * Shows a success: the action the user asked for did happen.
     *
     * @param message the confirmation
     */
    public void showSuccess(String message) {
        statusBar().show(message, M3StatusStrip.Variant.SUCCESS);
    }

    /**
     * Returns the bar this overlay's status messages go to: the scene's registered inline bar
     * when there is one, otherwise this overlay's own bounded bar (created on first use).
     */
    private M3StatusBar statusBar() {
        M3StatusBar presenter = M3StatusBar.findIn(getScene());
        if (presenter != null) {
            return presenter;
        }
        if (floatingStatusBar == null) {
            floatingStatusBar = new M3StatusBar();
            floatingStatusBar.markAsFloatingFallback();
            // Bounded and bottom-aligned: a fallback surface still never becomes a full-size
            // pick target, and its height is 0 while idle.
            floatingStatusBar.setMaxWidth(M3StatusBar.FLOATING_MAX_WIDTH);
            floatingStatusBar.setMaxHeight(Region.USE_PREF_SIZE);
            StackPane.setAlignment(floatingStatusBar, Pos.BOTTOM_CENTER);
            // Re-aligns after the strip is laid out (its height is 0 until the first message).
            floatingStatusBar.layoutBoundsProperty().addListener(
                    (obs, oldBounds, bounds) -> alignStatusBar());
            // A floating strip sits over the page, so it keeps its distance from every edge it can
            // touch: a little more under it than beside it, instead of resting flush on the bottom
            // of the window with nothing under it. When the page names an anchor, alignStatusBar()
            // replaces the bottom inset with one that puts the strip level with that node.
            StackPane.setMargin(floatingStatusBar, new Insets(
                    0, STATUS_MARGIN, statusBottomMargin, STATUS_MARGIN));
            getChildren().add(floatingStatusBar);
        }
        return floatingStatusBar;
    }

    /**
     * Sets the room this overlay's fallback strip keeps under it, so it can rest above a pinned
     * action instead of over it. A page that pins a footer passes that footer's height plus its
     * gap; the strip then floats above the footer and the footer stays reachable while a message
     * is up. Only the fallback strip moves: when the scene carries an inline bar, that bar is
     * where messages go and this has no effect.
     *
     * @param bottomMargin the space to keep under the strip, in pixels
     */
    public void setStatusBottomMargin(double bottomMargin) {
        statusBottomMargin = Math.max(0, bottomMargin);
        if (floatingStatusBar != null && statusAnchor == null) {
            StackPane.setMargin(floatingStatusBar, new Insets(
                    0, STATUS_MARGIN, statusBottomMargin, STATUS_MARGIN));
        }
    }

    /**
     * Keeps the floating status strip's centre line level with a node on the page, so a strip and
     * a floating action button read as one line along the bottom edge. The strip takes the
     * anchor's own bottom inset plus half the height difference, which keeps the two centres
     * together even if the anchor moves or changes size.
     *
     * @param anchor the node to stay level with, or {@code null} to use the plain edge margin
     */
    public void setStatusAnchor(Node anchor) {
        statusAnchor = anchor;
        if (anchor != null) {
            anchor.layoutBoundsProperty().addListener((obs, oldBounds, bounds) -> alignStatusBar());
        }
        alignStatusBar();
    }

    /** Re-applies the floating strip's placement so its centre line meets the anchor's. */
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
        // The bar is laid out at the overlay's bottom edge; the offset then lifts it until its
        // centre line meets the anchor's. Both are read in this overlay's own coordinates, so the
        // two stay level even when they sit in different containers: the page's dial lives in the
        // content host, not in the overlay, and a margin could not express the difference.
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

    /**
     * Lays the overlay's children out, then keeps the floating strip on the anchor's line: the
     * strip's height and the anchor's place are only known once both are laid out.
     */
    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        alignStatusBar();
    }

    /**
     * Shows any arbitrary node modally above the scrim.
     *
     * @param node the node to present
     */
    public void showModal(Node node) {
        layer.showModal(node);
    }

    /** Dismisses whatever modal or sheet is currently displayed. */
    public void dismiss() {
        layer.hide();
    }

    /** Returns whether any overlay content is currently displayed. */
    public boolean isShowing() {
        return layer.isShowing();
    }
}
