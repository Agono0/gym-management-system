package io.m3fx.controls.workout;

import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.card.M3Card;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;

/**
 * Unified Live Smart Gym Workout HUD Cockpit bringing together kinetic rep counting,
 * cardiac intensity zones, and HIIT interval timing.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3WorkoutHUD extends VBox {

    private final M3RepCounter repCounter = new M3RepCounter(12, 4);
    private final M3IntervalTimer intervalTimer = new M3IntervalTimer(45, 15, 8);
    private final M3HeartRateZones heartRateZones = new M3HeartRateZones(190);

    private final Label exerciseTitle = new Label();

    /** Creates a unified live workout HUD station. */
    public M3WorkoutHUD() {
        getStyleClass().add("m3-workout-hud");
        setSpacing(20);
        setPadding(new Insets(16));

        exerciseTitle.getStyleClass().addAll("title-medium-emphasized", "m3-workout-hud-title");
        exerciseTitle.setWrapText(true);

        // Upper Row: Rep Counter Card & Interval Timer Card
        M3Card repCard = new M3Card(CardVariant.OUTLINED);
        Label repHeading = new Label(M3WorkoutText.text(
                "workout.hud.repCounter", "Kinetic Rep Counter & Cadence"));
        repHeading.getStyleClass().add("label-large");
        VBox repBox = new VBox(10, repHeading, repCounter);
        repBox.setAlignment(Pos.CENTER);
        repBox.setPadding(new Insets(14));
        repCard.setContent(repBox);

        M3Card timerCard = new M3Card(CardVariant.OUTLINED);
        Label timerHeading = new Label(M3WorkoutText.text(
                "workout.hud.intervalTimer", "HIIT / Tabata Interval Work-Rest Timer"));
        timerHeading.getStyleClass().add("label-large");
        VBox timerBox = new VBox(10, timerHeading, intervalTimer);
        timerBox.setAlignment(Pos.CENTER);
        timerBox.setPadding(new Insets(14));
        timerCard.setContent(timerBox);

        // FlowPane: the two cards stack on narrow hosts instead of forcing the HUD 800px wide.
        FlowPane upperRow = new FlowPane(18, 18, repCard, timerCard);
        upperRow.setAlignment(Pos.CENTER);
        // FlowPane reports its wrap length as its minimum; let the VBox shrink it so the cards wrap.
        upperRow.setMinWidth(0);
        // A card never grows past the row: on narrow hosts it takes the full width and wraps below.
        repCard.maxWidthProperty().bind(upperRow.widthProperty());
        timerCard.maxWidthProperty().bind(upperRow.widthProperty());

        // Lower Row: Cardiac Zones. The HUD reads a pulse, it does not fabricate one: the
        // "simulate live pulse" slider that used to sit here drove the zones from a demo value
        // nobody measured, so callers set a real reading with setCurrentBpm instead.
        M3Card hrCard = new M3Card(CardVariant.OUTLINED);
        VBox hrBox = new VBox(8, heartRateZones);
        hrCard.setContent(hrBox);

        getChildren().addAll(exerciseTitle, upperRow, hrCard);
    }

    /** Returns the kinetic rep counter panel. */
    public M3RepCounter getRepCounter() {
        return repCounter;
    }

    /** Returns the HIIT / Tabata interval timer panel. */
    public M3IntervalTimer getIntervalTimer() {
        return intervalTimer;
    }

    /** Returns the cardiac zone visualizer panel. */
    public M3HeartRateZones getHeartRateZones() {
        return heartRateZones;
    }

    /**
     * Sets the exercise heading, upper-cased for the HUD style.
     *
     * @param name exercise name; {@code null} resets it to empty
     */
    public void setExerciseName(String name) {
        exerciseTitle.setText(name == null ? "" : name.toUpperCase());
    }
}
