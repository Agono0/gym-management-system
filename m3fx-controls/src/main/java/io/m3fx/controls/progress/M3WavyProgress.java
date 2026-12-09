package io.m3fx.controls.progress;

import io.m3fx.controls.internal.ThemeColors;
import io.m3fx.core.theme.ColorRole;
import javafx.animation.AnimationTimer;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.value.ChangeListener;
import javafx.scene.AccessibleRole;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Control;
import javafx.scene.control.Skin;
import javafx.scene.control.SkinBase;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;

@SuppressWarnings("this-escape")
public class M3WavyProgress extends Control {

    public static final double INDETERMINATE = -1;

    private final DoubleProperty progress =
            new SimpleDoubleProperty(this, "progress", INDETERMINATE);

    public M3WavyProgress() {
        this(INDETERMINATE);
    }

    public M3WavyProgress(double progress) {
        getStyleClass().add("m3-wavy-progress");
        setProgress(progress);
        setAccessibleRole(AccessibleRole.PROGRESS_INDICATOR);
        setFocusTraversable(false);
        setMinHeight(10);
        setPrefHeight(10);
        setMaxHeight(10);
    }

    public DoubleProperty progressProperty() {
        return progress;
    }

    public double getProgress() {
        return progress.get();
    }

    public void setProgress(double progress) {
        this.progress.set(progress);
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new WavySkin(this);
    }

    static final class WavySkin extends SkinBase<M3WavyProgress> {
        private static final double WAVELENGTH_DETERMINATE = 40;
        private static final double WAVELENGTH_INDETERMINATE = 20;
        private static final double AMPLITUDE = 3;
        private static final double STROKE = 4;
        private static final double FLAT_BELOW = 0.10;
        private static final double FLAT_ABOVE = 0.95;

        private final Pane root = new Pane();
        private final Canvas canvas = new Canvas();
        private double phase;
        private final AnimationTimer loop =
                new AnimationTimer() {
                    private long last = -1;

                    @Override
                    public void handle(long now) {
                        if (last < 0) {
                            last = now;
                            return;
                        }
                        double dt = Math.min((now - last) / 1_000_000_000.0, 0.1);
                        last = now;
                        phase += dt * 7.5;
                        draw();
                    }
                };

        private final ChangeListener<Number> progressListener = (obs, oldV, newV) -> draw();
        private final ChangeListener<Number> widthListener = (obs, oldV, newV) -> draw();
        private final ChangeListener<javafx.scene.Scene> sceneListener = (obs, oldV, newV) -> {
            if (newV == null) {
                loop.stop();
            } else {
                loop.start();
                draw();
            }
        };

        WavySkin(M3WavyProgress control) {
            super(control);
            root.getStyleClass().add("m3-wavy-root");
            root.getChildren().add(canvas);
            canvas.widthProperty().bind(root.widthProperty());
            canvas.heightProperty().bind(root.heightProperty());
            getChildren().add(root);
            loop.start();
            control.progressProperty().addListener(progressListener);
            control.widthProperty().addListener(widthListener);
            control.sceneProperty().addListener(sceneListener);
        }

        @Override
        public void dispose() {
            loop.stop();
            M3WavyProgress control = getSkinnable();
            if (control != null) {
                control.progressProperty().removeListener(progressListener);
                control.widthProperty().removeListener(widthListener);
                control.sceneProperty().removeListener(sceneListener);
            }
            canvas.widthProperty().unbind();
            canvas.heightProperty().unbind();
            super.dispose();
        }

        private void draw() {
            M3WavyProgress control = getSkinnable();
            if (control == null) {
                return;
            }
            double w = Math.max(0, canvas.getWidth());
            double h = Math.max(0, canvas.getHeight());
            if (w <= 0 || h <= 0) {
                return;
            }
            Color track = ThemeColors.resolve(control, ColorRole.SURFACE_CONTAINER_HIGHEST);
            Color wave = ThemeColors.resolve(control, ColorRole.PRIMARY);
            GraphicsContext g = canvas.getGraphicsContext2D();
            g.clearRect(0, 0, w, h);
            double centerY = h / 2;
            g.setFill(track);
            g.fillRoundRect(0, centerY - STROKE / 2, w, STROKE, STROKE, STROKE);
            double value = control.getProgress();
            boolean indeterminate = value < 0;
            double limit = indeterminate ? w : w * Math.min(1, Math.max(0, value));
            double wavelength = indeterminate ? WAVELENGTH_INDETERMINATE : WAVELENGTH_DETERMINATE;
            double amplitude = AMPLITUDE;
            if (!indeterminate && (value < FLAT_BELOW || value > FLAT_ABOVE)) {
                amplitude = 0;
            }
            g.setStroke(wave);
            g.setLineWidth(STROKE);
            g.setLineCap(StrokeLineCap.ROUND);
            g.beginPath();
            boolean penDown = false;
            for (double x = 0; x <= limit; x += 2) {
                double y = centerY + amplitude * Math.sin((x / wavelength) * 2 * Math.PI + phase);
                if (!penDown) {
                    g.moveTo(x, y);
                    penDown = true;
                } else {
                    g.lineTo(x, y);
                }
            }
            g.stroke();
        }
    }
}
