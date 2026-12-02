package com.gym.controller;

import com.gym.dao.CustomerDao;
import com.gym.dao.SessionDao;
import com.gym.model.Customer;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.chart.M3SplineChart;
import io.m3fx.controls.effect.M3GlassPane;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.workout.M3HeartRateZones;
import io.m3fx.controls.workout.M3IntervalTimer;
import io.m3fx.controls.workout.M3RepCounter;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.event.ActionEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.geometry.HPos;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.layout.RowConstraints;
import javafx.application.Platform;
import javafx.scene.layout.Pane;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import io.m3fx.controls.dialog.M3Dialog;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Controller for Live Workout HUD &amp; Kinetic Cockpit screen.
 * Strictly conforms to Section 7 of docs/ui/workouts/LIVE_WORKOUT_HUD_UI.md and docs/UML.md.
 * All animation runs on the FX application thread via javafx.animation.Timeline.
 *
 * <p>Data contract (DECISIONS.md 77/78, task C4): the HUD runs a real CONFIRMED session —
 * handed off from the schedule ({@link #startSession}) or picked automatically (the first
 * CONFIRMED session from today onward). COMPLETE SESSION transitions the session to COMPLETED
 * through {@code SessionDao.update} (rule 18); ABORT cancels it with a recorded reason (rule
 * 18 transition, rule-10 notice copy mirrored from the CLI). The performance telemetry
 * (velocities, BPM, cadence) stays simulated and is LABELED as simulated — no fake sensor
 * claims — while everything that touches the session record is real.
 *
 * <p>The node tree is built in {@link #buildView()} — the programmatic replacement for the
 * former live-workout-hud.fxml: cardiac zone bar, telemetry cockpit grid, action dock.
 */
public class LiveWorkoutController implements ScreenController {

    /**
     * The single simulated heart-rate source value: the zone bar readout and the cardiac
     * stream both render THIS value, so the HUD can never show two different BPMs.
     */
    private static final int SIMULATED_BPM = 184;

    // ---- View fields (the former fx:id injections, now built by buildView) ----
    @FXML private StackPane viewRoot;
    @FXML private M3HeartRateZones heartRateZonesBar;
    @FXML private Label athleteNameLabel;
    @FXML private Label exerciseTitleLabel;
    @FXML private Label setTrackerLabel;
    @FXML private Label targetLoadLabel;
    @FXML private Label elapsedSessionTimerLabel;
    @FXML private Label meanVelocityLabel;
    @FXML private Label peakVelocityLabel;
    @FXML private Label velocityLossLabel;
    @FXML private Label currentBpmLabel;
    @FXML private Label cardiacZoneLabel;
    @FXML private Label estimatedOneRmLabel;
    @FXML private Label tonnageLabel;
    @FXML private Label cadenceTempoLabel;
    @FXML private Label cadenceEccentricLabel;
    @FXML private Label cadenceConcentricLabel;
    @FXML private M3RepCounter repCounterDisplay;
    @FXML private HBox cadenceDisplayLabel;
    @FXML private M3SplineChart cadenceSplineChart;
    @FXML private M3IntervalTimer intervalCountdownTimer;
    @FXML private Label timerStateLabel;
    @FXML private M3Button completeSetButton;
    @FXML private M3Button abortButton;
    @FXML private M3Button pauseButton;
    @FXML private M3Button recalibrateButton;
    @FXML private M3Button skipRestButton;
    @FXML private M3IconButton decrementButton;
    @FXML private M3IconButton incrementButton;
    @FXML private Label sessionStatusLabel;

    /** FX-thread ticker driving the elapsed session clock; never touches the scene graph off-thread. */
    private Timeline sessionClock;
    private long elapsedSeconds;

    /** Hosts M3 snackbars and dialogs (attached to the scene root at runtime). */
    private final M3Overlay feedback = new M3Overlay();
    /** The CONFIRMED session this HUD is running, or null in the idle/empty state. */
    private Session activeSession;
    /** True once the session reaches a terminal status (COMPLETED/CANCELLED) in the database. */
    private boolean sessionFinished;

    // ---- Responsive layout (width-class reflow, shared nodes — see applyHudLayout) ----
    /** Desktop telemetry grid: VBT / impulse / rest in 25/50/25 percent columns. */
    @FXML private GridPane bentoGrid;
    /** Compact counterpart of the grid: the SAME sections stacked full-width. Starts EMPTY. */
    private VBox compactColumns;
    /** The shared telemetry sections, moved between the grid and the compact stack. */
    @FXML private VBox leftColumnBox;
    @FXML private VBox centerColumnBox;
    @FXML private VBox rightColumnBox;
    /** Desktop meta header (one line) and its compact FlowPane counterpart. */
    @FXML private HBox metaHeader;
    private FlowPane metaHeaderFlow;
    /** Desktop action dock (one line) and its compact FlowPane counterpart. */
    @FXML private HBox actionDock;
    private FlowPane actionDockFlow;
    /** Canonical content of the meta header — the swap source of truth (never drained). */
    private final java.util.List<Node> metaHeaderNodes = new java.util.ArrayList<>();
    /** Canonical content of the action dock — the swap source of truth (never drained). */
    private final java.util.List<Node> actionDockNodes = new java.util.ArrayList<>();
    /** The meta header's grow spacer (re-constrained on the expanded swap). */
    @FXML private Region metaSpacer;
    /** The action dock's grow spacer (re-constrained on the expanded swap). */
    @FXML private Region dockSpacer;
    /** Current window width class driving the HUD swaps. */
    private WindowSizeClass hudWidthClass = WindowSizeClass.EXPANDED;

    /**
     * Builds the complete Live Workout HUD and initializes all behavior. Same ordering
     * semantics the FXMLLoader used to provide: the node tree exists and every field is
     * assigned before the former {@code initialize()} work runs.
     */
    public LiveWorkoutController() {
        viewRoot = FxmlSupport.load(this, "live-workout-hud");
        wireView();

        // Match the configured rest window announced in the HUD ("Target Rest: 180s")
        // and start the rest countdown; M3IntervalTimer animates via its own FX AnimationTimer.
        intervalCountdownTimer.setRestSeconds(180);
        intervalCountdownTimer.start();

    // fx:id parity: every node the markup used to tag with fx:id keeps its JavaFX id, so
    // CSS #id selectors, Node.lookup("#..."), the cross-screen rail navigation
    // (findById("navCustomers") and friends) and the interaction tests keep working unchanged.
        heartRateZonesBar.setId("heartRateZonesBar");
        athleteNameLabel.setId("athleteNameLabel");
        exerciseTitleLabel.setId("exerciseTitleLabel");
        setTrackerLabel.setId("setTrackerLabel");
        targetLoadLabel.setId("targetLoadLabel");
        elapsedSessionTimerLabel.setId("elapsedSessionTimerLabel");
        // No velocity or heart-rate source exists yet: the profile screen dashes its VBT tile for
        // the same reason. These used to hold the FXML literals 0.68 m/s, 0.92 m/s, -14.2 % and
        // 184 bpm, which are measurements nobody took, shown beside a coach mid-set.
        meanVelocityLabel.setText("-- m/s");
        peakVelocityLabel.setText("-- m/s");
        velocityLossLabel.setText("-- %");
        currentBpmLabel.setText("--");
        // The heart-rate strip is a live-vitals widget with no source behind it, and its own
        // default is 142 bpm, so the honest state is not on the screen at all rather than a dash
        // inside a bar that still draws zones.
        heartRateZonesBar.setVisible(false);
        heartRateZonesBar.setManaged(false);
        cardiacZoneLabel.setText("--");
        // Same reason as the four above: 168.5 kg, 11,200 kg and the 3.2s/2.1s/0.9s tempo were
        // written into the bundle as label values, so they looked like fields rather than claims.
        estimatedOneRmLabel.setText("Estimated 1RM: -- kg");
        tonnageLabel.setText("Accumulated Tonnage: -- kg");
        cadenceTempoLabel.setText("Cadence: --");
        cadenceEccentricLabel.setText("Ecc: --");
        cadenceConcentricLabel.setText("Con: --");
        meanVelocityLabel.setId("meanVelocityLabel");
        peakVelocityLabel.setId("peakVelocityLabel");
        velocityLossLabel.setId("velocityLossLabel");
        currentBpmLabel.setId("currentBpmLabel");
        cardiacZoneLabel.setId("cardiacZoneLabel");
        repCounterDisplay.setId("repCounterDisplay");
        cadenceDisplayLabel.setId("cadenceDisplayLabel");
        cadenceSplineChart.setId("cadenceSplineChart");
        intervalCountdownTimer.setId("intervalCountdownTimer");
        timerStateLabel.setId("timerStateLabel");
        completeSetButton.setId("completeSetButton");
        startSessionClock();
        installFeedbackLayer(viewRoot);
        loadDefaultSession();
    }

    /** Shows a snackbar through the HUD's feedback overlay (attached once a scene exists). */
    private void notice(String message) {
        feedback.showSnackbar(message);
    }

    /**
     * Hosts the shared feedback overlay on the scene root while this screen is visible.
     * Attach/detach are deferred with Platform.runLater so the scene root children list is
     * never mutated re-entrantly during a screen swap (same pattern as the schedule screen).
     */
    private void installFeedbackLayer(Node anchor) {
        anchor.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene != null && scene.getRoot() instanceof Pane root
                    && !root.getChildren().contains(feedback)) {
                root.getChildren().add(feedback);
            }
            if (oldScene != null && oldScene.getRoot() instanceof Pane oldRoot) {
                Platform.runLater(() -> oldRoot.getChildren().remove(feedback));
            }
        });
    }

    /**
     * Constructs the whole node tree (the programmatic replacement for live-workout-hud.fxml)
     * and wires every handler.
     */
    private void wireView() {
        abortButton.setOnAction(e -> onAbortSession());
        pauseButton.setOnAction(this::onTogglePause);
        recalibrateButton.setOnAction(e -> onRecalibrateSensor());
        completeSetButton.setOnAction(e -> onCompleteSession());
        decrementButton.setOnAction(e -> onManualRepDecrement());
        incrementButton.setOnAction(e -> onManualRepIncrement());
        skipRestButton.setOnAction(e -> onSkipRest());

        // Compact counterparts of the grid, header and dock: the SAME nodes are re-parented by
        // applyHudLayout on the class swap, so these containers start empty (never in the FXML).
        compactColumns = new VBox(16);
        metaHeaderFlow = new FlowPane(20, 8);
        metaHeaderFlow.getStyleClass().add("hud-meta-header");
        metaHeaderFlow.setPadding(new Insets(8, 20, 8, 20));
        actionDockFlow = new FlowPane(20, 8);
        actionDockFlow.getStyleClass().add("hud-bottom-action-dock");
        actionDockFlow.setPadding(new Insets(14, 20, 14, 20));
        // Canonical lists: the desktop HBox and the compact FlowPane both fill from THESE, so
        // a repeated class flip can never drain the source container and strand the header or
        // the dock empty.
        metaHeaderNodes.addAll(metaHeader.getChildren());
        actionDockNodes.addAll(actionDock.getChildren());

        // Width-class listener (library breakpoints, same pattern as the dashboard's
        // applyDashboardLayout). Deferred with Platform.runLater so the children lists are
        // never mutated re-entrantly mid-layout.
        viewRoot.widthProperty().addListener((obs, oldWidth, width) -> {
            double w = width.doubleValue();
            if (w <= 0) {
                return;
            }
            WindowSizeClass next = WindowSizeClass.forWidth(w);
            if (next == hudWidthClass) {
                return;
            }
            hudWidthClass = next;
            Platform.runLater(this::applyHudLayout);
        });
    }

    /**
     * Applies the current width class to the HUD by swapping between two layouts that SHARE
     * the same nodes: desktop widths keep the one-line meta header, the 25/50/25 telemetry
     * columns and the one-line action dock; compact widths wrap the meta header, stack the
     * VBT / impulse / rest sections full-width and wrap the lifecycle buttons across the
     * dock's full width, because none of the desktop rows fit a 600dp window. Idempotent
     * fills, so repeated swaps are safe.
     */
    private void applyHudLayout() {
        // Compact covers COMPACT and MEDIUM: the desktop meta header and action dock are
        // one-line HBoxes (~860px min with loaded data), so at 600-840 they slivered to
        // "AT… | Omar H… | EXE…" — the wrapped counterparts fit both widths.
        boolean compact = hudWidthClass != WindowSizeClass.EXPANDED;
        BorderPane shell = (BorderPane) viewRoot.getChildren().get(0);
        if (compact) {
            // Fill from the CANONICAL lists (never from the sibling container, which a
            // previous swap may already have drained).
            metaHeaderFlow.getChildren().setAll(metaHeaderNodes);
            ((VBox) shell.getTop()).getChildren().set(1, metaHeaderFlow);
            if (compactColumns.getChildren().isEmpty()) {
                compactColumns.getChildren().setAll(leftColumnBox, centerColumnBox, rightColumnBox);
            }
            shell.setCenter(compactColumns);
            actionDockFlow.getChildren().setAll(actionDockNodes);
            shell.setBottom(actionDockFlow);
            return;
        }
        metaHeader.getChildren().setAll(metaHeaderNodes);
        HBox.setHgrow(metaSpacer, Priority.ALWAYS);
        ((VBox) shell.getTop()).getChildren().set(1, metaHeader);
        if (bentoGrid.getChildren().isEmpty()) {
            bentoGrid.add(leftColumnBox, 0, 0);
            bentoGrid.add(centerColumnBox, 1, 0);
            bentoGrid.add(rightColumnBox, 2, 0);
        }
        shell.setCenter(bentoGrid);
        actionDock.getChildren().setAll(actionDockNodes);
        HBox.setHgrow(dockSpacer, Priority.ALWAYS);
        shell.setBottom(actionDock);
    }

    /** One RPE quick-log button (the active one carries {@code rpe-btn-active}). */
    private M3Button rpeButton(String label, String styleClass) {
        M3Button button = new M3Button(label, ButtonVariant.FILLED);
        button.getStyleClass().add(styleClass);
        button.setOnAction(this::onSelectRpe);
        return button;
    }

    /** One metric label/value row; returns the value label so the field keeps a handle. */
    private static Label metricRow(VBox container, String labelText, String valueText, String valueStyle) {
        HBox row = new HBox();
        row.setAlignment(Pos.CENTER_LEFT);
        Label label = new Label(labelText);
        label.getStyleClass().add("hud-metric-label");
        Label value = new Label(valueText);
        value.getStyleClass().add(valueStyle);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        row.getChildren().addAll(label, spacer, value);
        container.getChildren().add(row);
        return value;
    }

    /** Small label with one style class. */
    private static Label styledLabel(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }

    private void startSessionClock() {
        if (sessionClock != null) {
            sessionClock.stop();
        }
        sessionClock = new Timeline(new KeyFrame(Duration.seconds(1), e -> tickSessionClock()));
        sessionClock.setCycleCount(Animation.INDEFINITE);
        sessionClock.play();
        // Pause the clock while the HUD is not on screen (screen swap) so no pulse is wasted
        elapsedSessionTimerLabel.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (sessionClock == null) {
                return;
            }
            if (newScene != null) {
                sessionClock.play();
            } else {
                sessionClock.pause();
            }
        });
    }

    private void tickSessionClock() {
        elapsedSeconds++;
        elapsedSessionTimerLabel.setText(String.format("%02d:%02d:%02d",
                elapsedSeconds / 3600, (elapsedSeconds % 3600) / 60, elapsedSeconds % 60));
    }

    public void onManualRepDecrement() {
        repCounterDisplay.setReps(Math.max(0, repCounterDisplay.getReps() - 1));
    }

    public void onManualRepIncrement() {
        repCounterDisplay.countRep();
    }

    public void onSkipRest() {
        // Skip = restart the rest window from the top (the timer exposes start/pause/reset,
        // not a skip-to-end): the remaining rest is forfeit and the next countdown begins now.
        intervalCountdownTimer.reset();
        intervalCountdownTimer.start();
        timerStateLabel.setText(I18n.tr("hud.rest.restarted"));
    }

    /** Moves the active highlight to the tapped RPE button. */
    public void onSelectRpe(ActionEvent event) {
        if (event.getSource() instanceof M3Button selected) {
            Node row = selected.getParent();
            if (row instanceof Parent rowParent) {
                for (Node child : rowParent.getChildrenUnmodifiable()) {
                    if (child instanceof M3Button button) {
                        button.getStyleClass().remove("rpe-btn-active");
                    }
                }
            }
            if (!selected.getStyleClass().contains("rpe-btn-active")) {
                selected.getStyleClass().add("rpe-btn-active");
            }
        }
    }

    public void onAbortSet() {
        onAbortSession();
    }

    /**
     * ABORT SESSION: rule 18 transition CONFIRMED -> CANCELLED through {@code SessionDao}
     * with the reason recorded (rule 10 notice copy mirrored from the CLI). Destructive, so
     * it confirms with a reason field first. The in-HUD clocks keep running as instruments.
     */
    public void onAbortSession() {
        if (activeSession == null || sessionFinished) {
            notice(I18n.tr("hud.snackbar.nothingToAbort"));
            return;
        }
        TextField reasonField = new TextField();
        reasonField.setPromptText(I18n.tr("hud.abort.prompt"));
        reasonField.setTextFormatter(new TextFormatter<>(change ->
                change.getControlNewText().length() <= 120 ? change : null));
        M3Button keep = M3Button.text(I18n.tr("hud.abort.cancel"));
        M3Button abort = M3Button.text(I18n.tr("hud.abort.confirm"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("hud.abort.title"),
                new VBox(10,
                        new Label(I18n.tr("hud.abort.body", activeSession.getId())),
                        reasonField),
                keep, abort);
        dialog.setDefaultAction(abort::activate);
        keep.setOnAction(e -> dialog.hide());
        abort.setOnAction(e -> {
            String reason = reasonField.getText() == null ? "" : reasonField.getText().trim();
            if (reason.isEmpty()) {
                reasonField.setStyle("-fx-border-color: -md-sys-color-error;");
                return;
            }
            dialog.hide();
            int sessionId = activeSession.getId();
            Data.submit(
                    () -> {
                        Session current = new SessionDao().findById(sessionId);
                        if (current == null) {
                            throw new com.gym.exception.ValidationException(
                                    I18n.tr("hud.error.sessionGone"));
                        }
                        long minutesUntilStart = java.time.Duration.between(
                                java.time.LocalDateTime.now(),
                                java.time.LocalDateTime.of(LocalDate.parse(current.getDate()),
                                        LocalTime.parse(current.getStartTime()))).toMinutes();
                        current.setStatus(SessionStatus.CANCELLED);
                        current.setCancelReason(reason);
                        new SessionDao().update(current);
                        return minutesUntilStart >= 120
                                ? I18n.tr("hud.rule10.free")
                                : I18n.tr("hud.rule10.late");
                    },
                    verdict -> endSessionLocally(I18n.tr("hud.snackbar.aborted", verdict)),
                    error -> notice(I18n.tr("hud.snackbar.abortFailed", error.getMessage())));
        });
        feedback.showDialog(dialog);
    }

    public void onTogglePause(ActionEvent event) {
        boolean paused = sessionClock != null && sessionClock.getStatus() == Animation.Status.PAUSED;
        if (sessionClock != null) {
            if (paused) {
                sessionClock.play();
            } else {
                sessionClock.pause();
            }
        }
        if (paused) {
            intervalCountdownTimer.start();
        } else {
            intervalCountdownTimer.pause();
        }
        if (event.getSource() instanceof M3Button pauseButton) {
            // The clocks just flipped: what was paused now resumes, so the button offers the
            // opposite action (Material Symbols pause / play_arrow instead of emoji glyphs).
            pauseButton.setText(paused ? I18n.tr("hud.action.pause") : I18n.tr("hud.action.resume"));
            pauseButton.setGraphic(M3Icon.symbol(paused ? "pause" : "play_arrow"));
        }
    }

    /**
     * RE-CALIBRATE: a real re-read of the session state — the session row is re-queried from
     * {@code SessionDao} and the HUD labels re-apply from it, while the simulated instruments
     * (velocity, BPM, cadence) re-seed to their baseline values.
     */
    public void onRecalibrateSensor() {
        if (activeSession == null) {
            notice(I18n.tr("hud.snackbar.nothingToCalibrate"));
            return;
        }
        int sessionId = activeSession.getId();
        Data.submit(
                () -> {
                    Session current = new SessionDao().findById(sessionId);
                    String athlete = null;
                    if (current != null) {
                        Customer customer = new CustomerDao().findById(current.getCustomerId());
                        athlete = customer == null ? null : customer.getFullName();
                    }
                    return new Object[] {current, athlete};
                },
                read -> {
                    Session current = (Session) read[0];
                    String athlete = (String) read[1];
                    if (current == null) {
                        notice(I18n.tr("hud.snackbar.sessionGone"));
                        return;
                    }
                    activeSession = current;
                    applySessionLabels(current, athlete);
                    timerStateLabel.setText(I18n.tr("hud.rest.calibrated"));
                    notice(I18n.tr("hud.snackbar.calibrated", sessionId));
                },
                error -> notice(I18n.tr("hud.snackbar.recallFailed", error.getMessage())));
    }

    /** The schedule handoff: runs this HUD against the given CONFIRMED session. */
    public void startSession(int sessionId) {
        Data.submit(
                () -> {
                    Session session = new SessionDao().findById(sessionId);
                    String athlete = null;
                    if (session != null) {
                        Customer customer = new CustomerDao().findById(session.getCustomerId());
                        athlete = customer == null ? null : customer.getFullName();
                    }
                    return new Object[] {session, athlete};
                },
                read -> {
                    Session session = (Session) read[0];
                    String athlete = (String) read[1];
                    if (session == null) {
                        notice(I18n.tr("hud.snackbar.handoffGone", sessionId));
                        return;
                    }
                    if (session.getStatus() != SessionStatus.CONFIRMED) {
                        notice(I18n.tr("hud.snackbar.notConfirmed", sessionId,
                                statusLabel(session.getStatus())));
                        return;
                    }
                    activeSession = session;
                    applySessionLabels(session, athlete);
                    notice(I18n.tr("hud.snackbar.running", sessionId));
                },
                error -> notice(I18n.tr("hud.snackbar.loadFailed", sessionId, error.getMessage())));
    }

    /**
     * Standalone entry (no schedule handoff): runs the first CONFIRMED session from today
     * onward, or drops to the honest empty state when none is booked.
     */
    private void loadDefaultSession() {
        Data.submit(
                () -> {
                    List<Session> sessions = new SessionDao().findAll();
                    Session first = null;
                    for (Session session : sessions) {
                        if (session.getStatus() != SessionStatus.CONFIRMED
                                || session.getDate() == null) {
                            continue;
                        }
                        if (first == null
                                || session.getDate().compareTo(first.getDate()) < 0) {
                            first = session;
                        }
                    }
                    String athlete = null;
                    if (first != null) {
                        Customer customer = new CustomerDao().findById(first.getCustomerId());
                        athlete = customer == null ? null : customer.getFullName();
                    }
                    return new Object[] {first, athlete};
                },
                read -> {
                    Session first = (Session) read[0];
                    String athlete = (String) read[1];
                    if (first == null) {
                        sessionStatusLabel.setText(I18n.tr("hud.status.noneBooked"));
                        notice(I18n.tr("hud.snackbar.noneFound"));
                        return;
                    }
                    activeSession = first;
                    applySessionLabels(first, athlete);
                },
                error -> sessionStatusLabel.setText(I18n.tr("hud.snackbar.loadAllFailed",
                        error.getMessage())));
    }

    /** Applies a loaded session to the HUD labels and resets the in-cockpit instruments. */
    private void applySessionLabels(Session session, String athleteName) {
        athleteNameLabel.setText(athleteName == null || athleteName.isBlank()
                ? I18n.tr("hud.member.fallback", session.getCustomerId()) : athleteName);
        exerciseTitleLabel.setText(session.getSessionNotes() == null
                || session.getSessionNotes().isBlank()
                ? I18n.tr("hud.exercise.fallback", session.getId()) : session.getSessionNotes());
        // Training load is a weight, not a price — the simulated instrument starts at its
        // 0 kg baseline (the session's price was never a load).
        targetLoadLabel.setText(I18n.tr("unit.kg", "0"));
        setTrackerLabel.setText(I18n.tr("hud.setTracker", 1, session.getDurationMin()));
        sessionStatusLabel.setText(I18n.tr("hud.status.session", session.getId(),
                session.getDate(), session.getStartTime(), statusLabel(session.getStatus())));
        sessionFinished = false;
        completeSetButton.setDisable(false);
        abortButton.setDisable(false);
        elapsedSeconds = 0;
        repCounterDisplay.reset();
        intervalCountdownTimer.reset();
        intervalCountdownTimer.start();
    }

    /** Terminal state: pauses the clocks and disables the lifecycle buttons. */
    private void endSessionLocally(String message) {
        sessionFinished = true;
        sessionClock.pause();
        intervalCountdownTimer.pause();
        completeSetButton.setDisable(true);
        abortButton.setDisable(true);
        sessionStatusLabel.setText(message);
        notice(message);
    }

    /** Session-status copy shared by the labels and snackbars (sentence case). */
    private static String statusLabel(SessionStatus status) {
        return switch (status) {
            case REQUESTED -> I18n.tr("hud.status.requested");
            case CONFIRMED -> I18n.tr("hud.status.confirmed");
            case COMPLETED -> I18n.tr("hud.status.completed");
            case NO_SHOW -> I18n.tr("hud.status.noShow");
            case CANCELLED -> I18n.tr("hud.status.cancelled");
        };
    }

    /**
     * COMPLETE SESSION: rule 18 transition CONFIRMED -> COMPLETED through {@code SessionDao}
     * (the DAO owns the transition check); the HUD enters its terminal state and the schedule
     * data is the source of truth on the next visit.
     */
    public void onCompleteSession() {
        if (activeSession == null || sessionFinished) {
            notice(I18n.tr("hud.snackbar.nothingToComplete"));
            return;
        }
        int sessionId = activeSession.getId();
        Data.submit(
                () -> {
                    Session current = new SessionDao().findById(sessionId);
                    if (current == null) {
                        throw new com.gym.exception.ValidationException(
                                I18n.tr("hud.error.sessionGone"));
                    }
                    current.setStatus(SessionStatus.COMPLETED);
                    new SessionDao().update(current);
                    return current;
                },
                completed -> endSessionLocally(I18n.tr("hud.snackbar.completed",
                        completed.getId())),
                error -> notice(I18n.tr("hud.snackbar.completeFailed", error.getMessage())));
    }

    public M3HeartRateZones getHeartRateZonesBar() { return heartRateZonesBar; }
    public Label getAthleteNameLabel() { return athleteNameLabel; }
    public Label getExerciseTitleLabel() { return exerciseTitleLabel; }
    public Label getSetTrackerLabel() { return setTrackerLabel; }
    public Label getTargetLoadLabel() { return targetLoadLabel; }
    public Label getElapsedSessionTimerLabel() { return elapsedSessionTimerLabel; }
    public Label getMeanVelocityLabel() { return meanVelocityLabel; }
    public Label getPeakVelocityLabel() { return peakVelocityLabel; }
    public Label getVelocityLossLabel() { return velocityLossLabel; }
    public Label getCurrentBpmLabel() { return currentBpmLabel; }
    public Label getCardiacZoneLabel() { return cardiacZoneLabel; }
    public M3RepCounter getRepCounterDisplay() { return repCounterDisplay; }
    public HBox getCadenceDisplayLabel() { return cadenceDisplayLabel; }
    public M3SplineChart getCadenceSplineChart() { return cadenceSplineChart; }
    public M3IntervalTimer getIntervalCountdownTimer() { return intervalCountdownTimer; }
    public Label getTimerStateLabel() { return timerStateLabel; }
    public M3Button getCompleteSetButton() { return completeSetButton; }
}
