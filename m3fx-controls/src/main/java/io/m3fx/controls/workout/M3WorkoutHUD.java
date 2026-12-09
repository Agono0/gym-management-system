package io.m3fx.controls.workout;

import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.card.M3Card;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;

@SuppressWarnings("this-escape")
public class M3WorkoutHUD extends VBox {

    private final M3RepCounter repCounter = new M3RepCounter(12, 4);
    private final M3IntervalTimer intervalTimer = new M3IntervalTimer(45, 15, 8);
    private final M3HeartRateZones heartRateZones = new M3HeartRateZones(190);

    private final Label exerciseTitle = new Label();

    public M3WorkoutHUD() {
        getStyleClass().add("m3-workout-hud");
        setSpacing(20);
        setPadding(new Insets(16));

        exerciseTitle.getStyleClass().addAll("title-medium-emphasized", "m3-workout-hud-title");
        exerciseTitle.setWrapText(true);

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

        FlowPane upperRow = new FlowPane(18, 18, repCard, timerCard);
        upperRow.setAlignment(Pos.CENTER);
        upperRow.setMinWidth(0);
        repCard.maxWidthProperty().bind(upperRow.widthProperty());
        timerCard.maxWidthProperty().bind(upperRow.widthProperty());

        M3Card hrCard = new M3Card(CardVariant.OUTLINED);
        VBox hrBox = new VBox(8, heartRateZones);
        hrCard.setContent(hrBox);

        getChildren().addAll(exerciseTitle, upperRow, hrCard);
    }

    public M3RepCounter getRepCounter() {
        return repCounter;
    }

    public M3IntervalTimer getIntervalTimer() {
        return intervalTimer;
    }

    public M3HeartRateZones getHeartRateZones() {
        return heartRateZones;
    }

    public void setExerciseName(String name) {
        exerciseTitle.setText(name == null ? "" : name.toUpperCase());
    }
}
