package io.m3fx.controls.progress;

import io.m3fx.core.token.OvershootSpline;
import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.value.ChangeListener;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Scene;
import javafx.scene.control.Control;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Skin;
import javafx.scene.control.SkinBase;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

@SuppressWarnings("this-escape")
public class M3LinearProgress extends Control {

    public static final double INDETERMINATE = -1;

    private final DoubleProperty progress =
            new SimpleDoubleProperty(this, "progress", INDETERMINATE);
    private final BooleanProperty indeterminate =
            new SimpleBooleanProperty(this, "indeterminate", true);

    public M3LinearProgress() {
        this(INDETERMINATE);
    }

    public M3LinearProgress(double progress) {
        getStyleClass().add("m3-linear-progress");
        setProgress(progress);
        progressProperty().addListener((obs, oldV, newV) -> syncIndeterminate(newV.doubleValue()));
        setAccessibleRole(AccessibleRole.PROGRESS_INDICATOR);
        setFocusTraversable(false);
        setMinHeight(4);
        setPrefHeight(4);
        setMaxHeight(4);
        syncIndeterminate(getProgress());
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

    public BooleanProperty indeterminateProperty() {
        return indeterminate;
    }

    public boolean isIndeterminate() {
        return indeterminate.get();
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new LinearSkin(this);
    }

    private void syncIndeterminate(double value) {
        boolean nowIndeterminate = value < 0;
        indeterminate.set(nowIndeterminate);
        pseudoClassStateChanged(PseudoClass.getPseudoClass("indeterminate"), nowIndeterminate);
    }

    static final class LinearSkin extends SkinBase<M3LinearProgress> {

        private static final double THICKNESS = 4;
        private static final double STOP_DOT = 4;
        private static final double GAP = 4;
        private static final double SHOW_DOT_THRESHOLD = 0.01;
        private static final Duration CYCLE = Duration.millis(2000);

        private final StackPane root = new StackPane();
        private final HBox determinateRow = new HBox();
        private final Region activeBar = new Region();
        private final Region leadGap = new Region();
        private final Region trackTail = new Region();
        private final Region endGap = new Region();
        private final Region stopDot = new Region();

        private final StackPane indeterminateLayer = new StackPane();
        private final Region track = new Region();
        private final Region primaryBar = new Region();
        private final Region secondaryBar = new Region();
        private final Rectangle clip = new Rectangle();

        private final DoubleProperty primaryTxFraction =
                new SimpleDoubleProperty(this, "primaryTxFraction", 0);
        private final DoubleProperty primaryWidthFraction =
                new SimpleDoubleProperty(this, "primaryWidthFraction", 0.08);
        private final DoubleProperty secondaryTxFraction =
                new SimpleDoubleProperty(this, "secondaryTxFraction", 0);
        private final DoubleProperty secondaryWidthFraction =
                new SimpleDoubleProperty(this, "secondaryWidthFraction", 0.08);

        private Timeline indeterminateLoop;
        private boolean inScene;

        private final ChangeListener<Number> progressListener =
                (obs, oldV, newV) -> layoutDeterminate();
        private final ChangeListener<Boolean> indeterminateListener = (obs, oldV, newV) ->
                updateMode();
        private final ChangeListener<Number> widthListener = (obs, oldV, newV) -> {
            if (getSkinnable() != null && getSkinnable().isIndeterminate() && inScene) {
                startLoop();
            }
            layoutDeterminate();
        };
        private final ChangeListener<Scene> sceneListener = (obs, oldV, newV) -> {
            inScene = newV != null;
            updateMode();
        };

        LinearSkin(M3LinearProgress control) {
            super(control);


            activeBar.getStyleClass().add("m3-linear-active");
            leadGap.getStyleClass().add("m3-linear-gap");
            trackTail.getStyleClass().add("m3-linear-track");
            endGap.getStyleClass().add("m3-linear-gap");
            stopDot.getStyleClass().add("m3-linear-stop");
            activeBar.setPrefHeight(THICKNESS);
            leadGap.setPrefSize(GAP, THICKNESS);
            trackTail.setPrefHeight(THICKNESS);
            endGap.setPrefSize(GAP, THICKNESS);
            stopDot.setPrefSize(STOP_DOT, STOP_DOT);
            stopDot.setOpacity(0);
            HBox.setHgrow(trackTail, Priority.ALWAYS);
            activeBar.setVisible(false);
            leadGap.setVisible(false);
            determinateRow.setFillHeight(true);
            determinateRow.getChildren()
                    .addAll(activeBar, leadGap, trackTail, endGap, stopDot);
            determinateRow.setMaxWidth(Double.MAX_VALUE);

            track.getStyleClass().add("m3-linear-track");
            primaryBar.getStyleClass().add("m3-linear-active");
            secondaryBar.getStyleClass().add("m3-linear-secondary");
            track.setPrefHeight(THICKNESS);
            track.setMaxWidth(Double.MAX_VALUE);
            primaryBar.setPrefHeight(THICKNESS);
            primaryBar.setMaxWidth(USE_PREF_SIZE);
            secondaryBar.setPrefHeight(THICKNESS);
            secondaryBar.setMaxWidth(USE_PREF_SIZE);
            StackPane.setAlignment(primaryBar, Pos.CENTER_LEFT);
            StackPane.setAlignment(secondaryBar, Pos.CENTER_LEFT);
            primaryBar.setVisible(false);
            secondaryBar.setVisible(false);
            indeterminateLayer.getChildren().addAll(track, primaryBar, secondaryBar);
            indeterminateLayer.setMaxWidth(Double.MAX_VALUE);
            primaryBar.translateXProperty().bind(primaryTxFraction.multiply(root.widthProperty()));
            primaryBar.prefWidthProperty().bind(primaryWidthFraction.multiply(root.widthProperty()));
            secondaryBar.translateXProperty()
                    .bind(secondaryTxFraction.multiply(root.widthProperty()));
            secondaryBar.prefWidthProperty()
                    .bind(secondaryWidthFraction.multiply(root.widthProperty()));

            root.getStyleClass().add("m3-linear-progress-bar");
            root.getChildren().addAll(indeterminateLayer, determinateRow);
            clip.widthProperty().bind(root.widthProperty());
            clip.heightProperty().bind(root.heightProperty());
            root.setClip(clip);
            getChildren().add(root);

            control.progressProperty().addListener(progressListener);
            control.indeterminateProperty().addListener(indeterminateListener);
            control.widthProperty().addListener(widthListener);
            control.sceneProperty().addListener(sceneListener);
            inScene = control.getScene() != null;
            updateMode();
        }

        private void updateMode() {
            M3LinearProgress control = getSkinnable();
            if (control == null) {
                return;
            }
            boolean indeterminate = control.isIndeterminate();
            determinateRow.setVisible(!indeterminate);
            indeterminateLayer.setVisible(indeterminate);
            primaryBar.setVisible(indeterminate && inScene);
            secondaryBar.setVisible(indeterminate && inScene);
            if (indeterminate) {
                stopLoop();
                if (inScene) {
                    startLoop();
                }
            } else {
                stopLoop();
                layoutDeterminate();
            }
        }

        private void layoutDeterminate() {
            M3LinearProgress control = getSkinnable();
            if (control == null || control.isIndeterminate() || control.getWidth() <= 0) {
                return;
            }
            double frac = Math.max(0, Math.min(1, control.getProgress()));
            boolean showDot = frac > SHOW_DOT_THRESHOLD;
            stopDot.setOpacity(showDot ? 1 : 0);
            stopDot.setVisible(true);
            boolean hasBar = frac > 0;
            activeBar.setVisible(hasBar);
            leadGap.setVisible(hasBar);
            if (hasBar) {
                double trackArea = Math.max(0, control.getWidth() - GAP - STOP_DOT);
                activeBar.setPrefWidth(frac * trackArea);
            }
        }

        private void startLoop() {
            M3LinearProgress control = getSkinnable();
            if (control == null || control.getWidth() <= 0) {
                return;
            }
            if (indeterminateLoop != null
                    && indeterminateLoop.getStatus() == Animation.Status.RUNNING) {
                return;
            }
            if (indeterminateLoop == null) {
                indeterminateLoop = buildLoop();
                indeterminateLoop.setCycleCount(Timeline.INDEFINITE);
            }
            indeterminateLoop.play();
        }

        private void stopLoop() {
            if (indeterminateLoop != null) {
                indeterminateLoop.stop();
                indeterminateLoop = null;
            }
        }

        Timeline indeterminateLoopForTesting() {
            return indeterminateLoop;
        }

        private Timeline buildLoop() {
            Interpolator pTx1 = Interpolator.SPLINE(0.5, 0, 0.701732, 0.495819);
            Interpolator pTx2 = Interpolator.SPLINE(0.302435, 0.381352, 0.55, 0.956352);
            Interpolator pW1 = Interpolator.SPLINE(0.334731, 0.12482, 0.785844, 1);
            Interpolator pW2 = Interpolator.SPLINE(0.06, 0.11, 0.6, 1);
            Interpolator sTx1 = Interpolator.SPLINE(0.15, 0, 0.515058, 0.409685);
            Interpolator sTx2 = Interpolator.SPLINE(0.31033, 0.284058, 0.8, 0.733712);
            Interpolator sTx3 = Interpolator.SPLINE(0.4, 0.627035, 0.6, 0.902026);
            Interpolator sW1 = Interpolator.SPLINE(0.205028, 0.057051, 0.57661, 0.453971);
            Interpolator sW2 = new OvershootSpline(0.152313, 0.196432, 0.648374, 1.00432);
            Interpolator sW3 = new OvershootSpline(0.257759, -0.003163, 0.211762, 1.38179);

            return new Timeline(
                    frame(0, kv(primaryTxFraction, 0, Interpolator.LINEAR),
                            kv(primaryWidthFraction, 0.08, Interpolator.LINEAR)),
                    frame(0.20, kv(primaryTxFraction, 0, Interpolator.LINEAR)),
                    frame(0.3665, kv(primaryWidthFraction, 0.08, Interpolator.LINEAR)),
                    frame(0.5915, kv(primaryTxFraction, 0.836714, pTx1)),
                    frame(0.6915, kv(primaryWidthFraction, 0.661479, pW1)),
                    frame(1, kv(primaryTxFraction, 2.00611, pTx2),
                            kv(primaryWidthFraction, 0.08, pW2)),
                    frame(0, kv(secondaryTxFraction, 0, Interpolator.LINEAR),
                            kv(secondaryWidthFraction, 0.08, Interpolator.LINEAR)),
                    frame(0.1915, kv(secondaryWidthFraction, 0.457104, sW1)),
                    frame(0.25, kv(secondaryTxFraction, 0.376519, sTx1)),
                    frame(0.4415, kv(secondaryWidthFraction, 0.72796, sW2)),
                    frame(0.4835, kv(secondaryTxFraction, 0.843862, sTx2)),
                    frame(1, kv(secondaryTxFraction, 1.60278, sTx3),
                            kv(secondaryWidthFraction, 0.08, sW3)));
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static KeyFrame frame(double fraction, KeyValue... keyValues) {
            return new KeyFrame(Duration.millis(CYCLE.toMillis() * fraction), keyValues);
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static KeyValue kv(
                DoubleProperty property, double value, Interpolator interpolator) {
            return new KeyValue(property, value, interpolator);
        }

        @Override
        public void dispose() {
            stopLoop();
            M3LinearProgress control = getSkinnable();
            if (control != null) {
                control.progressProperty().removeListener(progressListener);
                control.indeterminateProperty().removeListener(indeterminateListener);
                control.widthProperty().removeListener(widthListener);
                control.sceneProperty().removeListener(sceneListener);
            }
            clip.widthProperty().unbind();
            clip.heightProperty().unbind();
            primaryBar.translateXProperty().unbind();
            primaryBar.prefWidthProperty().unbind();
            secondaryBar.translateXProperty().unbind();
            secondaryBar.prefWidthProperty().unbind();
            super.dispose();
        }
    }

    public static ProgressIndicator circular(double progress) {
        ProgressIndicator indicator = new ProgressIndicator(progress);
        indicator.getStyleClass().add("m3-circular-progress");
        indicator.setAccessibleRole(AccessibleRole.PROGRESS_INDICATOR);
        indicator.setFocusTraversable(false);
        return indicator;
    }
}
