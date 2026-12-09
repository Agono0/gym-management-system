package io.m3fx.controls.data;

import io.m3fx.controls.common.M3ControlText;
import io.m3fx.controls.fab.FabSize;
import io.m3fx.controls.fab.M3Fab;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.IconButtonVariant;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.internal.SpringAnimation;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.value.ChangeListener;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.transform.Rotate;

import java.util.ArrayList;
import java.util.List;

/**
 * Radial Speed Dial Action Wheel expanding outward with spring physics and rotating trigger FAB.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3SpeedDial extends StackPane {

    /** Side of the dial pane frame; dial items center on the FAB center. */
    private static final double DIAL_PANE_SIZE = 48.0;

    /** M3 default FAB trigger size (56dp, see the M3 FAB spec). */
    private static final double FAB_SIZE = 56.0;

    /** Gap kept between the open dial's measured edge and the window edge, in px. */
    private static final double VIEWPORT_GAP = 4.0;

    /** Delay between consecutive items in the stagger, from the M3 short-1 motion token. */
    private static final int STAGGER_MILLIS = io.m3fx.core.token.MotionTokens.DURATION_SHORT_1;

    /** Model for a speed dial action item. */
    public static class ActionItem {
        private final String label;
        private final Node icon;
        private final Runnable onAction;
        private boolean enabled = true;

        /**
         * Creates an action item.
         *
         * @param label action label (accessibility text)
         * @param icon icon node shown in the dial button
         * @param onAction callback run when the item is activated, may be {@code null}
         */
        public ActionItem(String label, Node icon, Runnable onAction) {
            this.label = label;
            this.icon = icon;
            this.onAction = onAction;
        }

        /** @return the action label */
        public String getLabel() { return label; }

        /** @return the icon node */
        public Node getIcon() { return icon; }

        /** @return the activation callback, or {@code null} */
        public Runnable getOnAction() { return onAction; }

        /** @return whether the action can be activated (default {@code true}) */
        public boolean isEnabled() { return enabled; }

        /**
         * Enables or disables the action; disabled items render as disabled buttons that
         * cannot be activated.
         *
         * @param enabled {@code false} to disable
         */
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
    }

    private final BooleanProperty expanded = new SimpleBooleanProperty(this, "expanded", false);
    private final DoubleProperty dialRadius = new SimpleDoubleProperty(this, "dialRadius", 80.0);

    private final List<ActionItem> actions = new ArrayList<>();
    private final List<javafx.animation.PauseTransition> pendingStaggers = new ArrayList<>();
    private final Pane dialPane = new Pane();
    private final M3Fab triggerButton;
    private final Rotate triggerRotate = new Rotate(0, FAB_SIZE / 2.0, FAB_SIZE / 2.0);

    /** Re-fits an open dial when the window is resized under it. */
    private final ChangeListener<Number> sceneWidthListener = (obs, oldWidth, width) -> {
        if (isExpanded()) {
            fitOpenDialInsideViewport();
        }
    };

    /** Creates an empty speed dial. */
    public M3SpeedDial() {
        getStyleClass().add("m3-speed-dial");
        setAlignment(Pos.CENTER);
        setMaxSize(USE_PREF_SIZE, USE_PREF_SIZE);
        setPickOnBounds(false);

        // Pin the dial pane to a fixed square centered under the FAB so ring positions are
        // computed from the FAB center instead of the component's top-left corner.
        dialPane.setPickOnBounds(false);
        dialPane.setPrefSize(DIAL_PANE_SIZE, DIAL_PANE_SIZE);
        dialPane.setMaxSize(USE_PREF_SIZE, USE_PREF_SIZE);

        triggerButton = new M3Fab(M3Icon.symbol("add"), FabSize.MEDIUM);
        triggerButton.setAccessibleText(
                M3ControlText.text("control.speedDial.expand", "Expand Speed Dial"));
        triggerButton.setId("speedDialTrigger");
        triggerButton.getTransforms().add(triggerRotate);
        triggerButton.setOnAction(e -> setExpanded(!isExpanded()));

        getChildren().addAll(dialPane, triggerButton);

        expandedProperty().addListener((obs, o, exp) -> animateDial(exp));

        // ESC collapses an open dial, the keyboard half of the disclosure contract.
        addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE && isExpanded()) {
                setExpanded(false);
                e.consume();
            }
        });

        // Lifecycle: when the dial leaves the scene, kill pending stagger timers and transform
        // springs so nothing keeps animating a detached node, and snap items to the rest state
        // of the current expanded flag (nothing resumes half-open on re-add).
        sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (oldScene != null) {
                oldScene.widthProperty().removeListener(sceneWidthListener);
            }
            if (newScene != null) {
                newScene.widthProperty().addListener(sceneWidthListener);
            }
            if (newScene == null) {
                cancelDialMotion();
                snapDialToRest();
            }
        });
    }

    /** Stops every pending stagger and running dial spring. */
    private void cancelDialMotion() {
        for (javafx.animation.PauseTransition pending : pendingStaggers) {
            pending.stop();
        }
        pendingStaggers.clear();
        SpringAnimation.stop(triggerRotate.angleProperty());
        for (Node btn : dialPane.getChildren()) {
            SpringAnimation.stopTransforms(btn);
            SpringAnimation.stop(btn.opacityProperty());
        }
    }

    /** Instantly places every dial item and the trigger at their rest state (no animation). */
    private void snapDialToRest() {
        boolean open = isExpanded();
        int n = actions.size();
        double radius = getDialRadius();
        double startAngle = Math.PI;
        double endAngle = 2 * Math.PI;
        double step = n > 1 ? (endAngle - startAngle) / (n - 1) : 0;
        for (int i = 0; i < n && i < dialPane.getChildren().size(); i++) {
            Node btn = dialPane.getChildren().get(i);
            double angle = n == 1 ? (3 * Math.PI / 2) : (startAngle + i * step);
            btn.setTranslateX(open ? radius * Math.cos(angle) : 0);
            btn.setTranslateY(open ? radius * Math.sin(angle) : 0);
            btn.setScaleX(open ? 1.0 : 0.0);
            btn.setScaleY(open ? 1.0 : 0.0);
            btn.setOpacity(open ? 1.0 : 0.0);
            btn.setVisible(open);
        }
        triggerRotate.setAngle(open ? 45.0 : 0.0);
        triggerButton.setAccessibleText(open
                ? M3ControlText.text("control.speedDial.collapse", "Collapse Speed Dial")
                : M3ControlText.text("control.speedDial.expand", "Expand Speed Dial"));
    }

    /** Whether the dial is currently expanded. */
    public BooleanProperty expandedProperty() {
        return expanded;
    }

    public boolean isExpanded() {
        return expanded.get();
    }

    public void setExpanded(boolean expanded) {
        this.expanded.set(expanded);
    }

    /** Distance from the FAB center to the center of the outermost dial items, in px. */
    public DoubleProperty dialRadiusProperty() {
        return dialRadius;
    }

    public double getDialRadius() {
        return dialRadius.get();
    }

    public void setDialRadius(double radius) {
        this.dialRadius.set(radius);
    }

    /**
     * Adds an action item to the radial wheel.
     *
     * @param label action label
     * @param icon icon node
     * @param onAction action callback
     */
    public void addAction(String label, Node icon, Runnable onAction) {
        actions.add(new ActionItem(label, icon, onAction));
        rebuildActionButtons();
    }

    /**
     * Enables or disables the action at the given index; disabled actions render as disabled
     * buttons that cannot be activated.
     *
     * @param index action index
     * @param enabled {@code false} to disable
     */
    public void setActionEnabled(int index, boolean enabled) {
        if (index < 0 || index >= actions.size()) {
            return;
        }
        actions.get(index).setEnabled(enabled);
        if (index < dialPane.getChildren().size()) {
            dialPane.getChildren().get(index).setDisable(!enabled);
        }
    }

    private void rebuildActionButtons() {
        dialPane.getChildren().clear();
        int n = actions.size();
        if (n == 0) return;

        // 48px tonal icon buttons stacked dead-center behind the 48px trigger
        for (ActionItem item : actions) {
            M3IconButton btn = new M3IconButton(item.getIcon(), IconButtonVariant.TONAL);
            btn.setAccessibleText(item.getLabel());
            btn.setDisable(!item.isEnabled());
            btn.setOnAction(e -> {
                if (item.getOnAction() != null) {
                    item.getOnAction().run();
                }
                setExpanded(false);
            });

            btn.setTranslateX(0);
            btn.setTranslateY(0);
            btn.setScaleX(0.0);
            btn.setScaleY(0.0);
            btn.setOpacity(0.0);
            btn.setVisible(false);

            dialPane.getChildren().add(btn);
        }
    }

    private void animateDial(boolean open) {
        // Rotate trigger button (0 to 45 deg turning '+' into 'x')
        double targetAngle = open ? 45.0 : 0.0;
        triggerButton.setAccessibleText(open
                ? M3ControlText.text("control.speedDial.collapse", "Collapse Speed Dial")
                : M3ControlText.text("control.speedDial.expand", "Expand Speed Dial"));
        SpringAnimation.animate(triggerRotate.angleProperty(), targetAngle, SpringAnimation.BOUNCY, null);
        if (!open) {
            SpringAnimation.animate(translateXProperty(), 0.0, SpringAnimation.FAST, null);
        }

        int n = actions.size();
        if (n == 0) return;

        if (open) {
            // The fan reaches a full dial radius past the FAB, so the whole open dial - trigger,
            // items and their shadows - is measured in scene coordinates and nudged inside the
            // window less the scrollbar. Never derived from the rotation angle.
            javafx.application.Platform.runLater(this::fitOpenDialInsideViewport);
            // The fan is still growing when that first pass measures, so it can see a smaller dial
            // than the one that ends up on screen. One more pass once the last item's spring has
            // landed makes the settled dial the thing that fits, on a slow machine too.
            javafx.animation.PauseTransition settleFit = new javafx.animation.PauseTransition(
                    javafx.util.Duration.millis((n - 1) * STAGGER_MILLIS + 400));
            settleFit.setOnFinished(e -> fitOpenDialInsideViewport());
            pendingStaggers.add(settleFit);
            settleFit.play();
        }

        // Cancel any stagger timers from a rapid re-toggle before scheduling new ones
        for (javafx.animation.PauseTransition pending : pendingStaggers) {
            pending.stop();
        }
        pendingStaggers.clear();

        double radius = getDialRadius();

        // Radial positions on the upper semi-circle arc (180°..360°: left -> top -> right)
        double startAngle = Math.PI;    // left
        double endAngle = 2 * Math.PI;  // right
        double step = n > 1 ? (endAngle - startAngle) / (n - 1) : 0;

        for (int i = 0; i < n && i < dialPane.getChildren().size(); i++) {
            Node btn = dialPane.getChildren().get(i);
            double angle = n == 1 ? (3 * Math.PI / 2) : (startAngle + i * step);

            // Translations are relative to the dial pane's top-left, i.e. the FAB frame
            double targetX = open ? radius * Math.cos(angle) : 0;
            double targetY = open ? radius * Math.sin(angle) : 0;

            btn.setVisible(true);

            // M3 stagger: items ripple outward on open, inward on close
            int order = open ? i : (n - 1 - i);
            if (order == 0) {
                animateItem(btn, targetX, targetY, open);
            } else {
                javafx.animation.PauseTransition stagger =
                        new javafx.animation.PauseTransition(javafx.util.Duration.millis(order * STAGGER_MILLIS));
                stagger.setOnFinished(e -> animateItem(btn, targetX, targetY, open));
                pendingStaggers.add(stagger);
                stagger.play();
            }
        }
    }

    /**
     * The open dial's settled extent in scene coordinates: the rotated trigger, every dial item
     * at its fan position, and their shadows (the effect widens {@code boundsInLocal}).
     *
     * <p>Measured from the nodes themselves rather than computed from the rotation angle, so a
     * change to the FAB size, the dial radius or the elevation cannot drift from what is drawn.
     *
     * @return the union of the open dial's bounds in scene coordinates, or {@code null} when the
     *     dial is not in a scene
     */
    public Bounds openDialBoundsInScene() {
        if (getScene() == null) {
            return null;
        }
        Bounds union = triggerButton.localToScene(triggerButton.getBoundsInLocal());
        int n = Math.min(actions.size(), dialPane.getChildren().size());
        double radius = getDialRadius();
        double step = n > 1 ? (Math.PI / (n - 1)) : 0;
        for (int i = 0; i < n; i++) {
            Node item = dialPane.getChildren().get(i);
            double angle = n == 1 ? (3 * Math.PI / 2) : (Math.PI + i * step);
            Bounds itemBounds = item.getBoundsInLocal();
            Bounds atRest = new BoundingBox(
                    itemBounds.getMinX() + radius * Math.cos(angle),
                    itemBounds.getMinY() + radius * Math.sin(angle),
                    itemBounds.getWidth(), itemBounds.getHeight());
            union = unionOf(union, dialPane.localToScene(atRest));
        }
        return union;
    }

    /**
     * Nudges an open dial horizontally so the whole measured dial sits inside the window, clear
     * of a visible vertical scrollbar. Idempotent: it re-measures the current position, so a
     * second call after a resize only moves what no longer fits.
     */
    public void fitOpenDialInsideViewport() {
        Scene scene = getScene();
        Parent parent = getParent();
        Bounds dial = openDialBoundsInScene();
        if (scene == null || parent == null || dial == null) {
            return;
        }
        double rightLimit = scene.getWidth() - scrollbarAllowance(parent) - VIEWPORT_GAP;
        double shift = 0;
        if (dial.getMaxX() > rightLimit) {
            shift = rightLimit - dial.getMaxX();
        }
        if (dial.getMinX() + shift < VIEWPORT_GAP) {
            shift += VIEWPORT_GAP - (dial.getMinX() + shift);
        }
        if (Math.abs(shift) < 0.5) {
            return;
        }
        SpringAnimation.animate(translateXProperty(), getTranslateX() + shift,
                SpringAnimation.FAST, null);
    }

    /** Width of a visible vertical scrollbar next to this control, or {@code 0}. */
    private static double scrollbarAllowance(Parent parent) {
        double width = 0;
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (child instanceof ScrollPane pane) {
                for (Node bar : pane.lookupAll(".scroll-bar")) {
                    if (bar instanceof ScrollBar sb && sb.isVisible()
                            && sb.getOrientation() == Orientation.VERTICAL) {
                        width = Math.max(width, sb.getWidth());
                    }
                }
            }
        }
        return width;
    }

    private static Bounds unionOf(Bounds a, Bounds b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        double minX = Math.min(a.getMinX(), b.getMinX());
        double minY = Math.min(a.getMinY(), b.getMinY());
        double maxX = Math.max(a.getMaxX(), b.getMaxX());
        double maxY = Math.max(a.getMaxY(), b.getMaxY());
        return new BoundingBox(minX, minY, maxX - minX, maxY - minY);
    }

    private static void animateItem(Node btn, double targetX, double targetY, boolean open) {
        SpringAnimation.animate(btn.translateXProperty(), targetX, SpringAnimation.BOUNCY, null);
        SpringAnimation.animate(btn.translateYProperty(), targetY, SpringAnimation.BOUNCY, null);
        SpringAnimation.animate(btn.scaleXProperty(), open ? 1.0 : 0.0, SpringAnimation.BOUNCY, null);
        SpringAnimation.animate(btn.scaleYProperty(), open ? 1.0 : 0.0, SpringAnimation.BOUNCY, null);
        SpringAnimation.animate(btn.opacityProperty(), open ? 1.0 : 0.0, SpringAnimation.FAST, () -> {
            if (!open) btn.setVisible(false);
        });
    }
}

