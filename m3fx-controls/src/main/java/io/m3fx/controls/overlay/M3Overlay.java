package io.m3fx.controls.overlay;

import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.overlay.OverlayLayer;
import io.m3fx.controls.sheet.M3BottomSheet;
import io.m3fx.controls.sheet.M3SideSheet;
import io.m3fx.controls.status.M3StatusBar;
import io.m3fx.controls.status.M3StatusStrip;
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

    /** The margin a floating strip keeps from the window's sides. */
    private static final double STATUS_MARGIN = 24;

    /**
     * The room a floating strip keeps under it. The strip floats over the page, and at the side
     * margin it came to rest on the dashboard's bottom row of cards; a little more air under it
     * lifts it clear of them. Sideways placement and the strip's own styling are untouched.
     */
    private static final double STATUS_BOTTOM_MARGIN = 32;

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
            // A floating strip sits over the page, so it keeps its distance from every edge it can
            // touch: a little more under it than beside it, instead of resting flush on the bottom
            // of the window with nothing under it.
            StackPane.setMargin(floatingStatusBar, new Insets(
                    0, STATUS_MARGIN, STATUS_BOTTOM_MARGIN, STATUS_MARGIN));
            getChildren().add(floatingStatusBar);
        }
        return floatingStatusBar;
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
