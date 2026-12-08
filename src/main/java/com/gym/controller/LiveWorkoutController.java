package com.gym.controller;

import com.gym.dao.CustomerDao;
import com.gym.dao.SessionDao;
import com.gym.model.Customer;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.UiKit;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.chart.M3SplineChart;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.workout.M3IntervalTimer;
import io.m3fx.controls.workout.M3RepCounter;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Controller for Live Workout HUD &amp; Kinetic Cockpit screen.
 * Strictly conforms to Section 7 of docs/ui/workouts/LIVE_WORKOUT_HUD_UI.md and docs/UML.md.
 * All animation runs on the FX application thread via javafx.animation.Timeline.
 *
 * <p>Data contract (DECISIONS.md 77/78, task C4): the HUD runs a real CONFIRMED session —
 * handed off from the schedule ({@link #startSession}) or picked automatically (the first
 * CONFIRMED session dated today or later). COMPLETE SESSION transitions the session to
 * COMPLETED through {@code SessionDao.update} (rule 18); ABORT cancels it with a recorded
 * reason (rule 18 transition, rule-10 notice copy mirrored from the CLI).
 *
 * <p>What the screen measures: the session record, the athlete's name and the elapsed clock.
 * What it does not: no sensor feeds velocity, heart rate, cadence, set count or target load,
 * so those fields keep the dash their bundle entry declares and the cardiac strip is not on
 * the screen at all. The clocks start with a session and stop without one, so an empty HUD
 * cannot read as a workout in progress.
 *
 * <p>The node tree is declared in {@code live-workout-hud.fxml} and loaded by
 * {@link FxmlSupport}, which injects every field below; the screen keeps no node it cannot
 * also see in Scene Builder.
 */
public class LiveWorkoutController implements ScreenController {

    /** The dash a field shows while nothing has measured it. */
    private static final String NO_VALUE = "—";

    /** The elapsed clock's zero reading (the same text the markup declares). */
    private static final String ELAPSED_ZERO = "00:00:00";

    // ---- View fields (injected from live-workout-hud.fxml) ----
    @FXML private StackPane viewRoot;
    /** The content region: the telemetry cockpit, or the empty/error state that replaces it. */
    @FXML private StackPane contentHost;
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

    /** FX-thread ticker driving the elapsed session clock; created stopped, run by the session. */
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
    private final List<Node> metaHeaderNodes = new ArrayList<>();
    /** Canonical content of the action dock — the swap source of truth (never drained). */
    private final List<Node> actionDockNodes = new ArrayList<>();
    /** The meta header's grow spacer (re-constrained on the expanded swap). */
    @FXML private Region metaSpacer;
    /** The action dock's grow spacer (re-constrained on the expanded swap). */
    @FXML private Region dockSpacer;
    /** Current window width class driving the HUD swaps. */
    private WindowSizeClass hudWidthClass = WindowSizeClass.EXPANDED;

    /**
     * Builds the Live Workout HUD and starts the first real load. Same ordering semantics the
     * FXMLLoader used to provide: the node tree exists and every field is assigned before the
     * former {@code initialize()} work runs.
     */
    public LiveWorkoutController() {
        viewRoot = FxmlSupport.load(this, "live-workout-hud");
        applyViewIds();
        wireView();
        initSessionClock();
        // Nothing is loaded yet: the clocks stay stopped and the session actions stay off, so
        // the screen cannot read as a workout in progress before the first read lands.
        stopInstruments();
        installFeedbackLayer(viewRoot);
        loadDefaultSession();
    }

    /**
     * Keeps the JavaFX ids the rest of the app looks up on the nodes the markup declares. The
     * no-reading state itself lives in the markup and the bundle, so nothing here states a
     * value.
     */
    private void applyViewIds() {
        // fx:id parity: every node the markup used to tag with fx:id keeps its JavaFX id, so
        // CSS #id selectors, Node.lookup("#..."), the cross-screen rail navigation
        // (findById("navCustomers") and friends) and the interaction tests keep working unchanged.
        athleteNameLabel.setId("athleteNameLabel");
        exerciseTitleLabel.setId("exerciseTitleLabel");
        setTrackerLabel.setId("setTrackerLabel");
        targetLoadLabel.setId("targetLoadLabel");
        elapsedSessionTimerLabel.setId("elapsedSessionTimerLabel");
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
     * Wires behavior onto the nodes loaded from {@code live-workout-hud.fxml}: every button
     * handler, the compact counterparts of the grid, header and dock, and the width-class
     * reflow listener.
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
            showMetaHeader(metaHeaderFlow);
            if (compactColumns.getChildren().isEmpty()) {
                compactColumns.getChildren().setAll(leftColumnBox, centerColumnBox, rightColumnBox);
            }
            showInContent(compactColumns);
            actionDockFlow.getChildren().setAll(actionDockNodes);
            shell.setBottom(actionDockFlow);
            return;
        }
        metaHeader.getChildren().setAll(metaHeaderNodes);
        HBox.setHgrow(metaSpacer, Priority.ALWAYS);
        showMetaHeader(metaHeader);
        if (bentoGrid.getChildren().isEmpty()) {
            bentoGrid.add(leftColumnBox, 0, 0);
            bentoGrid.add(centerColumnBox, 1, 0);
            bentoGrid.add(rightColumnBox, 2, 0);
        }
        showInContent(bentoGrid);
        actionDock.getChildren().setAll(actionDockNodes);
        HBox.setHgrow(dockSpacer, Priority.ALWAYS);
        shell.setBottom(actionDock);
    }

    /**
     * Swaps the meta header for its compact counterpart inside the top container, which holds
     * that header and nothing else.
     */
    private void showMetaHeader(Node header) {
        VBox top = (VBox) ((BorderPane) viewRoot.getChildren().get(0)).getTop();
        int index = top.getChildren().indexOf(metaHeader);
        if (index < 0) {
            index = top.getChildren().indexOf(metaHeaderFlow);
        }
        top.getChildren().set(index < 0 ? 0 : index, header);
    }

    /**
     * Puts a cockpit layout in the content region — but only while the cockpit owns it: an
     * empty or error state keeps the region until a session loads ({@link #showCockpit}).
     */
    private void showInContent(Node layout) {
        Node shown = contentHost.getChildren().isEmpty() ? null : contentHost.getChildren().get(0);
        if (shown == bentoGrid || shown == compactColumns) {
            contentHost.getChildren().setAll(layout);
        }
    }

    /** Puts the telemetry cockpit back after an empty or error state pane. */
    private void showCockpit() {
        if (!contentHost.getChildren().contains(bentoGrid)
                && !contentHost.getChildren().contains(compactColumns)) {
            contentHost.getChildren().setAll(bentoGrid);
        }
        applyHudLayout();
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }

    /**
     * Creates the elapsed-session ticker. It starts stopped: a session starts the clocks
     * ({@link #startInstruments()}), so the screen never counts time for a session that is
     * not there.
     */
    private void initSessionClock() {
        sessionClock = new Timeline(new KeyFrame(Duration.seconds(1), e -> tickSessionClock()));
        sessionClock.setCycleCount(Animation.INDEFINITE);
        // Pause the clock while the HUD is not on screen (screen swap) so no pulse is wasted.
        elapsedSessionTimerLabel.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null && sessionIsLive()) {
                sessionClock.play();
            } else {
                sessionClock.pause();
            }
        });
    }

    /** Whether a session is loaded and has not reached a terminal status. */
    private boolean sessionIsLive() {
        return activeSession != null && !sessionFinished;
    }

    /** Starts the clocks and the session actions for a loaded session, from zero. */
    private void startInstruments() {
        elapsedSeconds = 0;
        elapsedSessionTimerLabel.setText(ELAPSED_ZERO);
        repCounterDisplay.reset();
        startRestWindow();
        sessionClock.play();
        setSessionActionsDisabled(false);
    }

    /**
     * Restarts the rest countdown on the window the markup configures
     * ({@code restSeconds="180"}). The card is a rest timer, so it counts that window rather
     * than the widget's own 45s work default.
     */
    private void startRestWindow() {
        resetRestWindow();
        intervalCountdownTimer.start();
    }

    /** Puts the rest dial back on the configured window, stopped. */
    private void resetRestWindow() {
        intervalCountdownTimer.reset();
        intervalCountdownTimer.setState(M3IntervalTimer.IntervalState.REST);
        intervalCountdownTimer.setSecondsRemaining(intervalCountdownTimer.getRestSeconds());
    }

    /** Stops the clocks and takes the session actions off the screen; keeps the elapsed reading. */
    private void stopInstruments() {
        sessionClock.stop();
        resetRestWindow();
        setSessionActionsDisabled(true);
    }

    /** One switch for the actions that only mean something while a session runs. */
    private void setSessionActionsDisabled(boolean disabled) {
        completeSetButton.setDisable(disabled);
        abortButton.setDisable(disabled);
        pauseButton.setDisable(disabled);
        recalibrateButton.setDisable(disabled);
        skipRestButton.setDisable(disabled);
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
        startRestWindow();
        timerStateLabel.setText(I18n.tr("hud.rest.restarted"));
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
     * {@code SessionDao} and the HUD labels re-apply from it.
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
     * Standalone entry (no schedule handoff): runs the earliest CONFIRMED session dated today
     * or later, or drops to the honest empty state when none is booked. The load runs through
     * {@link Data#loadAsync} so the content region shows the app's own loading, empty and
     * error states instead of a cockpit of dashes that reads as a session in progress.
     */
    public void loadDefaultSession() {
        Data.loadAsync(contentHost,
                () -> {
                    List<Session> sessions = new SessionDao().findAll();
                    LocalDate today = LocalDate.now();
                    Session first = null;
                    LocalDate firstDate = null;
                    for (Session session : sessions) {
                        if (session.getStatus() != SessionStatus.CONFIRMED
                                || session.getDate() == null) {
                            continue;
                        }
                        LocalDate date = parseDate(session.getDate());
                        if (date == null || date.isBefore(today)) {
                            continue;
                        }
                        if (first == null || date.isBefore(firstDate) || isEarlierSameDay(
                                first, firstDate, session, date)) {
                            first = session;
                            firstDate = date;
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
                        showNoSession();
                        return;
                    }
                    activeSession = first;
                    applySessionLabels(first, athlete);
                },
                this::showLoadFailure);
    }

    /** Two CONFIRMED sessions on the same day: the earlier start time is the one to run. */
    private static boolean isEarlierSameDay(Session current, LocalDate currentDate,
                                           Session candidate, LocalDate candidateDate) {
        return current != null && currentDate != null && currentDate.equals(candidateDate)
                && candidate.getStartTime() != null
                && (current.getStartTime() == null
                        || candidate.getStartTime().compareTo(current.getStartTime()) < 0);
    }

    /** Parses a session date ({@code yyyy-MM-dd}), or null when the row holds something else. */
    private static LocalDate parseDate(String value) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException malformed) {
            return null;
        }
    }

    /**
     * Honest empty state: nothing to run, so the clocks stay stopped, the session actions are
     * off, the fields keep their dashes, and the content region says why in the app's own
     * empty-state pane with a way to the schedule screen.
     */
    private void showNoSession() {
        activeSession = null;
        sessionFinished = false;
        stopInstruments();
        clearSessionLabels();
        contentHost.getChildren().setAll(UiKit.emptyState(
                I18n.tr("hud.status.noneBooked"),
                I18n.tr("hud.empty.openSchedule"),
                this::openSchedule));
    }

    /**
     * Honest failure state: the app's error pane with a retry, instead of a raw exception
     * message in the dock label and nothing to do about it.
     */
    private void showLoadFailure(Exception error) {
        activeSession = null;
        sessionFinished = false;
        stopInstruments();
        clearSessionLabels();
        String cause = error.getMessage() == null || error.getMessage().isBlank()
                ? error.getClass().getSimpleName() : error.getMessage();
        contentHost.getChildren().setAll(UiKit.errorState(cause, this::loadDefaultSession));
    }

    /** Puts the session fields back to the dash state. */
    private void clearSessionLabels() {
        athleteNameLabel.setText(I18n.tr("hud.meta.noSession"));
        exerciseTitleLabel.setText(NO_VALUE);
        setTrackerLabel.setText(NO_VALUE);
        targetLoadLabel.setText(I18n.tr("unit.kg.empty"));
        sessionStatusLabel.setText(I18n.tr("hud.status.idle"));
    }

    /**
     * Opens the schedule screen through the shell's own pinned rail button (same pathway as
     * clicking the rail). Outside the shell — standalone previews and tests — it answers with
     * a snackbar instead of pretending to navigate.
     */
    private void openSchedule() {
        Node railButton = viewRoot.getScene() == null
                ? null : UiKit.findById(viewRoot.getScene().getRoot(), "navSchedule");
        if (railButton instanceof ButtonBase button && !button.isDisabled()) {
            button.fire();
            return;
        }
        notice(I18n.tr("hud.snackbar.noneFound"));
    }

    /** Applies a loaded session to the HUD labels and starts the in-cockpit instruments. */
    private void applySessionLabels(Session session, String athleteName) {
        athleteNameLabel.setText(athleteName == null || athleteName.isBlank()
                ? I18n.tr("hud.member.fallback", session.getCustomerId()) : athleteName);
        exerciseTitleLabel.setText(session.getSessionNotes() == null
                || session.getSessionNotes().isBlank()
                ? I18n.tr("hud.exercise.fallback", session.getId()) : session.getSessionNotes());
        // The session record carries a price, not a working weight, so the target load is the
        // app's empty-weight copy rather than a number nobody set.
        targetLoadLabel.setText(I18n.tr("unit.kg.empty"));
        // Nothing records sets either: the set tracker keeps its dash until something does.
        setTrackerLabel.setText(NO_VALUE);
        sessionStatusLabel.setText(I18n.tr("hud.status.session", session.getId(),
                session.getDate(), session.getStartTime(), statusLabel(session.getStatus())));
        sessionFinished = false;
        startInstruments();
        showCockpit();
    }

    /** Terminal state: stops the clocks and takes the session actions off the screen. */
    private void endSessionLocally(String message) {
        sessionFinished = true;
        stopInstruments();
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
