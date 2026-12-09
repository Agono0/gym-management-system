package io.m3fx.controls.progress;

import io.m3fx.controls.common.M3ControlText;
import io.m3fx.controls.internal.ThemeColors;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.token.MotionTokens;
import javafx.animation.AnimationTimer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.AccessibleRole;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;

/**
 * M3 Expressive loading indicator: a rounded square that morphs towards a circle while it
 * rotates, the shape-morph loader the Expressive motion language uses for indeterminate work.
 *
 * <p>See <a href="https://m3.material.io/components/loading-indicator/overview">M3 loading
 * indicator</a> and {@code docs/SPEC_NOTES/loading-indicator.md}. The morph is driven by a
 * single continuous cycle rather than discrete keyframes, so there is no seam when the cycle
 * repeats. Reduced motion ({@link MotionTokens#isReducedMotion()}) draws one static frame
 * instead of animating.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3LoadingIndicator extends Region {

    /** Seconds for one full rotation and morph cycle. */
    private static final double CYCLE_SECONDS = 1.6;

    /** Corner radius at the rounded-square end of the morph, as a fraction of the side. */
    private static final double MIN_CORNER_FRACTION = 0.18;

    /** Corner radius at the circular end of the morph, as a fraction of the side. */
    private static final double MAX_CORNER_FRACTION = 0.5;

    /** Side of the morphing shape relative to the indicator size. */
    private static final double SHAPE_FRACTION = 0.62;

    private final DoubleProperty size = new SimpleDoubleProperty(this, "size", 48.0);
    private final BooleanProperty autoStart = new SimpleBooleanProperty(this, "autoStart", true);
    private final ReadOnlyBooleanWrapper running = new ReadOnlyBooleanWrapper(this, "running", false);

    private final Canvas canvas = new Canvas();
    private AnimationTimer timer;
    private double phase;
    private long lastFrameNanos;
    private boolean explicitlyStopped;

    int renderCountForTesting;

    /** Creates a 48dp indicator that starts animating once it joins a scene. */
    public M3LoadingIndicator() {
        this(48.0);
    }

    /**
     * Creates an indicator of the given size.
     *
     * @param size edge length in dp; the morphing shape is drawn at 62% of it
     */
    public M3LoadingIndicator(double size) {
        getStyleClass().add("m3-loading-indicator");
        setAccessibleRole(AccessibleRole.PROGRESS_INDICATOR);
        setAccessibleText(M3ControlText.text("control.loadingIndicator.loading", "Loading"));
        getChildren().add(canvas);
        setSize(size);
        this.size.addListener((obs, oldValue, newValue) -> {
            requestLayout();
            render();
        });
        sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null && isAutoStart() && !explicitlyStopped) {
                start();
            } else if (newScene == null) {
                stopTimer();
            }
        });
    }

    /** Indicator edge length in dp. */
    public DoubleProperty sizeProperty() {
        return size;
    }

    /** The indicator edge length in dp. */
    public double getSize() {
        return size.get();
    }

    /** Sets the indicator edge length in dp. */
    public void setSize(double value) {
        this.size.set(value <= 0 ? 48.0 : value);
    }

    /** Whether the indicator starts animating as soon as it joins a scene (default true). */
    public BooleanProperty autoStartProperty() {
        return autoStart;
    }

    /** Whether the indicator starts animating as soon as it joins a scene. */
    public boolean isAutoStart() {
        return autoStart.get();
    }

    /** Sets whether the indicator starts animating as soon as it joins a scene. */
    public void setAutoStart(boolean value) {
        this.autoStart.set(value);
    }

    /** Whether the indicator is currently animating. */
    public ReadOnlyBooleanProperty runningProperty() {
        return running.getReadOnlyProperty();
    }

    /** Whether the indicator is currently animating. */
    public boolean isRunning() {
        return running.get();
    }

    /** Starts the morph cycle; a no-op when it is already running. */
    public void start() {
        explicitlyStopped = false;
        if (MotionTokens.isReducedMotion()) {
            // Reduced motion: one static frame, no repeating animation.
            stopTimer();
            render();
            return;
        }
        if (timer != null) {
            return;
        }
        lastFrameNanos = 0L;
        timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (lastFrameNanos != 0L) {
                    advance((now - lastFrameNanos) / 1_000_000_000.0);
                }
                lastFrameNanos = now;
                render();
            }
        };
        timer.start();
        running.set(true);
    }

    /** Stops the morph cycle and leaves the last frame on screen. */
    public void stop() {
        explicitlyStopped = true;
        stopTimer();
    }

    private void stopTimer() {
        if (timer != null) {
            timer.stop();
            timer = null;
        }
        lastFrameNanos = 0L;
        running.set(false);
    }

    /**
     * Advances the cycle phase, wrapping at 1.0.
     *
     * @param seconds elapsed time in seconds
     */
    void advance(double seconds) {
        if (seconds <= 0 || Double.isNaN(seconds)) {
            return;
        }
        phase = (phase + seconds / CYCLE_SECONDS) % 1.0;
    }

    /** Current cycle phase in {@code [0, 1)} (package-private for tests). */
    double phaseForTesting() {
        return phase;
    }

    /**
     * Corner radius of the morphing shape for a cycle phase: the rounded-square corner at
     * phase 0 and 1, the circular corner at phase 0.5, with no discontinuity at the wrap.
     *
     * @param phase cycle phase in {@code [0, 1]}
     * @param side edge length of the shape
     * @return corner radius in pixels
     */
    static double cornerRadius(double phase, double side) {
        double t = 0.5 - 0.5 * Math.cos(2.0 * Math.PI * phase);
        return side * (MIN_CORNER_FRACTION + (MAX_CORNER_FRACTION - MIN_CORNER_FRACTION) * t);
    }

    @Override
    protected double computePrefWidth(double height) {
        return getSize();
    }

    @Override
    protected double computePrefHeight(double width) {
        return getSize();
    }

    @Override
    protected double computeMinWidth(double height) {
        return getSize();
    }

    @Override
    protected double computeMinHeight(double width) {
        return getSize();
    }

    @Override
    protected void layoutChildren() {
        double side = getSize();
        canvas.setWidth(side);
        canvas.setHeight(side);
        canvas.relocate((getWidth() - side) / 2.0, (getHeight() - side) / 2.0);
        render();
    }

    /** Draws the current frame (also the reduced-motion still frame). */
    private void render() {
        renderCountForTesting++;
        double side = getSize();
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.clearRect(0, 0, side, side);
        if (side <= 0) {
            return;
        }
        double shapeSide = side * SHAPE_FRACTION;
        double radius = cornerRadius(phase, shapeSide);
        Color fill = ThemeColors.resolve(this, ColorRole.PRIMARY);
        gc.save();
        gc.translate(side / 2.0, side / 2.0);
        gc.rotate(360.0 * phase);
        gc.setFill(fill);
        gc.fillRoundRect(-shapeSide / 2.0, -shapeSide / 2.0, shapeSide, shapeSide,
                radius * 2.0, radius * 2.0);
        gc.restore();
    }
}
