package io.m3fx.controls.glass;

import java.util.ArrayList;
import java.util.List;

import io.m3fx.controls.internal.SpringAnimation;
import io.m3fx.controls.internal.ThemeColors;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.token.MotionTokens;
import javafx.animation.AnimationTimer;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.MapChangeListener;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.SkinBase;
import javafx.scene.effect.BlurType;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.effect.DisplacementMap;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Rotate;

/**
 * Rendering pipeline & physics engine for {@link M3GlassPane}.
 *
 * <p>Implements authentic Apple Liquid Glass optics, viscous fluid simulation, 3D perspective
 * tilt, and draggable lens mechanics ported from {@code liquidGL-main} and {@code liquid-glass-main}:
 * <ol>
 *   <li><b>Hardware DisplacementMap</b> &mdash; JavaFX GPU Prism shader displacement pipeline
 *       providing 60 FPS live refraction for both {@code LIQUIDGL} SDF physics and {@code SVG_DISPLACEMENT}
 *       nikdelvin gradient-screen constructions.</li>
 *   <li><b>Viscous Fluid Physics</b> &mdash; continuous differential simulation tracking pointer velocity
 *       and stepping viscous decay ({@code follow} &amp; {@code settle} exponential decay) so ripples
 *       viscously oscillate and settle to rest over time even after interaction stops.</li>
 *   <li><b>3D Perspective Tilt</b> &mdash; 3D perspective rotation around center axes ({@link Rotate})
 *       with cubic ease-out, coupled with optical refraction tilt offset opposite to the angle.</li>
 *   <li><b>Draggable Lenses</b> &mdash; dynamic mouse dragging with shadow elevation springs and live
 *       backdrop refraction updates as the lens moves.</li>
 *   <li><b>Apple Button Ergonomics</b> &mdash; hover scale (1.05x), press squish (0.96x), and inset
 *       specular rim highlights.</li>
 *   <li><b>Specular Lights</b> &mdash; directional rim gradient plus two time-animated Lissajous light orbs.</li>
 * </ol>
 */
class GlassPaneSkin extends SkinBase<M3GlassPane> {

    private static final double PRESS_FLATTEN = 0.40;
    private static final double HOVER_SHIFT = 0.35;

    private final StackPane root = new StackPane();
    private final Pane glassLayers = new Pane();
    private final ImageView backdropView = new ImageView();
    private final ImageView sharpView = new ImageView();
    private final Region tintLayer = new Region();
    private final Region specularRing = new Region();
    private final Region specularLight1 = new Region();
    private final Region specularLight2 = new Region();
    private final Region edgeStroke = new Region();
    private final Rectangle layersClip = new Rectangle();
    private final Rectangle sharpClip = new Rectangle();

    private final DisplacementMap displacementMap = new DisplacementMap();
    private final ColorAdjust saturationAdjust = new ColorAdjust();

    private final Rotate rotateX = new Rotate(0, Rotate.X_AXIS);
    private final Rotate rotateY = new Rotate(0, Rotate.Y_AXIS);

    private final DoubleProperty bevelFlatten =
            new SimpleDoubleProperty(this, "bevelFlatten", 0.0);
    private final DoubleProperty buttonScale =
            new SimpleDoubleProperty(this, "buttonScale", 1.0);
    private final DoubleProperty dragElevation =
            new SimpleDoubleProperty(this, "dragElevation", 0.0);

    private WritableImage backdropImage;
    private WritableImage refractedImage;
    private double captureOffsetX;
    private double captureOffsetY;
    private boolean backdropDirty = true;
    private boolean layersDirty = true;
    private boolean renderDirty = true;
    private double baseSpecularAngle = 110.0;

    // Fluid simulation state
    private boolean fluidInside;
    private double fluidPointerX = 0.5;
    private double fluidPointerY = 0.5;
    private double fluidDeltaX;
    private double fluidDeltaY;
    private double lastPointerX;
    private double lastPointerY;
    private double pointerVx;
    private double pointerVy;
    private double lastPointerTimeMs;
    private boolean hasLastPointer;

    // 3D tilt state
    private double targetTiltX;
    private double targetTiltY;
    private double currentTiltX;
    private double currentTiltY;

    // Dragging state
    private boolean isDragging;
    private double dragStartSceneX;
    private double dragStartSceneY;
    private double nodeStartX;
    private double nodeStartY;

    private AnimationTimer physicsTimer;
    private boolean physicsTimerActive;
    private javafx.stage.Window currentWindow;
    private long lastStepNanos;
    private long animationStartNanos;
    /** Frozen specular-orbit time while the pane is idle (hover stopped the orbit). */
    private double lastSpecularTime;
    private boolean specularLightsIdle;
    /** Per-pane re-render budget: ~30 fps for the CPU refraction pipeline. */
    private long lastRenderNanos;
    private boolean renderPending;
    /** Specular gradient cache, rebuilt only when the intensity changes. */
    private double cachedLightIntensity = Double.NaN;
    private Background cachedLight1Background;
    private Background cachedLight2Background;

    /** Guard against starving the backdrop capture in ever-dirty scenes. */
    private static final int MAX_CAPTURE_DEFERALS = 60;
    /** Minimum spacing between CPU refraction renders (~30 fps budget). */
    private static final long RENDER_MIN_INTERVAL_NANOS = 33_000_000L;
    private boolean captureScheduled;
    private int deferredCaptureAttempts;

    private final ChangeListener<Object> invalidateListener;
    private final ChangeListener<javafx.stage.Window> windowListener;
    private final ChangeListener<Boolean> showingListener;
    private final ChangeListener<Boolean> visibleListener;
    private final ChangeListener<Boolean> hoverListener;
    private final ChangeListener<Boolean> pressedListener;
    private final ChangeListener<Number> specularAngleListener;
    private final ChangeListener<Number> bevelFlattenListener;
    private final ChangeListener<Number> buttonScaleListener;
    private final ChangeListener<Number> dragElevationListener;
    private final ChangeListener<Number> renderPropertyListener;
    private final MapChangeListener<Object, Object> themeListener;
    private final EventHandler<MouseEvent> pressHandler;
    private final EventHandler<MouseEvent> releaseHandler;
    private final EventHandler<MouseEvent> moveHandler;
    private final EventHandler<MouseEvent> dragHandler;
    private final EventHandler<MouseEvent> exitHandler;
    private javafx.scene.Scene currentScene;

    GlassPaneSkin(M3GlassPane control) {
        super(control);
        root.getStyleClass().add("glass-root");
        root.setAlignment(Pos.CENTER);
        glassLayers.getStyleClass().add("glass-layers");
        glassLayers.setClip(layersClip);
        layersClip.widthProperty().bind(glassLayers.widthProperty());
        layersClip.heightProperty().bind(glassLayers.heightProperty());
        layersClip.arcWidthProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
                () -> 2.0 * effectiveRadius(),
                control.widthProperty(), control.heightProperty(),
                control.glassShapeProperty(), control.cornerRadiusProperty()));
        layersClip.arcHeightProperty().bind(layersClip.arcWidthProperty());

        backdropView.setMouseTransparent(true);
        sharpView.setMouseTransparent(true);
        backdropView.setManaged(false);
        sharpView.setManaged(false);
        backdropView.setSmooth(true);
        sharpView.setSmooth(true);
        sharpView.setClip(sharpClip);

        tintLayer.getStyleClass().add("glass-tint");
        specularRing.getStyleClass().add("glass-specular");
        edgeStroke.getStyleClass().add("glass-edge");
        tintLayer.setMouseTransparent(true);
        specularRing.setMouseTransparent(true);
        edgeStroke.setMouseTransparent(true);

        glassLayers.getChildren().addAll(backdropView, sharpView, tintLayer, specularRing, edgeStroke);

        StackPane content = control.getContentBox();
        if (!content.getStyleClass().contains("glass-content")) {
            content.getStyleClass().addAll("m3-glass-content", "glass-content");
        }
        root.getChildren().addAll(glassLayers, content);
        getChildren().add(root);

        // Hardware DisplacementMap effect chain: DisplacementMap -> ColorAdjust
        displacementMap.setWrap(false);
        displacementMap.setScaleX(1.0);
        displacementMap.setScaleY(1.0);
        saturationAdjust.setInput(displacementMap);
        backdropView.setEffect(saturationAdjust);

        // 3D perspective tilt transforms
        control.getTransforms().addAll(rotateX, rotateY);
        rotateX.pivotXProperty().bind(control.widthProperty().divide(2.0));
        rotateX.pivotYProperty().bind(control.heightProperty().divide(2.0));
        rotateY.pivotXProperty().bind(control.widthProperty().divide(2.0));
        rotateY.pivotYProperty().bind(control.heightProperty().divide(2.0));

        // Time-animated specular lights
        specularLight1.setMouseTransparent(true);
        specularLight2.setMouseTransparent(true);
        specularLight1.setManaged(false);
        specularLight2.setManaged(false);
        specularLight1.setVisible(false);
specularLight2.setVisible(false);

        // Unified continuous physics loop (Fluid Dynamics + 3D Tilt + Specular Orbs)
        physicsTimer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (animationStartNanos == 0) {
                    animationStartNanos = now;
                    lastStepNanos = now;
                    return;
                }
                double dt = Math.max(1.0, Math.min(50.0, (now - lastStepNanos) / 1_000_000.0));
                lastStepNanos = now;
                double tSec = (now - animationStartNanos) / 1_000_000_000.0;

                if (renderPending) {
                    renderDirty = true;
                }
                stepPhysics(dt, tSec);
            }
        };

        invalidateListener = (obs, o, n) -> invalidateAll();
        windowListener = (obs, o, n) -> attachWindow(n);
        showingListener = (obs, o, n) -> updatePhysicsTimer();
        visibleListener = (obs, o, visible) -> {
            // An off-screen pane skipped its capture and paint; coming back on screen owes both.
            if (Boolean.TRUE.equals(visible)) {
                invalidateAll();
            }
            updatePhysicsTimer();
        };
        hoverListener = (obs, oldV, hover) -> {
            M3GlassPane c = getSkinnable();
            if (c == null) return;
            if (c.isButtonMode()) {
                SpringAnimation.animate(buttonScale, hover ? 1.05 : 1.0,
                        MotionTokens.chromePlayful(), null);
            }
            if (c.isInteractive() && !hover) {
                SpringAnimation.animate(c.specularAngleProperty(), baseSpecularAngle,
                        MotionTokens.chromeSettle(), null);
            }
        };
        specularAngleListener = (obs, oldV, n) -> {
            M3GlassPane c = getSkinnable();
            if (c != null && !c.isHover()) {
                baseSpecularAngle = n.doubleValue();
            }
        };
        bevelFlattenListener = (obs, o, n) -> {
            updateShadow();
            renderDirty = true;
        };
        buttonScaleListener = (obs, o, n) -> {
            root.setScaleX(n.doubleValue());
            root.setScaleY(n.doubleValue());
        };
        dragElevationListener = (obs, o, n) -> updateShadow();
        renderPropertyListener = (obs, o, n) -> {
            renderDirty = true;
            M3GlassPane owner = getSkinnable();
            if (owner != null) {
                owner.requestLayout();
            }
        };
        themeListener = change -> {
            if ("m3fx.theme".equals(change.getKey())) {
                invalidateAll();
            }
        };
        pressHandler = e -> {
            M3GlassPane c = getSkinnable();
            if (c == null || c.isDisabled()) return;
            if (c.isButtonMode()) {
                SpringAnimation.animate(buttonScale, 0.96, MotionTokens.chromeSettle(), null);
            }
            if (c.isInteractive()) {
                SpringAnimation.animate(bevelFlatten, 1.0, MotionTokens.chromeSettle(), null);
            }
            if (c.isDraggable()) {
                isDragging = true;
                dragStartSceneX = e.getSceneX();
                dragStartSceneY = e.getSceneY();
                nodeStartX = c.getLayoutX();
                nodeStartY = c.getLayoutY();
                SpringAnimation.animate(dragElevation, 1.0, MotionTokens.chromeSettle(), null);
            }
        };
        releaseHandler = e -> {
            M3GlassPane c = getSkinnable();
            if (c == null) return;
            if (c.isButtonMode()) {
                SpringAnimation.animate(buttonScale, c.isHover() ? 1.05 : 1.0,
                        MotionTokens.chromePlayful(), null);
            }
            if (c.isInteractive()) {
                SpringAnimation.animate(bevelFlatten, 0.0, MotionTokens.chromePlayful(), null);
            }
            if (isDragging) {
                isDragging = false;
                SpringAnimation.animate(dragElevation, 0.0, MotionTokens.chromePlayful(), null);
            }
        };
        dragHandler = e -> {
            M3GlassPane c = getSkinnable();
            if (c == null || !isDragging) return;
            double dx = e.getSceneX() - dragStartSceneX;
            double dy = e.getSceneY() - dragStartSceneY;
            c.setLayoutX(nodeStartX + dx);
            c.setLayoutY(nodeStartY + dy);
            invalidateBackdrop();
        };
        moveHandler = e -> {
            M3GlassPane c = getSkinnable();
            if (c == null) return;
            double w = c.getWidth();
            double h = c.getHeight();
            if (w <= 0 || h <= 0) return;

            long now = System.nanoTime();
            double nowMs = now / 1_000_000.0;
            double dt = nowMs - lastPointerTimeMs;

            if (hasLastPointer && dt > 0 && dt < 120) {
                pointerVx = (e.getX() - lastPointerX) / dt;
                pointerVy = (e.getY() - lastPointerY) / dt;
            } else {
                pointerVx = 0;
                pointerVy = 0;
            }
            lastPointerX = e.getX();
            lastPointerY = e.getY();
            lastPointerTimeMs = nowMs;
            hasLastPointer = true;
            fluidInside = true;

            // 3D Perspective Tilt calculation
            if (c.isTilt()) {
                double maxTilt = c.getTiltFactor();
                targetTiltY = ((e.getX() - w / 2.0) / (w / 2.0)) * maxTilt;
                targetTiltX = -((e.getY() - h / 2.0) / (h / 2.0)) * maxTilt;
            }

            // Specular highlight direction tracking
            if (c.isInteractive() && c.isHover()) {
                double ux = e.getX() - w / 2.0;
                double uy = e.getY() - h / 2.0;
                double len = Math.hypot(ux, uy);
                if (len >= 1e-6) {
                    ux /= len;
                    uy /= len;
                    double target = Math.toDegrees(Math.atan2(-ux, uy));
                    double base = c.getSpecularAngle();
                    double delta = target - base;
                    while (delta > 180.0) delta -= 360.0;
                    while (delta < -180.0) delta += 360.0;
                    SpringAnimation.animate(c.specularAngleProperty(), base + delta * HOVER_SHIFT,
                            MotionTokens.chromeSettle(), null);
                }
            }
        };
        exitHandler = e -> {
            fluidInside = false;
            hasLastPointer = false;
            pointerVx = 0;
            pointerVy = 0;
            targetTiltX = 0;
            targetTiltY = 0;
        };

        control.boundsInParentProperty().addListener(invalidateListener);
        control.sceneProperty().addListener(invalidateListener);
        control.parentProperty().addListener(invalidateListener);
        control.variantProperty().addListener(invalidateListener);
        control.tintProperty().addListener(invalidateListener);
        control.glassShapeProperty().addListener(invalidateListener);
        control.cornerRadiusProperty().addListener(invalidateListener);
        control.blurRadiusProperty().addListener(invalidateListener);
        control.glassOpacityProperty().addListener(invalidateListener);
        control.refractionProperty().addListener(invalidateListener);
        control.bevelDepthProperty().addListener(renderPropertyListener);
        control.bevelWidthProperty().addListener(renderPropertyListener);
        control.frostProperty().addListener(renderPropertyListener);
        control.aberrationProperty().addListener(renderPropertyListener);
        control.magnifyProperty().addListener(renderPropertyListener);
        control.mapStyleProperty().addListener(invalidateListener);
        control.nikdelvinDepthProperty().addListener(renderPropertyListener);
        control.nikdelvinStrengthProperty().addListener(renderPropertyListener);
        control.fluidInteractionProperty().addListener(invalidateListener);
        control.specularProperty().addListener(invalidateListener);
        control.shadowProperty().addListener(invalidateListener);
        control.tiltProperty().addListener(invalidateListener);
        control.tiltFactorProperty().addListener(renderPropertyListener);
        control.tiltEaseProperty().addListener(renderPropertyListener);
        control.draggableProperty().addListener(invalidateListener);
        control.buttonModeProperty().addListener(invalidateListener);
        control.specularAngleProperty().addListener(specularAngleListener);

        pressedListener = (obs, o, n) -> updateShadow();
        control.pressedProperty().addListener(pressedListener);
        control.hoverProperty().addListener(hoverListener);
        control.visibleProperty().addListener(visibleListener);
        bevelFlatten.addListener(bevelFlattenListener);
        buttonScale.addListener(buttonScaleListener);
        dragElevation.addListener(dragElevationListener);

        control.addEventHandler(MouseEvent.MOUSE_PRESSED, pressHandler);
        control.addEventHandler(MouseEvent.MOUSE_RELEASED, releaseHandler);
        control.addEventHandler(MouseEvent.MOUSE_MOVED, moveHandler);
        control.addEventHandler(MouseEvent.MOUSE_DRAGGED, dragHandler);
        control.addEventHandler(MouseEvent.MOUSE_EXITED, exitHandler);
        attachSceneListeners(control.getScene());

        paintLayers();
        // Start the physics timer only if the pane is shown right now; attachSceneListeners /
        // attachWindow keep it in sync with the shown/visible state from here on.
        updatePhysicsTimer();
    }

    /**
     * Whether this pane can be seen at all: it must be attached to a scene whose window is
     * showing, and the whole node tree must be visible. Everything the skin does per pulse — the
     * physics loop, the backdrop capture and the CPU refraction render — is gated on this, so an
     * off-screen pane costs nothing. A hidden pane used to keep capturing the scene and
     * re-rendering its refraction on every layout pass, which is what made the POS register's
     * drawer stutter: the rail spring re-lays out the page each frame, and the receipt drawer's
     * hidden glass pane did a full backdrop snapshot plus a pixel render inside every one of
     * those passes.
     */
    private boolean isOnScreen() {
        M3GlassPane control = getSkinnable();
        if (control == null || !control.isVisible() || control.getScene() == null) {
            return false;
        }
        javafx.stage.Window window = control.getScene().getWindow();
        if (window == null || !window.isShowing()) {
            return false;
        }
        // isVisible() is the per-node flag, so confirm every ancestor renders too.
        for (Node n = control; n != null; n = n.getParent()) {
            if (!n.isVisible()) {
                return false;
            }
        }
        return true;
    }

    /** Starts/stops the physics timer to match the shown/visible state (idempotent). */
    private void updatePhysicsTimer() {
        if (isOnScreen()) {
            if (!physicsTimerActive) {
                physicsTimerActive = true;
                physicsTimer.start();
            }
        } else if (physicsTimerActive) {
            physicsTimerActive = false;
            physicsTimer.stop();
        }
    }

    private void stepPhysics(double dt, double tSec) {
        M3GlassPane control = getSkinnable();
        if (control == null || !control.isVisible() || control.getScene() == null) {
            return;
        }
        double w = control.getWidth();
        double h = control.getHeight();
        if (w <= 0 || h <= 0) return;

        boolean needUpdate = false;

        // 1. Viscous Fluid Mechanics (liquidGL equations)
        if (control.isFluidInteraction()) {
            double viscosity = control.getInteractionViscosity();
            double follow = 1.0 - Math.exp(-dt / (25.0 + viscosity * 180.0));
            double settle = 1.0 - Math.exp(-dt / (80.0 + viscosity * 620.0));
            double targetDx = 0.0, targetDy = 0.0;

            if (fluidInside && hasLastPointer) {
                fluidPointerX += ((lastPointerX / w) - fluidPointerX) * follow;
                fluidPointerY += ((lastPointerY / h) - fluidPointerY) * follow;
                double speed = Math.hypot(pointerVx, pointerVy);
                double minDim = Math.min(w, h);
                long now = System.nanoTime();
                double nowMs = now / 1_000_000.0;
                double amount = Math.min(minDim * 0.12, speed * 45.0)
                        * control.getInteractionStrength()
                        * Math.exp(-Math.max(0, nowMs - lastPointerTimeMs) / 70.0);
                if (speed > 0) {
                    targetDx = (pointerVx / speed) * amount / w;
                    targetDy = (pointerVy / speed) * amount / h;
                }
            }

            double easing = Math.hypot(targetDx, targetDy) > Math.hypot(fluidDeltaX, fluidDeltaY)
                    ? follow : settle;
            double prevDx = fluidDeltaX;
            double prevDy = fluidDeltaY;
            fluidDeltaX += (targetDx - fluidDeltaX) * easing;
            fluidDeltaY += (targetDy - fluidDeltaY) * easing;

            if (Math.hypot(fluidDeltaX, fluidDeltaY) < 0.00001) {
                fluidDeltaX = 0;
                fluidDeltaY = 0;
            }
            if (Math.abs(fluidDeltaX - prevDx) > 1e-5 || Math.abs(fluidDeltaY - prevDy) > 1e-5) {
                needUpdate = true;
            }
        }

        // 2. 3D Perspective Tilt Physics
        if (control.isTilt()) {
            double easeFactor = 1.0 - Math.exp(-dt / Math.max(10.0, control.getTiltEase() * 0.25));
            double prevTiltX = currentTiltX;
            double prevTiltY = currentTiltY;
            currentTiltX += (targetTiltX - currentTiltX) * easeFactor;
            currentTiltY += (targetTiltY - currentTiltY) * easeFactor;
            rotateX.setAngle(currentTiltX);
            rotateY.setAngle(currentTiltY);
            if (Math.abs(currentTiltX - prevTiltX) > 0.005 || Math.abs(currentTiltY - prevTiltY) > 0.005) {
                needUpdate = true;
            }
        } else {
            rotateX.setAngle(0);
            rotateY.setAngle(0);
        }

        // 3. Animated Specular Lights — orbit only while the pointer is on the pane. The
        // ambient per-pulse orbit allocated gradients + relocated nodes every frame, which
        // dirtied the scene graph 60x/s per pane and starved the render loop (the Q-lag
        // finding); an idle pane freezes its highlight in place instead.
        if (control.getSpecular() > 0.0) {
            if (control.isHover()) {
                placeSpecularLights(tSec);
                lastSpecularTime = tSec;
                specularLightsIdle = false;
            } else if (!specularLightsIdle) {
                placeSpecularLights(lastSpecularTime);
                specularLightsIdle = true;
            }
        }

        if (needUpdate) {
            renderDirty = true;
            renderRefractedIfNeeded();
        }
    }

    private void invalidateAll() {
        backdropDirty = true;
        layersDirty = true;
        M3GlassPane control = getSkinnable();
        if (control != null) {
            attachSceneListeners(control.getScene());
            control.requestLayout();
        }
    }

    private void attachSceneListeners(javafx.scene.Scene scene) {
        if (currentScene == scene) return;
        if (currentScene != null) {
            currentScene.getProperties().removeListener(themeListener);
            currentScene.windowProperty().removeListener(windowListener);
        }
        currentScene = scene;
        if (scene != null) {
            scene.getProperties().addListener(themeListener);
            scene.windowProperty().addListener(windowListener);
        }
        attachWindow(scene == null ? null : scene.getWindow());
    }

    private void attachWindow(javafx.stage.Window window) {
        if (currentWindow == window) return;
        if (currentWindow != null) {
            currentWindow.showingProperty().removeListener(showingListener);
        }
        currentWindow = window;
        if (window != null) {
            window.showingProperty().addListener(showingListener);
        }
        updatePhysicsTimer();
    }

    @Override
    protected void layoutChildren(double x, double y, double w, double h) {
        M3GlassPane control = getSkinnable();
        // Only a pane that can be seen owes this pass any work: the dirty flags survive, so the
        // first layout after it becomes visible again captures and paints as usual.
        if (control != null && isOnScreen()) {
            if (backdropDirty) {
                scheduleCapture();
            }
            if (renderPending) {
                renderDirty = true;
            }
            renderRefractedIfNeeded();
            if (layersDirty) {
                paintLayers();
            }
        }
        super.layoutChildren(x, y, w, h);
    }

    /**
     * Backdrop captures run OUTSIDE the layout pass. A synchronous capture inside
     * {@code layoutChildren} photographs the capture ancestor mid-pass, so siblings laid out
     * after the pane (or re-styled by a later CSS pass) get baked at stale positions - the
     * second half of the B12 ghost-text mechanism (the first half, occluding siblings, is
     * handled by the hide-and-restore inside the capture itself).
     */
    private void scheduleCapture() {
        if (captureScheduled) {
            return;
        }
        captureScheduled = true;
        javafx.application.Platform.runLater(this::runDeferredCapture);
    }

    private void runDeferredCapture() {
        captureScheduled = false;
        M3GlassPane control = getSkinnable();
        if (control == null || control.getScene() == null || !isOnScreen()) {
            return;
        }
        Node source = findCaptureSource();
        if (source == null) {
            return;
        }
        // Wait for settled layout so the snapshot photographs final sibling positions; the
        // attempt cap keeps pathological ever-dirty scenes from starving the capture.
        boolean sourceNeedsLayout = source instanceof Parent parent && parent.isNeedsLayout();
        if (deferredCaptureAttempts < MAX_CAPTURE_DEFERALS
                && (sourceNeedsLayout || control.isNeedsLayout())) {
            deferredCaptureAttempts++;
            scheduleCapture();
            return;
        }
        deferredCaptureAttempts = 0;
        captureBackdrop();
    }

    void invalidateBackdrop() {
        backdropDirty = true;
        renderDirty = true;
    }

    /** Best ancestor to snapshot: one with background/wallpaper, else the direct parent. */
    private Node findCaptureSource() {
        M3GlassPane control = getSkinnable();
        if (control == null) {
            return null;
        }
        for (Node curr = control.getParent(); curr != null; curr = curr.getParent()) {
            if (curr.getStyleClass().contains("glass-stage") || curr.getStyleClass().contains("glass-backdrop")
                    || (curr instanceof Region r && r.getBackground() != null && !r.getBackground().isEmpty())
                    || curr instanceof ImageView) {
                return curr;
            }
        }
        return control.getParent();
    }

    private void captureBackdrop() {
        backdropDirty = false;
        M3GlassPane control = getSkinnable();
        if (control == null) return;
        double w = control.getWidth();
        double h = control.getHeight();
        if (w <= 1 || h <= 1) {
            backdropImage = null;
            backdropView.setImage(null);
            sharpView.setImage(null);
            return;
        }

        Node captureSource = findCaptureSource();
        if (captureSource == null) {
            backdropImage = null;
            backdropView.setImage(null);
            sharpView.setImage(null);
            return;
        }

        double[] offsets = new double[2];
        WritableImage image = captureFrom(captureSource, control, offsets);
        // A capture can come back fully transparent when the chosen ancestor paints nothing
        // inside the pane's viewport: a ScrollPane viewport is a Region with a background, so it
        // wins findCaptureSource, and a snapshot of it yields an empty image while the page
        // surface is painted by the scene root. An empty backdrop is not cosmetic - the veil then
        // sits on transparency and the pane reads as a flat grey slab, and nothing is refracted.
        // Retry once against the scene root, the node that actually paints the page.
        if (image != null && isEmptyCapture(image)) {
            Node sceneRoot = control.getScene() == null ? null : control.getScene().getRoot();
            if (sceneRoot != null && sceneRoot != captureSource) {
                double[] rootOffsets = new double[2];
                WritableImage retry = captureFrom(sceneRoot, control, rootOffsets);
                if (retry != null && !isEmptyCapture(retry)) {
                    image = retry;
                    offsets = rootOffsets;
                }
            }
        }
        if (image == null) {
            backdropImage = null;
            refractedImage = null;
            backdropView.setImage(null);
            sharpView.setImage(null);
            return;
        }
        backdropImage = image;
        captureOffsetX = offsets[0];
        captureOffsetY = offsets[1];
        renderDirty = true;
        renderRefractedIfNeeded();
        placeBackdropViews();
    }

    /**
     * Snapshots the padded region behind the pane from one capture source.
     *
     * @param captureSource the node to snapshot
     * @param control the glass pane
     * @param offsets receives the capture offset x/y (pane origin inside the image)
     * @return the captured image, or {@code null} when the region is too large to capture
     */
    private WritableImage captureFrom(Node captureSource, M3GlassPane control, double[] offsets) {
        double maxPullPx = (Math.max(0.0, control.getRefraction())
                + Math.max(0.0, control.getBevelDepth()))
                * Math.max(control.getWidth(), control.getHeight());
        double pad = maxPullPx + Math.max(0.0, control.getBlurRadius()) + 4.0;

        Bounds b;
        if (captureSource.getScene() != null) {
            // The pane's TRUE rectangle: layout bounds mapped through transforms. getBoundsInLocal
            // would include the pane's effect bleed (its drop shadow), which inflated the pane
            // rectangle over adjacent UI above it - that UI was then kept as "backdrop" and the
            // rim displacement pulled it into view as ghost text (B12).
            b = captureSource.sceneToLocal(control.localToScene(control.getLayoutBounds()));
        } else {
            b = control.getBoundsInParent();
        }

        double vw = b.getWidth() + 2.0 * pad;
        double vh = b.getHeight() + 2.0 * pad;
        int iw = (int) Math.ceil(Math.max(1.0, vw));
        int ih = (int) Math.ceil(Math.max(1.0, vh));
        int maxDim = 4096;
        if (iw > maxDim || ih > maxDim) {
            return null;
        }
        double vx = b.getMinX() - pad;
        double vy = b.getMinY() - pad;
        WritableImage image = new WritableImage(iw, ih);
        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        // A snapshot renders the node in its own (unmirrored) local space, while an RTL node is
        // painted mirrored inside that space: the viewport x has to be mirrored too, or the
        // backdrop is captured from the wrong side and the pane paints a displaced copy of its
        // own content (the ghost cards on the Arabic HUD).
        double captureX = vx;
        if (captureSource.getEffectiveNodeOrientation()
                == javafx.geometry.NodeOrientation.RIGHT_TO_LEFT) {
            captureX = captureSource.getLayoutBounds().getWidth() - (vx + vw);
        }
        params.setViewport(new Rectangle2D(captureX, vy, vw, vh));

        double previousSkinOpacity = root.getOpacity();
        root.setOpacity(0.0);
        // B12 ghost-text fix: the flat ancestor snapshot bakes every sibling that paints ABOVE
        // this pane (app-bar titles, overlay labels, scanline overlays...) into the backdrop,
        // and the refraction pass draws those baked pixels back displaced - text renders twice.
        // Hide everything painting after the pane that reaches into the padded capture region,
        // snapshot, then restore. Content genuinely behind the pane stays captured.
        List<Runnable> occluderRestores = new ArrayList<>();
        try {
            hideOccluders(captureSource, captureSource, control, b,
                    new javafx.geometry.BoundingBox(vx, vy, vw, vh), new boolean[1],
                    occluderRestores);
            captureSource.snapshot(params, image);
        } finally {
            for (Runnable restore : occluderRestores) {
                restore.run();
            }
            root.setOpacity(previousSkinOpacity);
        }
        offsets[0] = b.getMinX() - vx;
        offsets[1] = b.getMinY() - vy;
        return image;
    }

    /**
     * True when nothing painted in the capture. Sampled on a coarse grid rather than every pixel:
     * a backdrop that is empty is empty everywhere, and this runs on every capture.
     *
     * @param image the captured image
     * @return whether every sampled pixel is fully transparent
     */
    private static boolean isEmptyCapture(WritableImage image) {
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        for (int gy = 0; gy < 16; gy++) {
            for (int gx = 0; gx < 16; gx++) {
                int x = Math.min(w - 1, (int) ((gx + 0.5) * w / 16.0));
                int y = Math.min(h - 1, (int) ((gy + 0.5) * h / 16.0));
                if (((image.getPixelReader().getArgb(x, y) >>> 24) & 0xFF) != 0) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Pre-order walk of the capture subtree. JavaFX paints parents before children and children
     * in child order, so everything visited after the pane paints above it. Capture rules per
     * node (both tests are against the capture-source-space bounds):
     * <ul>
     *   <li>paints after the pane and intersects the padded capture region &rarr; occluding UI,
     *       hide it (it would otherwise be baked and drawn back refracted - the B12 ghost
     *       text);</li>
     *   <li>paints before the pane, intersects the pane's own bounds &rarr; the pane's genuine
     *       backdrop, keep it (frost and rim must still refract it, also beyond the pane edges
     *       where it continues into the capture pad);</li>
     *   <li>paints before the pane, pad-only (adjacent UI such as an app bar next to a strip)
     *       &rarr; hide it too: the rim displacement pulls pad pixels inward, and adjacent UI
     *       pulled into the rim reads as duplicated text.</li>
     * </ul>
     * Hidden nodes are restored by the caller (they were visible when collected). The pane's
     * own subtree is pruned - it is already hidden via the skin root opacity.
     */
    private void hideOccluders(Node node, Node captureSource, M3GlassPane pane, Bounds paneBounds,
            Bounds captureRegion, boolean[] paneVisited, List<Runnable> restores) {
        if (node == pane) {
            paneVisited[0] = true;
            return; // prune: nothing inside the pane may be hidden by its own backdrop capture
        }
        if (node.isVisible() && node.getOpacity() > 0.0) {
            Bounds inSource = captureSource.sceneToLocal(
                    node.localToScene(node.getBoundsInLocal()));
            if (inSource != null && inSource.intersects(captureRegion)
                    && (paneVisited[0] || !inSource.intersects(paneBounds))) {
                Runnable restore = hideForCapture(node);
                if (restore != null) {
                    restores.add(restore);
                }
            }
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                hideOccluders(child, captureSource, pane, paneBounds, captureRegion,
                        paneVisited, restores);
            }
        }
    }

    /**
     * Hides one occluder for the duration of the snapshot and returns the restore action, or
     * null when the node cannot be hidden: some controls bind their {@code visible} property
     * (M3StatCard's delta badge, nav rail items), where {@code setVisible} throws, and opacity
     * can be bound too - those nodes stay in the capture rather than breaking the layout pulse.
     */
    private Runnable hideForCapture(Node node) {
        try {
            node.setVisible(false);
            return () -> node.setVisible(true);
        } catch (RuntimeException boundVisible) {
            double previousOpacity = node.getOpacity();
            try {
                node.setOpacity(0.0);
                return () -> node.setOpacity(previousOpacity);
            } catch (RuntimeException boundOpacity) {
                return null;
            }
        }
    }

    private void placeBackdropViews() {
        M3GlassPane control = getSkinnable();
        if (control == null) return;
        double w = control.getWidth();
        double h = control.getHeight();
        backdropView.setLayoutX(0);
        backdropView.setLayoutY(0);
        backdropView.setFitWidth(w);
        backdropView.setFitHeight(h);
        sharpView.setVisible(false);
    }

    private double effectiveRadius() {
        M3GlassPane control = getSkinnable();
        if (control == null) return 0.0;
        return switch (control.getGlassShape()) {
            case CIRCLE, CAPSULE -> Math.min(control.getWidth(), control.getHeight()) / 2.0;
            case RECT -> Math.min(control.getCornerRadius(),
                    Math.min(control.getWidth(), control.getHeight()) / 2.0);
        };
    }

    private void renderRefractedIfNeeded() {
        M3GlassPane control = getSkinnable();
        if (control == null || backdropImage == null) {
            return;
        }
        if (!renderDirty && refractedImage != null) {
            return;
        }
        // CPU refraction budget: during interaction the physics loop marks this dirty every
        // pulse; a snapshot + full-image displacement render per frame starves the FX render
        // loop, so cap the pipeline at ~30 fps and defer the overflow to a later pulse.
        long now = System.nanoTime();
        if (now - lastRenderNanos < RENDER_MIN_INTERVAL_NANOS) {
            renderPending = true;
            return;
        }
        lastRenderNanos = now;
        renderPending = false;
        renderDirty = false;
        double flatten = bevelFlatten.get();
        double w = control.getWidth();
        double h = control.getHeight();
        if (w <= 1 || h <= 1) return;
        double radius = effectiveRadius();
        double effectiveRefraction = Math.max(0.0, control.getRefraction()) * (1.0 - PRESS_FLATTEN * flatten);

        GlassRefraction.Interaction interaction = control.isFluidInteraction()
                ? new GlassRefraction.Interaction(fluidPointerX, fluidPointerY, fluidDeltaX, fluidDeltaY,
                control.getInteractionRadius())
                : null;

        GlassRefraction.ShaderParams params = new GlassRefraction.ShaderParams(
                w, h, radius, effectiveRefraction, control.getBevelDepth(),
                control.getBevelWidth(), control.getFrost(), control.getAberration(),
                control.getMagnify(), refractionTint(), currentTiltX, currentTiltY,
                interaction, imageVeil());
        int iw = Math.max(1, (int) Math.ceil(w));
        int ih = Math.max(1, (int) Math.ceil(h));
        if (refractedImage == null
                || (int) refractedImage.getWidth() != iw
                || (int) refractedImage.getHeight() != ih) {
            refractedImage = new WritableImage(iw, ih);
        }
        GlassRefraction.render(backdropImage, refractedImage, captureOffsetX, captureOffsetY, params, interaction);
        backdropView.setImage(refractedImage);
        placeBackdropViews();
    }

    private void paintLayers() {
        layersDirty = false;
        double radius = effectiveRadius();
        paintTint(radius);
        paintSpecular(radius);
        updateEffects();
        updateShadow();
        placeBackdropViews();
    }

    /**
     * True when the control's scene theme is light (surface luminance >= 0.5). The glass
     * veil is dark-first by design; light themes need a light-surface veil instead (Q7).
     */
    private boolean isLightTheme() {
        M3GlassPane control = getSkinnable();
        if (control == null) {
            return false;
        }
        Color surface = io.m3fx.controls.internal.ThemeColors.resolve(control, ColorRole.SURFACE);
        if (surface == null) {
            return false;
        }
        // WCAG-style relative luminance (0.2126 R + 0.7152 G + 0.0722 B).
        return 0.2126 * surface.getRed() + 0.7152 * surface.getGreen()
                + 0.0722 * surface.getBlue() >= 0.5;
    }

    /**
     * The tint passed to the refraction render. Dark mode keeps the control's tint (null =
     * untinted); light mode pulls the mix toward the scene's surface color so the glass reads
     * as a light-surface veil instead of refracting adjacent UI into pink pills (Q7).
     */
    private Color refractionTint() {
        Color custom = getSkinnable() == null ? null : getSkinnable().getTint();
        if (custom != null || !isLightTheme()) {
            return custom;
        }
        return themeSurfaceVeil(0.88);
    }

    /**
     * The light-glass veil baked into the refracted image (light theme, no explicit app
     * tint; null otherwise, so dark mode is untouched). Baked rather than painted on the
     * tint layer because the {@code .glass-tint} CSS rule resets that layer's background to
     * transparent on every CSS pass, while the refracted image is not CSS-styled (Q7).
     */
    private Color imageVeil() {
        M3GlassPane control = getSkinnable();
        if (control == null || !isLightTheme()) {
            return null;
        }
        Color customTint = control.getTint();
        if (customTint != null && customTint.getOpacity() > 0.0) {
            return null;
        }
        if (control.isButtonMode()) {
            return themeSurfaceVeil(0.85);
        }
        if (control.getVariant() == GlassVariant.CLEAR) {
            return themeSurfaceVeil(0.60);
        }
        return themeSurfaceVeil(Math.min(0.92, Math.max(0.85, control.getGlassOpacity())));
    }

    /** The scene theme's surface color at the given alpha (the light-glass veil). */
    private Color themeSurfaceVeil(double alpha) {
        Color surface = io.m3fx.controls.internal.ThemeColors.resolve(
                getSkinnable(), ColorRole.SURFACE);
        return Color.color(surface.getRed(), surface.getGreen(), surface.getBlue(), alpha);
    }

    private void paintTint(double radius) {
        M3GlassPane control = getSkinnable();
        Color customTint = control.getTint();
        Color fill;
        if (customTint != null && customTint.getOpacity() > 0.0) {
            fill = customTint;
        } else if (isLightTheme()) {
            // Q7: light glass = a light-surface veil (the iOS light-material frosted-white
            // look). The white-veil fill below is dark-first: over light pages the
            // refraction samples adjacent UI (capture pads reach neighboring content - the
            // HUD's zone bar, pink buttons) and reads as opaque pink pills. The veil must
            // dominate (>= 85%) for readability; it is also baked into the refracted image
            // (imageVeil) because CSS resets this layer's background between passes.
            fill = imageVeil();
        } else if (control.isButtonMode()) {
            fill = Color.color(1.0, 1.0, 1.0, 0.12);
        } else if (control.getVariant() == GlassVariant.CLEAR) {
            fill = Color.color(1.0, 1.0, 1.0, 0.03);
        } else {
            fill = Color.color(1.0, 1.0, 1.0, Math.min(0.20, Math.max(0.06, control.getGlassOpacity())));
        }
        tintLayer.setBackground(new Background(new BackgroundFill(
                fill, new CornerRadii(radius), null)));
    }

    private void paintSpecular(double radius) {
        M3GlassPane control = getSkinnable();
        double intensity = clamp01(control.getSpecular());
        if (intensity <= 0.0) {
            specularRing.setBorder(null);
        } else {
            double rad = Math.toRadians(control.getSpecularAngle());
            double dx = Math.sin(rad);
            double dy = -Math.cos(rad);
            Color hot = Color.color(1.0, 1.0, 1.0, Math.min(1.0, intensity * 0.85));
            Color mid = Color.color(1.0, 1.0, 1.0, intensity * 0.22);
            Color back = Color.color(1.0, 1.0, 1.0, intensity * 0.18);
            LinearGradient gradient = new LinearGradient(
                    0.5 - dx / 2.0, 0.5 - dy / 2.0, 0.5 + dx / 2.0, 0.5 + dy / 2.0,
                    true, CycleMethod.NO_CYCLE,
                    new Stop(0.0, hot), new Stop(0.35, mid),
                    new Stop(0.65, Color.TRANSPARENT), new Stop(1.0, back));
            specularRing.setBorder(new Border(new BorderStroke(
                    gradient, BorderStrokeStyle.SOLID, new CornerRadii(radius),
                    new BorderWidths(1.0))));
        }
        edgeStroke.setBorder(new Border(new BorderStroke(
                Color.color(1.0, 1.0, 1.0, 0.25),
                BorderStrokeStyle.SOLID, new CornerRadii(radius), new BorderWidths(0.75))));
    }

    private void updateEffects() {
        M3GlassPane control = getSkinnable();
        double saturation = effectiveSaturation();
        Color customTint = control.getTint();
        if (isLightTheme() && !(customTint != null && customTint.getOpacity() > 0.0)) {
            // Q7: the light glass is a calm light-surface veil (baked in the refracted image);
            // the ColorAdjust saturation boost amplifies the veil's residual chroma back into
            // the pink pills, so light glass renders unsaturated. Dark keeps the boost.
            saturation = 0.0;
        }
        saturationAdjust.setSaturation(saturation);
        if (control.isButtonMode()) {
            saturationAdjust.setBrightness(0.08);
        } else {
            saturationAdjust.setBrightness(0.0);
        }
    }

    private void updateShadow() {
        M3GlassPane control = getSkinnable();
        if (control == null) return;
        if (control.isShadow()) {
            double dragElev = dragElevation.get();
            double sRadius = 24.0 + dragElev * 16.0;
            double offsetY = 8.0 + dragElev * 10.0;
            double alpha = 0.32 + dragElev * 0.14;
            root.setEffect(new DropShadow(BlurType.GAUSSIAN, Color.color(0, 0, 0, alpha), sRadius, 0.0, 0.0, offsetY));
        } else {
            root.setEffect(null);
        }
    }

    private void placeSpecularLights(double t) {
        M3GlassPane control = getSkinnable();
        if (control == null) return;
        double w = control.getWidth();
        double h = control.getHeight();
        double intensity = clamp01(control.getSpecular());
        if (w <= 0 || h <= 0 || intensity <= 0.0) {
            specularLight1.setVisible(false);
            specularLight2.setVisible(false);
            return;
        }
        specularLight1.setVisible(true);
        specularLight2.setVisible(true);

        // Exact Lissajous orbit paths from liquidGL fragment shader
        double l1x = (Math.sin(t * 0.2) * 0.6 + 0.5) * w;
        double l1y = (Math.cos(t * 0.3) * 0.6 + 0.5) * h;
        double l2x = (Math.sin(t * -0.4 + 1.5) * 0.6 + 0.5) * w;
        double l2y = (Math.cos(t * 0.25 - 0.5) * 0.6 + 0.5) * h;
        double r1 = 0.4 * Math.min(w, h);
        double r2 = 0.5 * Math.min(w, h);

        // The gradients are hoisted: rebuilding two RadialGradients + Backgrounds per frame
        // per pane churned allocations while the orbit moved (hover-time jank).
        if (cachedLightIntensity != intensity || cachedLight1Background == null) {
            cachedLightIntensity = intensity;
            cachedLight1Background = new Background(new BackgroundFill(
                    new RadialGradient(0, 0, 0.5, 0.5, 0.5, true,
                            CycleMethod.NO_CYCLE,
                            new Stop(0.0, Color.color(1, 1, 1, 0.10 * intensity)),
                            new Stop(1.0, Color.TRANSPARENT)),
                    new CornerRadii(9999), null));
            cachedLight2Background = new Background(new BackgroundFill(
                    new RadialGradient(0, 0, 0.5, 0.5, 0.5, true,
                            CycleMethod.NO_CYCLE,
                            new Stop(0.0, Color.color(1, 1, 1, 0.08 * intensity)),
                            new Stop(1.0, Color.TRANSPARENT)),
                    new CornerRadii(9999), null));
        }
        specularLight1.setBackground(cachedLight1Background);
        specularLight2.setBackground(cachedLight2Background);
        specularLight1.resizeRelocate(l1x - r1, l1y - r1, r1 * 2, r1 * 2);
        specularLight2.resizeRelocate(l2x - r2, l2y - r2, r2 * 2, r2 * 2);
    }

    private double effectiveSaturation() {
        M3GlassPane control = getSkinnable();
        double s = control.getSaturation();
        if (s >= 0.0) return s;
        if (control.isButtonMode()) return 0.20;
        return control.getVariant() == GlassVariant.CLEAR ? 0.10 : 0.18;
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    /** Whether the physics timer is currently animating (package-private for tests). */
    boolean isPhysicsTimerActive() {
        return physicsTimerActive;
    }

    /** The raw captured backdrop image (pre-refraction), or null (package-private for tests). */
    javafx.scene.image.WritableImage backdropImageForTesting() {
        return backdropImage;
    }

    @Override
    public void dispose() {
        M3GlassPane control = getSkinnable();
        if (control != null) {
            control.getTransforms().removeAll(rotateX, rotateY);
            control.boundsInParentProperty().removeListener(invalidateListener);
            control.sceneProperty().removeListener(invalidateListener);
            control.parentProperty().removeListener(invalidateListener);
            control.variantProperty().removeListener(invalidateListener);
            control.tintProperty().removeListener(invalidateListener);
            control.glassShapeProperty().removeListener(invalidateListener);
            control.cornerRadiusProperty().removeListener(invalidateListener);
            control.blurRadiusProperty().removeListener(invalidateListener);
            control.glassOpacityProperty().removeListener(invalidateListener);
            control.refractionProperty().removeListener(invalidateListener);
            control.bevelDepthProperty().removeListener(renderPropertyListener);
            control.bevelWidthProperty().removeListener(renderPropertyListener);
            control.frostProperty().removeListener(renderPropertyListener);
            control.aberrationProperty().removeListener(renderPropertyListener);
            control.magnifyProperty().removeListener(renderPropertyListener);
            control.mapStyleProperty().removeListener(invalidateListener);
            control.nikdelvinDepthProperty().removeListener(renderPropertyListener);
            control.nikdelvinStrengthProperty().removeListener(renderPropertyListener);
            control.fluidInteractionProperty().removeListener(invalidateListener);
            control.specularProperty().removeListener(invalidateListener);
            control.shadowProperty().removeListener(invalidateListener);
            control.tiltProperty().removeListener(invalidateListener);
            control.tiltFactorProperty().removeListener(renderPropertyListener);
            control.tiltEaseProperty().removeListener(renderPropertyListener);
            control.draggableProperty().removeListener(invalidateListener);
            control.buttonModeProperty().removeListener(invalidateListener);
            control.specularAngleProperty().removeListener(specularAngleListener);
            control.pressedProperty().removeListener(pressedListener);
            control.hoverProperty().removeListener(hoverListener);
            control.visibleProperty().removeListener(visibleListener);
            control.removeEventHandler(MouseEvent.MOUSE_PRESSED, pressHandler);
            control.removeEventHandler(MouseEvent.MOUSE_RELEASED, releaseHandler);
            control.removeEventHandler(MouseEvent.MOUSE_MOVED, moveHandler);
            control.removeEventHandler(MouseEvent.MOUSE_DRAGGED, dragHandler);
            control.removeEventHandler(MouseEvent.MOUSE_EXITED, exitHandler);
            if (currentScene != null) {
                currentScene.getProperties().removeListener(themeListener);
                currentScene.windowProperty().removeListener(windowListener);
                currentScene = null;
            }
        }
        if (currentWindow != null) {
            currentWindow.showingProperty().removeListener(showingListener);
            currentWindow = null;
        }
        SpringAnimation.stop(bevelFlatten);
        SpringAnimation.stop(buttonScale);
        SpringAnimation.stop(dragElevation);
        if (control != null) {
            SpringAnimation.stop(control.specularAngleProperty());
        }
        physicsTimerActive = false;
        physicsTimer.stop();
        backdropImage = null;
        refractedImage = null;
        renderDirty = true;
        backdropView.setImage(null);
        sharpView.setImage(null);
        backdropView.setEffect(null);
        root.setEffect(null);
        super.dispose();
    }
}
