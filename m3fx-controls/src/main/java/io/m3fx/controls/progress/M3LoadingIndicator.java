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

@SuppressWarnings("this-escape")
public class M3LoadingIndicator extends Region {

    private static final double CYCLE_SECONDS = 1.6;

    private static final double MIN_CORNER_FRACTION = 0.18;

    private static final double MAX_CORNER_FRACTION = 0.5;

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

    public M3LoadingIndicator() {
        this(48.0);
    }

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

    public DoubleProperty sizeProperty() {
        return size;
    }

    public double getSize() {
        return size.get();
    }

    public void setSize(double value) {
        this.size.set(value <= 0 ? 48.0 : value);
    }

    public BooleanProperty autoStartProperty() {
        return autoStart;
    }

    public boolean isAutoStart() {
        return autoStart.get();
    }

    public void setAutoStart(boolean value) {
        this.autoStart.set(value);
    }

    public ReadOnlyBooleanProperty runningProperty() {
        return running.getReadOnlyProperty();
    }

    public boolean isRunning() {
        return running.get();
    }

    public void start() {
        explicitlyStopped = false;
        if (MotionTokens.isReducedMotion()) {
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

    void advance(double seconds) {
        if (seconds <= 0 || Double.isNaN(seconds)) {
            return;
        }
        phase = (phase + seconds / CYCLE_SECONDS) % 1.0;
    }

    double phaseForTesting() {
        return phase;
    }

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
