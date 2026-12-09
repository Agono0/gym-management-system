package io.m3fx.controls.workout;

import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.internal.SpringAnimation;
import io.m3fx.controls.internal.ThemeColors;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.controls.internal.M3Fonts;
import javafx.beans.property.*;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import javafx.scene.transform.Scale;

import java.util.ArrayList;
import java.util.List;

@SuppressWarnings("this-escape")
public class M3RepCounter extends VBox {

    private final IntegerProperty reps = new SimpleIntegerProperty(this, "reps", 0);
    private final IntegerProperty targetReps = new SimpleIntegerProperty(this, "targetReps", 12);
    private final IntegerProperty currentSet = new SimpleIntegerProperty(this, "currentSet", 1);
    private final IntegerProperty totalSets = new SimpleIntegerProperty(this, "totalSets", 4);
    private final DoubleProperty cadence = new SimpleDoubleProperty(this, "cadence", 0.0);

    private final Canvas canvas = new Canvas(220, 220);
    private final Scale bounceScale = new Scale(1.0, 1.0, 110, 110);
    private final Label setLabel = new Label();
    private final Label cadenceLabel = new Label();

    private final List<Long> repTimestamps = new ArrayList<>();

    public M3RepCounter() {
        this(12, 4);
    }

    public M3RepCounter(int targetReps, int totalSets) {
        getStyleClass().add("m3-rep-counter");
        setAlignment(Pos.CENTER);
        setSpacing(12);

        setTargetReps(targetReps);
        setTotalSets(totalSets);

        canvas.getTransforms().add(bounceScale);

        setLabel.getStyleClass().add("m3-rep-counter-set");
        setLabel.getStyleClass().add("label-large-emphasized");
        updateSetLabel();

        cadenceLabel.getStyleClass().add("m3-rep-counter-cadence");
        cadenceLabel.getStyleClass().add("body-small");
        cadenceLabel.setText(M3WorkoutText.text("workout.reps.cadence", "Cadence: {0} reps/min", "0"));

        M3Button repBtn = new M3Button(M3WorkoutText.text("workout.reps.count", "Count Rep (+1)"), ButtonVariant.FILLED);
        repBtn.setOnAction(e -> countRep());

        M3Button nextSetBtn = new M3Button(M3WorkoutText.text("workout.reps.nextSet", "Next Set"), ButtonVariant.TONAL);
        nextSetBtn.setOnAction(e -> nextSet());

        M3Button resetBtn = new M3Button(M3WorkoutText.text("workout.reset", "Reset"), ButtonVariant.OUTLINED);
        resetBtn.setOnAction(e -> reset());

        FlowPane buttonBar = new FlowPane(8, 8, repBtn, nextSetBtn, resetBtn);
        buttonBar.setAlignment(Pos.CENTER);

        getChildren().addAll(setLabel, canvas, cadenceLabel, buttonBar);

        reps.addListener((obs, o, n) -> {
            redraw();
            triggerBounce();
        });
        this.targetReps.addListener(e -> redraw());
        this.currentSet.addListener(e -> {
            updateSetLabel();
            redraw();
        });
        sceneProperty().addListener((obs, o, n) -> redraw());

        redraw();
    }

    public void countRep() {
        long now = System.currentTimeMillis();
        repTimestamps.add(now);

        repTimestamps.removeIf(t -> now - t > 30_000);

        if (repTimestamps.size() >= 2) {
            long durationMs = now - repTimestamps.get(0);
            if (durationMs > 1000) {
                double rpm = (repTimestamps.size() - 1) / (durationMs / 60000.0);
                cadence.set(Math.round(rpm * 10.0) / 10.0);
            }
        }
        cadenceLabel.setText(M3WorkoutText.text("workout.reps.cadence", "Cadence: {0} reps/min", String.format("%.1f", cadence.get())));

        setReps(getReps() + 1);
    }

    public void nextSet() {
        if (getCurrentSet() < getTotalSets()) {
            setCurrentSet(getCurrentSet() + 1);
            setReps(0);
            repTimestamps.clear();
            cadence.set(0.0);
            cadenceLabel.setText(M3WorkoutText.text("workout.reps.cadence", "Cadence: {0} reps/min", "0"));
        }
    }

    public void reset() {
        setReps(0);
        setCurrentSet(1);
        repTimestamps.clear();
        cadence.set(0.0);
        cadenceLabel.setText(M3WorkoutText.text("workout.reps.cadence", "Cadence: {0} reps/min", "0"));
    }

    private void triggerBounce() {
        bounceScale.setX(1.24);
        bounceScale.setY(1.24);
        SpringAnimation.animate(bounceScale.xProperty(), 1.0, SpringAnimation.BOUNCY, null);
        SpringAnimation.animate(bounceScale.yProperty(), 1.0, SpringAnimation.BOUNCY, null);
    }

    private void updateSetLabel() {
        setLabel.setText(M3WorkoutText.text("workout.reps.set", "SET {0} OF {1}", String.valueOf(getCurrentSet()), String.valueOf(getTotalSets())));
    }

    private void redraw() {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.clearRect(0, 0, 220, 220);

        double cx = 110.0;
        double cy = 110.0;
        double radius = 90.0;
        double trackW = 12.0;

        int curReps = getReps();
        int target = Math.max(1, getTargetReps());
        double progress = Math.max(0.0, Math.min(1.0, (double) curReps / target));

        Color trackColor = ThemeColors.resolve(this, ColorRole.OUTLINE_VARIANT);
        gc.setStroke(Color.color(trackColor.getRed(), trackColor.getGreen(), trackColor.getBlue(), 0.3));
        gc.setLineWidth(trackW);
        gc.setLineCap(StrokeLineCap.ROUND);
        gc.strokeArc(cx - radius, cy - radius, radius * 2, radius * 2, 90, -360, ArcType.OPEN);

        Color primary = ThemeColors.resolve(this, ColorRole.PRIMARY);
        Color accent = (curReps >= target) ? ThemeColors.resolve(this, ColorRole.TERTIARY) : primary;

        if (progress > 0) {
            gc.setStroke(accent);
            gc.setLineWidth(trackW);
            gc.strokeArc(cx - radius, cy - radius, radius * 2, radius * 2, 90, -360 * progress, ArcType.OPEN);
        }

        Color onSurface = ThemeColors.resolve(this, ColorRole.ON_SURFACE);
        Color onSurfaceVar = ThemeColors.resolve(this, ColorRole.ON_SURFACE_VARIANT);

        gc.setTextAlign(TextAlignment.CENTER);
        gc.setTextBaseline(VPos.CENTER);

        gc.setFill(onSurface);
        gc.setFont(M3Fonts.face(this, FontWeight.BOLD, 46));
        gc.fillText(String.valueOf(curReps), cx, cy - 8);

        gc.setFill(onSurfaceVar);
        gc.setFont(M3Fonts.face(this, FontWeight.BOLD, 12));
        String sub = (curReps >= target) ? M3WorkoutText.text("workout.reps.targetMet", "TARGET MET!") : M3WorkoutText.text("workout.reps.goal", "GOAL: {0}", String.valueOf(target));
        gc.fillText(sub, cx, cy + 28);
    }

    public IntegerProperty repsProperty() {
        return reps;
    }

    public int getReps() {
        return reps.get();
    }

    public void setReps(int reps) {
        this.reps.set(reps);
    }

    public IntegerProperty targetRepsProperty() {
        return targetReps;
    }

    public int getTargetReps() {
        return targetReps.get();
    }

    public void setTargetReps(int targetReps) {
        this.targetReps.set(targetReps);
    }

    public IntegerProperty currentSetProperty() {
        return currentSet;
    }

    public int getCurrentSet() {
        return currentSet.get();
    }

    public void setCurrentSet(int currentSet) {
        this.currentSet.set(currentSet);
    }

    public IntegerProperty totalSetsProperty() {
        return totalSets;
    }

    public int getTotalSets() {
        return totalSets.get();
    }

    public void setTotalSets(int totalSets) {
        this.totalSets.set(totalSets);
    }

    public DoubleProperty cadenceProperty() {
        return cadence;
    }

    public double getCadence() {
        return cadence.get();
    }
}
