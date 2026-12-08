package com.gym.controller;

import com.gym.dao.CustomerDao;
import com.gym.dao.SessionDao;
import com.gym.dao.TrainerAvailabilityDao;
import com.gym.dao.TrainerDao;
import com.gym.model.AvailabilityStatus;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.Trainer;
import com.gym.model.TrainerAvailability;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.UiKit;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.button.M3SplitButton;
import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chart.M3DonutChart;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.data.M3Timeline;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.core.theme.ColorRole;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.RowConstraints;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Controller for Master Schedule & Class Timetable screen.
 * Conforms to Section 7 of docs/ui/workouts/SCHEDULE_CALENDAR_UI.md and docs/UML.md.
 *
 * <p>Data contract (DECISIONS.md 77/78, task C4): the week agenda, the coach rail and the
 * booking flows run on real sessions — one {@link Data#loadAsync} snapshot per view
 * (`SessionDao` + `TrainerAvailabilityDao` + customers + coaches), real week navigation over
 * all 7 day columns, and every lifecycle action through {@code SessionDao} with the rules
 * owned by the DAO or mirrored verbatim from the CLI's {@code GymRulesHelper}: rule 1 booking
 * (inside-slot CONFIRMED, outside-slot REQUESTED, admin override, default 60 min), rule 10
 * cancel (>= 2h free, late cancels still CANCELLED with the reason recorded), rule 17 capacity
 * (CONFIRMED-only occupancy), rule 18 transitions.
 *
 * <p>The node tree is declared in {@code schedule.fxml} and loaded by {@link FxmlSupport}: week navigation bar, coach rail, agenda matrix, session inspector.
 */
public class ScheduleController implements ScreenController {

    /** Day columns of the agenda matrix — the whole week, Mon through Sun. */
    private static final int DAY_COLUMNS = 7;
    /** First hour row before a week is read: the app's working day opens at 07:00. */
    private static final int FIRST_HOUR = 7;
    /** Last hour row before a week is read: the app's working day closes at 20:00. */
    private static final int LAST_HOUR = 20;
    /** Rule-1 default session length, and the fallback when a slot's own length is unreadable. */
    private static final int DEFAULT_SESSION_MINUTES = 60;
    private static DateTimeFormatter dayFmt() {
        return DateTimeFormatter.ofPattern("EEE dd", I18n.locale());
    }
    private static DateTimeFormatter rangeStartFmt() {
        return DateTimeFormatter.ofPattern("MMM dd", I18n.locale());
    }
    private static DateTimeFormatter rangeEndFmt() {
        return DateTimeFormatter.ofPattern("MMM dd, yyyy", I18n.locale());
    }

    // ---- View fields (injected from schedule.fxml) ----
    @FXML private StackPane viewRoot;
    @FXML private GridPane agendaGrid;
    @FXML private VBox topBarContainer;
    @FXML private HBox timeNavRow;
    private Label headerSubtitle;
    private HBox subtitleRow;
    /** Current width class of this screen; drives the header and agenda reflow. */
    private WindowSizeClass headerWidthClass = WindowSizeClass.EXPANDED;
    @FXML private M3TextField searchTrainerField;
    @FXML private ListView<String> trainerListView;
    @FXML private Label lblInspectorTitle;
    @FXML private Label lblSessionStatus;
    @FXML private Label lblAthleteName;
    @FXML private Label lblCoachName;
    @FXML private Label lblSessionTime;
    @FXML private Label lblPriceOrSub;
    @FXML private Label lblNotes;
    @FXML private M3DonutChart slotDonutChart;
    @FXML private M3Timeline sessionTimeline;
    @FXML private M3Button btnConfirmAction;
    @FXML private M3Button btnCompleteAction;
    @FXML private M3Button btnNoShowAction;
    @FXML private M3Button btnCancelAction;
    @FXML private M3SplitButton actionSplitButton;
    @FXML private M3IconButton btnPrevWeek;
    @FXML private Label lblCurrentDateRange;
    @FXML private M3IconButton btnNextWeek;
    @FXML private M3Button btnToday;
    @FXML private M3Button btnShowAvailableTrainers;
    @FXML private M3Chip chipFilterConfirmed;
    @FXML private M3Chip chipFilterRequested;
    @FXML private M3Chip chipFilterCancelled;
    @FXML private VBox inspectorContainer;
    /** The split hosting the inspector (fx:id in schedule.fxml). */
    @FXML private SplitPane inspectorSplit;
    @FXML private M3IconButton btnCloseInspector;
    @FXML private M3Button btnRunLive;

    /** Start (Monday) of the week shown in the header; refreshed by the navigation buttons. */
    private LocalDate weekStart = LocalDate.now().with(DayOfWeek.MONDAY);

    /** First hour row of the rendered week: 07:00 unless the week holds an earlier session. */
    private int firstHour = FIRST_HOUR;
    /** Last hour row of the rendered week: 20:00 unless the week holds a later session. */
    private int lastHour = LAST_HOUR;
    /** The centered empty state over the agenda, or null while the week has something to show. */
    private VBox agendaEmptyState;
    /** Guards the status chips while {@link #showAllStatuses()} sets all three at once. */
    private boolean syncingStatusFilters;

    /** Hosts M3 snackbars and dialogs for this screen (attached to the scene root at runtime). */
    private final M3Overlay feedback = new M3Overlay();

    /**
     * One agenda session assembled in the background snapshot: the database row plus the
     * display strings resolved from the customers/coaches/slots.
     */
    private record SessionRecord(int sessionId, LocalDate date, String start, int durationMin,
                                 String customerName, int trainerId, String trainerName,
                                 SessionStatus status, Integer availabilityId, Integer slotCap,
                                 int confirmedInSlot, String price, String notes) {
    }

    /**
     * The immutable result of one background week snapshot: agenda sessions, the coach roster,
     * the week's published slots and the rule-5/1 booking candidates.
     */
    private record WeekSnapshot(List<SessionRecord> sessions, List<Trainer> trainers,
                                List<TrainerAvailability> slots,
                                List<Customer> bookableCustomers) {
    }

    /** Sessions of the currently rendered week (drives the cards and the inspector). */
    private final List<SessionRecord> weekSessions = new ArrayList<>();
    /** Coach roster of the currently rendered week snapshot. */
    private final List<Trainer> trainerRoster = new ArrayList<>();
    /** The week's published slots, kept for the booking flows. */
    private final List<TrainerAvailability> weekSlots = new ArrayList<>();
    /** Rule-1 booking candidates (ACTIVE customers), refreshed with every snapshot. */
    private final List<Customer> bookableCustomers = new ArrayList<>();

    /** The agenda's session cards for the rendered week, in placement order. */
    private final List<M3Card> agendaCards = new ArrayList<>();

    /** The session currently loaded into the inspector, or null before the first click. */
    private SessionRecord selectedSession;

    /** Whether the coach rail currently shows only this week's available coaches. */
    private boolean showingAvailableOnly;

    /** Content host around the agenda: swaps loading/error states around DAO loads. */
    @FXML private StackPane contentHost;
    /** The scrollable agenda node, restored after loading/error states. */
    @FXML private javafx.scene.Node agendaView;

    /**
     * Builds the complete Schedule &amp; Timetable view and initializes all behavior. Same
     * ordering semantics the FXMLLoader used to provide: the node tree exists and every field is
     * assigned before the former {@code initialize()} work runs.
     */
    public ScheduleController() {
        viewRoot = FxmlSupport.load(this, "schedule");
        wireView();

        installFeedbackLayer(agendaGrid);
        updateDateRangeLabel();
        wireStatusFilters();
        // The inspector is contextual: it starts collapsed so the agenda (this screen's primary
        // answer) gets the full width, and opens over the session the user clicks.
        collapseInspector();
        loadSchedule();
    }

    /**
     * Wires behavior onto the nodes loaded from {@code schedule.fxml}: handlers, the runtime
     * inspector sample text, the subtitle row and the width-class listener.
     */
    private void wireView() {
        btnPrevWeek.setOnAction(e -> onPrevWeek());
        btnNextWeek.setOnAction(e -> onNextWeek());
        btnToday.setOnAction(e -> onToday());
        actionSplitButton.setOnAction(e -> onBook());
        btnShowAvailableTrainers.setOnAction(e -> showAvailableTrainers());
        btnCloseInspector.setOnAction(e -> onCloseInspector());
        btnConfirmAction.setOnAction(e -> onConfirmClick());
        btnCompleteAction.setOnAction(e -> onCompleteClick());
        btnNoShowAction.setOnAction(e -> onNoShowClick());
        btnCancelAction.setOnAction(e -> onCancel());
        btnRunLive.setOnAction(e -> onRunLive());

        // The date range never ellipsizes ("Nov 1..." in the 600px shots): its min is its full
        // text, so below expanded the controls row spills instead of squeezing the label.
        lblCurrentDateRange.setMinWidth(Region.USE_PREF_SIZE);
        // Nothing is loaded yet, so the inspector carries no sample booking: every line holds
        // neutral copy until openInspector() fills it from a real row.
        clearInspector();

        // Subtitle: starts on its own row (the row is attached by applyHeaderLayout below
        // expanded; the time-nav row takes it back at expanded widths).
        headerSubtitle = new Label(I18n.tr("schedule.subtitle"));
        headerSubtitle.getStyleClass().add("m3-list-supporting");
        headerSubtitle.setWrapText(true);
        subtitleRow = new HBox();
        subtitleRow.setAlignment(Pos.CENTER_LEFT);
        subtitleRow.setPadding(new Insets(4, 16, 0, 24));
        subtitleRow.getChildren().add(headerSubtitle);

        wireCoachRailSearch();
        // The width listener ignores the initial EXPANDED class, so place the subtitle once now
        // (it is built in code and was never attached at launch in EXPANDED).
        applyHeaderLayout();

        // Width-class listener (library breakpoints, same pattern as the shell's
        // applyResponsiveChrome and the progress header reflow). Deferred with
        // Platform.runLater so the children lists are never mutated mid-layout.
        viewRoot.widthProperty().addListener((obs, oldWidth, width) -> {
            double w = width.doubleValue();
            if (w <= 0) {
                return;
            }
            WindowSizeClass next = WindowSizeClass.forWidth(w);
            if (next == headerWidthClass) {
                return;
            }
            headerWidthClass = next;
            Platform.runLater(this::applyHeaderLayout);
        });
    }

    /**
     * Reflows the header for the width class: expanded keeps the subtitle inline on the
     * time-nav row; below expanded the subtitle sits on its own line (it used to squeeze to
     * "This week's ses…" between the nav controls). The agenda itself always keeps its column
     * widths with horizontal scrolling (the Q4 decision — the viewport cannot hold the seven
     * day columns at their content width), and the wrapped card labels make those columns
     * readable at whatever width they land on.
     */
    private void applyHeaderLayout() {
        boolean stacked = headerWidthClass != WindowSizeClass.EXPANDED;
        if (stacked) {
            timeNavRow.getChildren().remove(headerSubtitle);
            if (!subtitleRow.getChildren().contains(headerSubtitle)) {
                subtitleRow.getChildren().add(headerSubtitle);
            }
            if (!topBarContainer.getChildren().contains(subtitleRow)) {
                topBarContainer.getChildren().add(
                        topBarContainer.getChildren().indexOf(timeNavRow), subtitleRow);
            }
        } else {
            topBarContainer.getChildren().remove(subtitleRow);
            subtitleRow.getChildren().remove(headerSubtitle);
            if (!timeNavRow.getChildren().contains(headerSubtitle)) {
                timeNavRow.getChildren().add(0, headerSubtitle);
            }
        }
    }


    @Override
    public Parent getRoot() {
        return viewRoot;
    }

    /**
     * Hosts the shared feedback overlay on the scene root while this screen is visible. Attach
     * and detach are deferred with {@link Platform#runLater(Runnable) Platform.runLater} so the
     * children list of the scene root (or of the pane hosting this screen) is never mutated
     * re-entrantly while the shell swaps screen content.
     */
    private void installFeedbackLayer(Node anchor) {
        anchor.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene != null && scene.getRoot() instanceof Pane root
                    && !root.getChildren().contains(feedback)) {
                root.getChildren().add(feedback);
            }
            if (oldScene != null && oldScene.getRoot() instanceof Pane oldRoot) {
                // Deferred so a screen swap that is mid-mutation of the pane hosting the screen
                // never re-enters a JavaFX children list from inside this listener.
                Platform.runLater(() -> oldRoot.getChildren().remove(feedback));
            }
        });
    }

    /** Wires the coach rail search filter; the rail itself fills from the week snapshot. */
    private void wireCoachRailSearch() {
        trainerListView.setPlaceholder(new Label(I18n.tr("schedule.rail.empty")));
        searchTrainerField.getInput().textProperty().addListener((obs, o, query) ->
                applyCoachRail());
    }

    /** Fills the coach rail from the real roster, honoring the search query and the toggle. */
    private void applyCoachRail() {
        String query = searchTrainerField.getInput().getText() == null
                ? "" : searchTrainerField.getInput().getText().trim().toLowerCase(Locale.ROOT);
        List<String> visible = new ArrayList<>();
        for (Trainer trainer : trainerRoster) {
            if (showingAvailableOnly && openSlotCount(trainer.getId()) == 0) {
                continue;
            }
            // Compact rail line: the name and open-slot count stay visible at the rail's 210px
            // width (the old "— specialization · N open slots this week" format clipped
            // mid-text at the panel edge, and "Coach Mahmoud Saleh · 0 open" just overrun it,
            // so the redundant "Coach " prefix is dropped — the panel header already says
            // COACH ROSTER); the specialization stays searchable either way.
            String summary = I18n.tr("schedule.rail.openSlots", trainer.getFullName()
                    .replaceFirst("(?i)^coach\\s+", ""), openSlotCount(trainer.getId()));
            String searchable = summary + " — " + displayValue(trainer.getSpecialization());
            if (query.isEmpty()
                    || searchable.toLowerCase(Locale.ROOT).contains(query)) {
                visible.add(summary);
            }
        }
        trainerListView.getItems().setAll(visible);
    }

    /** Open (not CLOSED, under-cap) slot count for one coach within the rendered week. */
    private int openSlotCount(int trainerId) {
        int open = 0;
        for (TrainerAvailability slot : weekSlots) {
            if (slot.getTrainerId() != trainerId
                    || slot.getStatus() == AvailabilityStatus.CLOSED
                    || !inRenderedWeek(LocalDate.parse(slot.getDate()))) {
                continue;
            }
            int confirmed = 0;
            for (SessionRecord session : weekSessions) {
                if (session.availabilityId() != null
                        && session.availabilityId() == slot.getId()
                        && session.status() == SessionStatus.CONFIRMED) {
                    confirmed++;
                }
            }
            if (slot.getMaxCustomers() > confirmed) {
                open++;
            }
        }
        return open;
    }

    private static String displayValue(String value) {
        return value == null || value.isBlank() ? I18n.tr("schedule.rail.general") : value;
    }

    private boolean inRenderedWeek(LocalDate date) {
        return !date.isBefore(weekStart) && !date.isAfter(weekStart.plusDays(6));
    }

    /** Wires the three status chips so the agenda reacts to filtering immediately. */
    private void wireStatusFilters() {
        chipFilterConfirmed.setOnAction(e -> onStatusFilterChanged());
        chipFilterRequested.setOnAction(e -> onStatusFilterChanged());
        chipFilterCancelled.setOnAction(e -> onStatusFilterChanged());
    }

    /** Re-renders the filter, ignoring the chip events {@link #showAllStatuses()} fires itself. */
    private void onStatusFilterChanged() {
        if (!syncingStatusFilters) {
            applyAgendaFilter();
        }
    }

    /**
     * Shows only the agenda cards whose status chip is selected. An empty result is reachable,
     * so it lands on the filtered empty state instead of on a blank matrix.
     */
    private void applyAgendaFilter() {
        for (M3Card card : agendaCards) {
            Object status = card.getProperties().get("sessionStatus");
            boolean show = switch (String.valueOf(status)) {
                case "CONFIRMED" -> chipFilterConfirmed.isSelected();
                case "REQUESTED" -> chipFilterRequested.isSelected();
                case "CANCELLED" -> chipFilterCancelled.isSelected();
                default -> true;
            };
            card.setVisible(show);
            card.setManaged(show);
        }
        updateAgendaEmptyState();
    }

    /** Turns all three status chips back on: the way out of a filtered-empty agenda. */
    public void showAllStatuses() {
        syncingStatusFilters = true;
        try {
            chipFilterConfirmed.setSelected(true);
            chipFilterRequested.setSelected(true);
            chipFilterCancelled.setSelected(true);
        } finally {
            syncingStatusFilters = false;
        }
        applyAgendaFilter();
    }

    /**
     * The agenda's honest empty answer: a week with no sessions, or a filter set that hides
     * every session, shows a centered state with the way out instead of a blank matrix. The
     * agenda node stays in the tree (hidden and unmanaged) so a lookup, a filter change and the
     * next week render all keep working on the same node.
     */
    private void updateAgendaEmptyState() {
        if (!contentHost.getChildren().contains(agendaView)) {
            // A loading or error state owns the host right now; it answers for itself.
            agendaEmptyState = null;
            return;
        }
        if (agendaEmptyState != null) {
            contentHost.getChildren().remove(agendaEmptyState);
            agendaEmptyState = null;
        }
        String message = null;
        String actionLabel = null;
        Runnable action = null;
        if (weekSessions.isEmpty()) {
            message = I18n.tr("schedule.empty.week");
            actionLabel = I18n.tr("schedule.dialog.book");
            action = this::onBook;
        } else if (agendaCards.stream().noneMatch(Node::isVisible)) {
            message = I18n.tr("schedule.empty.filtered");
            actionLabel = I18n.tr("schedule.empty.showAll");
            action = this::showAllStatuses;
        }
        agendaView.setVisible(message == null);
        agendaView.setManaged(message == null);
        if (message != null) {
            agendaEmptyState = UiKit.emptyState(message, actionLabel, action);
            contentHost.getChildren().add(agendaEmptyState);
        }
    }

    private void updateDateRangeLabel() {
        lblCurrentDateRange.setText(rangeStartFmt().format(weekStart)
                + " - " + rangeEndFmt().format(weekStart.plusDays(6)));
    }

    public void onPrevWeek() {
        weekStart = weekStart.minusWeeks(1);
        updateDateRangeLabel();
        loadSchedule();
    }

    public void onNextWeek() {
        weekStart = weekStart.plusWeeks(1);
        updateDateRangeLabel();
        loadSchedule();
    }

    public void onToday() {
        weekStart = LocalDate.now().with(DayOfWeek.MONDAY);
        updateDateRangeLabel();
        loadSchedule();
    }

    /** Hides the inspector and hands its width back to the agenda (2-pane split). */
    private void collapseInspector() {
        inspectorContainer.setVisible(false);
        inspectorContainer.setManaged(false);
        // An unmanaged SplitPane item still owns a (blank) pane, so take it out of the split.
        if (inspectorSplit != null) {
            inspectorSplit.getItems().remove(inspectorContainer);
            inspectorSplit.setDividerPositions(0.28);
        }
    }

    /** Reveals the inspector and rebalances the split to rail / agenda / inspector. */
    private void expandInspector() {
        inspectorContainer.setVisible(true);
        inspectorContainer.setManaged(true);
        if (inspectorSplit != null) {
            if (!inspectorSplit.getItems().contains(inspectorContainer)) {
                inspectorSplit.getItems().add(inspectorContainer);
            }
            inspectorSplit.setDividerPositions(0.17, 0.78);
        }
    }

    public void onCloseInspector() {
        collapseInspector();
    }

    /**
     * Loads the rendered week from the database on a background task: the bootstrap, the
     * session/slot/customer/coach queries and the snapshot computation run off the FX thread;
     * the agenda, coach rail and header land on the FX thread. Shows
     * {@link UiKit#loadingState()} while running and {@link UiKit#errorState()} with retry on
     * failure.
     */
    private void loadSchedule() {
        Data.loadAsync(contentHost,
            () -> {
                Data.ensureReady();
                return buildWeekSnapshot(weekStart);
            },
            snapshot -> {
                // One clean host: the agenda, plus the empty state on top when the week has
                // nothing to place. A stale state from the previous week never survives.
                contentHost.getChildren().setAll(agendaView);
                applyWeek(snapshot);
            },
            error -> contentHost.getChildren().setAll(UiKit.errorState(
                    error.getMessage() == null ? error.toString() : error.getMessage(),
                    this::loadSchedule)));
    }

    /**
     * Queries the sessions of the rendered week (plus slots, customers and coaches for the
     * display strings and the booking flows). Runs on the background thread — no JavaFX types
     * touched here.
     */
    private WeekSnapshot buildWeekSnapshot(LocalDate monday) throws Exception {
        Data.ensureReady();
        LocalDate weekEnd = monday.plusDays(6);

        List<Session> allSessions = new SessionDao().findAll();
        List<TrainerAvailability> slots = new TrainerAvailabilityDao().findAll();
        List<Customer> customers = new CustomerDao().findAll();
        List<Trainer> trainers = new TrainerDao().findAll();

        Map<Integer, String> customerNames = new HashMap<>();
        for (Customer customer : customers) {
            customerNames.put(customer.getId(), customer.getFullName());
        }
        Map<Integer, String> trainerNames = new HashMap<>();
        for (Trainer trainer : trainers) {
            trainerNames.put(trainer.getId(), trainer.getFullName());
        }
        Map<Integer, Integer> slotCaps = new HashMap<>();
        for (TrainerAvailability slot : slots) {
            slotCaps.put(slot.getId(), slot.getMaxCustomers());
        }
        // Rule 17: occupancy counts CONFIRMED sessions only, per slot.
        Map<Integer, Integer> confirmedBySlot = new HashMap<>();
        for (Session session : allSessions) {
            if (session.getStatus() == SessionStatus.CONFIRMED
                    && session.getAvailabilityId() != null) {
                confirmedBySlot.merge(session.getAvailabilityId(), 1, Integer::sum);
            }
        }

        List<SessionRecord> records = new ArrayList<>();
        for (Session session : allSessions) {
            if (session.getDate() == null
                    || !inRange(LocalDate.parse(session.getDate()), monday, weekEnd)) {
                continue;
            }
            Integer slotCap = session.getAvailabilityId() == null
                    ? null : slotCaps.get(session.getAvailabilityId());
            records.add(new SessionRecord(session.getId(),
                    LocalDate.parse(session.getDate()), session.getStartTime(),
                    session.getDurationMin(),
                    customerNames.getOrDefault(session.getCustomerId(),
                            I18n.tr("schedule.record.memberFallback", session.getCustomerId())),
                    session.getTrainerId(),
                    trainerNames.getOrDefault(session.getTrainerId(),
                            I18n.tr("schedule.record.coachFallback", session.getTrainerId())),
                    session.getStatus() == null ? SessionStatus.REQUESTED : session.getStatus(),
                    session.getAvailabilityId(), slotCap,
                    session.getAvailabilityId() == null
                            ? 0 : confirmedBySlot.getOrDefault(session.getAvailabilityId(), 0),
                    session.getPrice() == null ? "" : session.getPrice().toPlainString(),
                    session.getSessionNotes()));
        }
        records.sort((a, b) -> a.start().compareTo(b.start()));

        // Rule-1 booking candidates: ACTIVE customers (FK + workflow validation is the DAO's).
        List<Customer> bookable = new ArrayList<>();
        for (Customer customer : customers) {
            if (customer.getStatus() == CustomerStatus.ACTIVE) {
                bookable.add(customer);
            }
        }
        return new WeekSnapshot(records, trainers, slots, bookable);
    }

    private static boolean inRange(LocalDate date, LocalDate start, LocalDate end) {
        return !date.isBefore(start) && !date.isAfter(end);
    }

    /** Applies a finished week snapshot: agenda matrix, coach rail, header, inspector reset. */
    private void applyWeek(WeekSnapshot snapshot) {
        weekSessions.clear();
        weekSessions.addAll(snapshot.sessions());
        trainerRoster.clear();
        trainerRoster.addAll(snapshot.trainers());
        weekSlots.clear();
        weekSlots.addAll(snapshot.slots());
        bookableCustomers.clear();
        bookableCustomers.addAll(snapshot.bookableCustomers());

        renderWeek();
        applyCoachRail();
        // The previous week's session must not survive a reload: clear before collapsing, so a
        // reopened inspector never shows a row from another week.
        clearInspector();
        collapseInspector();
        feedback.showSnackbar(I18n.tr("schedule.snackbar.weekLoaded", weekSessions.size(),
                lblCurrentDateRange.getText()));
    }

    /**
     * Renders the agenda matrix with hour rows, all 7 day headers and one card per real
     * session, placed at its day column and start-hour row. Cards are tagged with their status
     * (for the chips), clickable (loads the inspector) and keyboard operable.
     */
    private void renderWeek() {
        agendaGrid.getChildren().clear();
        agendaCards.clear();
        computeHourRange();
        ColumnConstraints timeCol = new ColumnConstraints(64);
        // Day columns get an explicit 116px pref: content-driven prefs (the card's pref width
        // chain undercounts the card + content chrome by ~17px) squeezed the real text area
        // below its measured width and re-truncated every chip; 116 leaves ~70px of text after
        // the chrome — room for every chip line. Columns overrun the viewport below expanded+
        // (the Q4 horizontal-scroll decision).
        ColumnConstraints dayCol = new ColumnConstraints(112);
        dayCol.setHgrow(Priority.ALWAYS);
        List<ColumnConstraints> columns = new ArrayList<>();
        columns.add(timeCol);
        for (int d = 0; d < DAY_COLUMNS; d++) {
            columns.add(dayCol);
        }
        agendaGrid.getColumnConstraints().setAll(columns);
        // Every row needs its own constraint: one shared instance only sizes row 0, which used
        // to collapse the other hour rows to bare text height and crush the matrix. The hour
        // rows keep their 56px rhythm but honor wrapped card text (min = pref) so a wrapped
        // continuation line is never clipped at the row's bottom edge.
        List<RowConstraints> rows = new ArrayList<>();
        rows.add(new RowConstraints(32));
        for (int h = firstHour; h <= lastHour; h++) {
            RowConstraints hourRow = new RowConstraints(56);
            final int hourOfRow = h;
            // A session card measures about 98px (three labels plus chrome): a 56px hour row
            // let neighbouring cards overlap and cut their status line, so rows holding a
            // session reserve the card height. Empty hours keep the compact rhythm.
            if (weekSessions.stream().anyMatch(sr -> sessionHour(sr) == hourOfRow)) {
                hourRow.setMinHeight(SESSION_ROW_MIN_HEIGHT);
            }
            rows.add(hourRow);
        }
        agendaGrid.getRowConstraints().setAll(rows);

        for (int d = 0; d < DAY_COLUMNS; d++) {
            Label header = new Label(dayFmt().format(weekStart.plusDays(d)));
            header.getStyleClass().add("m3-list-headline");
            header.setWrapText(true);
            GridPane.setHalignment(header, HPos.CENTER);
            agendaGrid.add(header, d + 1, 0);
        }

        for (int h = firstHour; h <= lastHour; h++) {
            Label time = new Label(String.format("%02d:00", h));
            time.getStyleClass().add("m3-list-overline");
            GridPane.setValignment(time, VPos.TOP);
            agendaGrid.add(time, 0, h - firstHour + 1);
        }
        for (SessionRecord session : weekSessions) {
            int hour = sessionHour(session);
            // computeHourRange() widened the grid to every start hour this week holds, so a
            // session only falls through here when its start time cannot be read at all.
            if (hour < 0 || hour > 23) {
                continue;
            }
            M3Card card = createSessionCard(session);
            agendaCards.add(card);
            agendaGrid.add(card, session.date().getDayOfWeek().getValue() - DayOfWeek.MONDAY.getValue() + 1,
                    hour - firstHour + 1);
        }
        applyAgendaFilter();
    }

    /** Minimum height of an hour row that holds a session card (measured card height, rendered). */
    private static final double SESSION_ROW_MIN_HEIGHT = 100;

    /**
     * Widens the hour rows to the week's real span. The grid used to render 07:00-20:00 and skip
     * every session outside it, so a 06:30 or 21:00 session existed in the database and never
     * appeared on the agenda. The app's working day stays the floor; the week's earliest and
     * latest start times extend it.
     */
    private void computeHourRange() {
        int first = FIRST_HOUR;
        int last = LAST_HOUR;
        for (SessionRecord session : weekSessions) {
            int hour = sessionHour(session);
            if (hour < 0 || hour > 23) {
                continue;
            }
            first = Math.min(first, hour);
            last = Math.max(last, hour);
        }
        firstHour = first;
        lastHour = last;
    }

    private static int sessionHour(SessionRecord session) {
        try {
            return Integer.parseInt(session.start().substring(0, 2));
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /** Builds one agenda card: tagged, clickable, keyboard operable. */
    private M3Card createSessionCard(SessionRecord session) {
        // Three honest single-line labels (name / time / status) instead of a wrapped caption:
        // a wrapping Label's prefHeight(-1) is measured at its full text width (maxWidth and
        // prefWidth do not feed into it), so a wrapped second line always clipped and the
        // label re-truncated to "09:00 · …" in the 1280px shots. The 116px day columns leave
        // ~70px of text after the card chrome — every chip string fits it; the longest
        // single-token names still sliver (full name stays in the inspector).
        Label title = new Label(compactName(session.customerName()));
        title.getStyleClass().add("m3-list-supporting");
        Label timeLabel = new Label(session.start());
        timeLabel.getStyleClass().add("m3-list-overline");
        Label statusLabel = new Label(chipStatusLabel(session.status()));
        statusLabel.getStyleClass().add("m3-list-overline");
        VBox box = new VBox(2, title, timeLabel, statusLabel);
        box.setPadding(new Insets(0));
        title.setMinWidth(Region.USE_PREF_SIZE);
        M3Card card = new M3Card(CardVariant.OUTLINED);
        card.setContent(box);
        card.setPadding(new Insets(6, 8, 6, 8));
        card.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        card.getProperties().put("sessionStatus", session.status().name());
        card.getProperties().put("sessionId", session.sessionId());
        card.setOnMouseClicked(e -> openInspector(session));
        card.setOnKeyPressed(e -> {
            switch (e.getCode()) {
                case ENTER, SPACE -> {
                    openInspector(session);
                    e.consume();
                }
                default -> { }
            }
        });
        card.setFocusTraversable(true);
        return card;
    }

    /** User-facing agenda copy for a session status (sentence case, no enum shout). */
    private static String statusLabel(SessionStatus status) {
        return switch (status) {
            case REQUESTED -> I18n.tr("schedule.status.requested");
            case CONFIRMED -> I18n.tr("schedule.status.confirmed");
            case COMPLETED -> I18n.tr("schedule.status.completed");
            case NO_SHOW -> I18n.tr("schedule.status.noShow");
            case CANCELLED -> I18n.tr("schedule.status.cancelled");
        };
    }

    /** Chip-sized status copy for the agenda cards; the inspector spells it out in full. */
    private static String chipStatusLabel(SessionStatus status) {
        return switch (status) {
            case REQUESTED -> I18n.tr("schedule.chip.requested");
            case CONFIRMED -> I18n.tr("schedule.chip.confirmed");
            case COMPLETED -> I18n.tr("schedule.chip.completed");
            case NO_SHOW -> I18n.tr("schedule.chip.noShow");
            case CANCELLED -> I18n.tr("schedule.chip.cancelled");
        };
    }

    /**
     * Compact agenda-chip name: given name plus an initial ("Youssef Ahmed Salah" →
     * "Youssef A."), so the card text fits its ~115px day column. Single-token names and
     * roster placeholders without a letter after the space ("Member #5") pass through.
     */
    private static String compactName(String fullName) {
        String trimmed = fullName == null ? "" : fullName.trim();
        int space = trimmed.indexOf(' ');
        if (space <= 0 || space + 1 >= trimmed.length()) {
            return trimmed;
        }
        char next = trimmed.charAt(space + 1);
        if (!Character.isLetter(next)) {
            return trimmed;
        }
        return trimmed.substring(0, space) + " " + Character.toUpperCase(next) + ".";
    }

    /**
     * Neutral inspector: no session is loaded, so no line claims a booking. This is what the
     * FXML shows in Scene Builder, what a week reload lands on, and what the panel holds before
     * the first click.
     */
    private void clearInspector() {
        selectedSession = null;
        lblInspectorTitle.setText(I18n.tr("schedule.inspector.title"));
        setLine(lblSessionStatus, null);
        setLine(lblAthleteName, I18n.tr("schedule.inspector.none"));
        setLine(lblCoachName, null);
        setLine(lblSessionTime, null);
        setLine(lblPriceOrSub, null);
        setLine(lblNotes, null);
        slotDonutChart.getRings().clear();
        slotDonutChart.setCenterHeadline("—");
        sessionTimeline.getItems().clear();
        btnConfirmAction.setDisable(true);
        btnCompleteAction.setDisable(true);
        btnNoShowAction.setDisable(true);
        btnCancelAction.setDisable(true);
        btnRunLive.setDisable(true);
    }

    /** Sets a label's copy and takes an empty line out of the layout instead of leaving a gap. */
    private static void setLine(Label label, String text) {
        boolean hasText = text != null && !text.isBlank();
        label.setText(hasText ? text : "");
        label.setVisible(hasText);
        label.setManaged(hasText);
    }

    /**
     * The price the row actually carries. A blank price reads as missing rather than hidden,
     * because a session with no recorded price is a state the receptionist needs to see.
     */
    private static String priceLine(String price) {
        return I18n.tr("schedule.inspector.price",
                price == null || price.isBlank()
                        ? I18n.tr("schedule.inspector.notesNone") : "$" + price);
    }

    /** Loads a real session into the inspector with rule-18-aware lifecycle buttons. */
    private void openInspector(SessionRecord session) {
        selectedSession = session;
        lblInspectorTitle.setText(I18n.tr("schedule.inspector.title"));
        setLine(lblSessionStatus, statusLabel(session.status()));
        setLine(lblAthleteName, I18n.tr("schedule.inspector.athlete", session.customerName()));
        setLine(lblCoachName, I18n.tr("schedule.inspector.coach", session.trainerName()));
        LocalTime start = LocalTime.parse(session.start());
        setLine(lblSessionTime, I18n.tr("schedule.inspector.time", session.start(),
                start.plusMinutes(session.durationMin()).toString(), session.durationMin()));
        // The row's own price and its notes, each on its own line: the label named for the
        // price used to carry the notes, and the price the row stores was never shown at all.
        setLine(lblPriceOrSub, priceLine(session.price()));
        setLine(lblNotes, session.notes() == null || session.notes().isBlank()
                ? I18n.tr("schedule.inspector.notes", I18n.tr("schedule.inspector.notesNone"))
                : I18n.tr("schedule.inspector.notes", session.notes()));
        int slotCap = session.slotCap() == null ? 0 : session.slotCap();
        slotDonutChart.getRings().clear();
        if (session.availabilityId() != null && slotCap > 0) {
            slotDonutChart.getRings().addAll(
                    new M3DonutChart.Ring(I18n.tr("schedule.donut.booked"),
                            session.confirmedInSlot(), slotCap, null),
                    new M3DonutChart.Ring(I18n.tr("schedule.donut.free"),
                            slotCap - session.confirmedInSlot(), slotCap,
                            UiKit.themeRole(ColorRole.SECONDARY)));
            slotDonutChart.setCenterHeadline(session.confirmedInSlot() + "/" + slotCap);
        } else {
            slotDonutChart.setCenterHeadline("—");
        }
        sessionTimeline.getItems().clear();
        sessionTimeline.addItem(session.date().toString(), I18n.tr("schedule.timeline.booked"),
                I18n.tr("schedule.timeline.bookedDetail", session.start()),
                M3Timeline.Status.COMPLETED);
        sessionTimeline.addItem("—", I18n.tr("schedule.timeline.currentStatus"),
                statusLabel(session.status()),
                session.status() == SessionStatus.COMPLETED
                        ? M3Timeline.Status.COMPLETED : M3Timeline.Status.ACTIVE);
        // Rule 18 drives the lifecycle pair: only REQUESTED confirms; only CONFIRMED
        // completes, no-shows, cancels or runs live in the HUD.
        btnConfirmAction.setDisable(session.status() != SessionStatus.REQUESTED);
        btnCompleteAction.setDisable(session.status() != SessionStatus.CONFIRMED);
        btnNoShowAction.setDisable(session.status() != SessionStatus.CONFIRMED);
        btnCancelAction.setDisable(session.status() != SessionStatus.CONFIRMED);
        btnRunLive.setDisable(session.status() != SessionStatus.CONFIRMED);
        expandInspector();
    }

    /**
     * Applies a rule-18 lifecycle transition through {@code SessionDao.update} (the DAO owns
     * the transition check) and re-queries the week so the agenda, capacity and inspector all
     * reflect the database.
     */
    private void applyLifecycle(SessionStatus target, String successMessage) {
        if (selectedSession == null) {
            feedback.showSnackbar(I18n.tr("schedule.snackbar.selectFirst"));
            return;
        }
        int sessionId = selectedSession.sessionId();
        Data.submit(
                () -> {
                    Session session = new SessionDao().findById(sessionId);
                    if (session == null) {
                        throw new com.gym.exception.ValidationException(
                                I18n.tr("schedule.error.sessionGone"));
                    }
                    // Rule 17 (mirrored from the CLI): confirming into a full slot is refused.
                    if (target == SessionStatus.CONFIRMED && session.getAvailabilityId() != null) {
                        TrainerAvailability slot =
                                new TrainerAvailabilityDao().findById(session.getAvailabilityId());
                        int confirmed = 0;
                        for (Session other : new SessionDao().findAll()) {
                            if (other.getStatus() == SessionStatus.CONFIRMED
                                    && session.getAvailabilityId().equals(other.getAvailabilityId())) {
                                confirmed++;
                            }
                        }
                        if (slot != null && confirmed >= slot.getMaxCustomers()) {
                            throw new com.gym.exception.ValidationException(
                                    I18n.tr("schedule.error.slotFull"));
                        }
                    }
                    session.setStatus(target);
                    new SessionDao().update(session);
                    return session;
                },
                updated -> {
                    feedback.showSnackbar(I18n.tr("schedule.snackbar.lifecycle", successMessage,
                            updated.getId(), statusLabel(updated.getStatus())));
                    loadSchedule();
                },
                error -> feedback.showSnackbar(
                        I18n.tr("schedule.snackbar.updateError", error.getMessage())));
    }

    /**
     * Rule-1 booking menu: book inside a published OPEN slot (CONFIRMED, rule 17 cap-checked),
     * request a time outside the slots (REQUESTED), or the admin override (CONFIRMED, ignores
     * slot rules). Default duration is 60 minutes.
     */
    public void onBook() {
        M3Menu menu = new M3Menu();
        menu.item(I18n.tr("schedule.menu.bookInside"), () ->
                openSlotPickerMenu(SessionStatus.CONFIRMED, true));
        menu.item(I18n.tr("schedule.menu.requestOutside"), () ->
                openTrainerPickerMenu(SessionStatus.REQUESTED, false));
        menu.item(I18n.tr("schedule.menu.reserve"), () ->
                openTrainerPickerMenu(SessionStatus.CONFIRMED, false));
        showMenuBelow(actionSplitButton, menu,
                I18n.tr("schedule.snackbar.bookingStandalone"));
    }

    /**
     * One menu entry per published OPEN slot with free capacity (rule 17). Picking a slot
     * continues to the customer picker; the session lands CONFIRMED with the slot attached.
     */
    private void openSlotPickerMenu(SessionStatus target, boolean useSlot) {
        M3Menu menu = new M3Menu();
        boolean any = false;
        for (TrainerAvailability slot : weekSlots) {
            if (slot.getStatus() == AvailabilityStatus.CLOSED
                    || !inRenderedWeek(LocalDate.parse(slot.getDate()))) {
                continue;
            }
            int confirmed = 0;
            for (SessionRecord session : weekSessions) {
                if (session.availabilityId() != null
                        && session.availabilityId() == slot.getId()
                        && session.status() == SessionStatus.CONFIRMED) {
                    confirmed++;
                }
            }
            if (confirmed >= slot.getMaxCustomers()) {
                continue;
            }
            any = true;
            String trainerName = trainerName(slot.getTrainerId());
            menu.item(I18n.tr("schedule.menu.slotEntry",
                            dayFmt().format(LocalDate.parse(slot.getDate())), slot.getStartTime(),
                            trainerName, confirmed, slot.getMaxCustomers()),
                    () -> openCustomerMenu(slot.getTrainerId(), target, slot.getId(),
                            slot.getDate(), slot.getStartTime()));
        }
        if (!any) {
            menu.item(I18n.tr("schedule.menu.noOpenSlots"), () -> { });
        }
        showMenuBelow(actionSplitButton, menu,
                I18n.tr("schedule.snackbar.bookingWindow"));
    }

    /** One menu entry per coach; continues to the customer picker. */
    private void openTrainerPickerMenu(SessionStatus target, boolean useSlot) {
        M3Menu menu = new M3Menu();
        if (trainerRoster.isEmpty()) {
            menu.item(I18n.tr("schedule.menu.noCoaches"), () -> { });
        }
        for (Trainer trainer : trainerRoster) {
            menu.item(trainer.getFullName() + " — " + displayValue(trainer.getSpecialization()),
                    () -> openCustomerMenu(trainer.getId(), target, null,
                            weekStart.plusDays(1).toString(), "10:00"));
        }
        showMenuBelow(actionSplitButton, menu, I18n.tr("schedule.snackbar.bookingWindow"));
    }

    /** One menu entry per ACTIVE customer; continues to the booking dialog. */
    private void openCustomerMenu(int trainerId, SessionStatus target, Integer availabilityId,
                                  String date, String startTime) {
        M3Menu menu = new M3Menu();
        if (bookableCustomers.isEmpty()) {
            menu.item(I18n.tr("schedule.menu.noCustomers"), () -> { });
        }
        for (Customer customer : bookableCustomers) {
            menu.item(customer.getFullName() + " · " + customer.getPhone(),
                    () -> openBookingDialog(customer.getId(), trainerId, target,
                            availabilityId, date, startTime));
        }
        showMenuBelow(actionSplitButton, menu, I18n.tr("schedule.snackbar.bookingWindow"));
    }

    /** Parses the duration field: a whole number of minutes, or -1 when it is not one. */
    private static int parseDuration(String text) {
        try {
            return Integer.parseInt(text == null ? "" : text.trim());
        } catch (NumberFormatException notANumber) {
            return -1;
        }
    }

    /**
     * Parses the price field the way {@code SessionDao} will judge it: a non-negative amount
     * with at most two decimals (money keeps two places so rule 6 can clear it). Null when the
     * text is neither.
     */
    private static BigDecimal parsePrice(String text) {
        try {
            BigDecimal price = new BigDecimal(text == null ? "" : text.trim());
            return price.compareTo(BigDecimal.ZERO) < 0 || price.stripTrailingZeros().scale() > 2
                    ? null : price;
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    /** The coach's hourly rate, or null when the roster holds no rate for them. */
    private BigDecimal trainerRate(int trainerId) {
        for (Trainer trainer : trainerRoster) {
            if (trainer.getId() == trainerId && trainer.getHourlyRate() != null) {
                return trainer.getHourlyRate();
            }
        }
        return null;
    }

    /** Length of a picked slot in minutes, the rule-1 default when the slot length is unreadable. */
    private int slotDuration(Integer availabilityId) {
        if (availabilityId == null) {
            return DEFAULT_SESSION_MINUTES;
        }
        for (TrainerAvailability slot : weekSlots) {
            if (slot.getId() != availabilityId) {
                continue;
            }
            try {
                long minutes = java.time.Duration.between(LocalTime.parse(slot.getStartTime()),
                        LocalTime.parse(slot.getEndTime())).toMinutes();
                if (minutes > 0 && minutes <= 480) {
                    return (int) minutes;
                }
            } catch (RuntimeException unreadable) {
                return DEFAULT_SESSION_MINUTES;
            }
        }
        return DEFAULT_SESSION_MINUTES;
    }

    /**
     * The booking dialog: customer, coach and slot are already picked; the date/time, the
     * length, the price and the notes are editable. Submitting inserts the session through
     * {@code SessionDao} with the rule-1 status (CONFIRMED inside a slot or admin override,
     * REQUESTED outside slots). The price starts at the coach's hourly rate the way the CLI's
     * booking flow does, so a GUI booking no longer records a silent 0.
     */
    private void openBookingDialog(int customerId, int trainerId, SessionStatus target,
                                   Integer availabilityId, String date, String startTime) {
        M3TextField dateField = new M3TextField(I18n.tr("schedule.dialog.dateLabel"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        dateField.setSupportingText(I18n.tr(availabilityId != null
                ? "schedule.dialog.slotTimeHint" : "schedule.dialog.dateHint"));
        dateField.setText(date);
        dateField.setDisable(availabilityId != null);
        M3TextField timeField = new M3TextField(I18n.tr("schedule.dialog.timeLabel"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        timeField.setSupportingText(I18n.tr(availabilityId != null
                ? "schedule.dialog.slotTimeHint" : "schedule.dialog.timeHint"));
        timeField.setText(startTime);
        timeField.setDisable(availabilityId != null);
        M3TextField notesField = new M3TextField(I18n.tr("schedule.dialog.notesLabel"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        notesField.setSupportingText(I18n.tr("schedule.dialog.notesHint"));
        // Length and price are real session columns: a fixed 60 minutes and a hardcoded 0 were
        // what the GUI used to write, whatever the coach's rate or the slot's own length was.
        M3TextField durationField = new M3TextField(I18n.tr("schedule.dialog.durationLabel"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        durationField.setSupportingText(I18n.tr("schedule.dialog.durationHint"));
        durationField.setText(Integer.toString(slotDuration(availabilityId)));
        durationField.setDisable(availabilityId != null);
        M3TextField priceField = new M3TextField(I18n.tr("schedule.dialog.priceLabel"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        priceField.setSupportingText(I18n.tr("schedule.dialog.priceHint"));
        // An unknown rate stays blank instead of defaulting to 0: the field then fails its own
        // check, so a missing price is asked for rather than written as a silent zero.
        BigDecimal rate = trainerRate(trainerId);
        priceField.setText(rate == null ? "" : rate.toPlainString());

        M3Button cancel = M3Button.text(I18n.tr("schedule.dialog.cancel"));
        M3Button book = M3Button.text(target == SessionStatus.REQUESTED
                ? I18n.tr("schedule.dialog.request") : I18n.tr("schedule.dialog.book"));
        M3Dialog dialog = M3Dialog.basic(target == SessionStatus.REQUESTED
                        ? I18n.tr("schedule.dialog.requestTitle")
                        : I18n.tr("schedule.dialog.bookTitle"),
                new VBox(10, dateField, timeField, durationField, priceField, notesField),
                cancel, book);
        dialog.setDefaultAction(book::activate);
        book.setOnAction(e -> {
            String bookingDate = dateField.getText() == null ? "" : dateField.getText().trim();
            String bookingTime = timeField.getText() == null ? "" : timeField.getText().trim();
            boolean dateOk = bookingDate.matches("\\d{4}-\\d{2}-\\d{2}");
            boolean timeOk = bookingTime.matches("\\d{2}:\\d{2}");
            dateField.setError(!dateOk);
            timeField.setError(!timeOk);
            int duration = parseDuration(durationField.getText());
            boolean durationOk = duration > 0 && duration <= 480;
            durationField.setError(!durationOk);
            BigDecimal price = parsePrice(priceField.getText());
            boolean priceOk = price != null;
            priceField.setError(!priceOk);
            if (!dateOk || !timeOk || !durationOk || !priceOk) {
                return;
            }
            dialog.hide();
            String notes = notesField.getText() == null ? "" : notesField.getText().trim();
            Data.submit(
                    () -> {
                        String finalDate = bookingDate;
                        String finalTime = bookingTime;
                        if (availabilityId != null && target == SessionStatus.CONFIRMED) {
                            // Rule 1 + 17, mirrored from the CLI's bookOpenSlot: re-check the
                            // slot at write time (the picker menu was rendered earlier) and
                            // take the slot's own date and start time.
                            TrainerAvailability slot =
                                    new TrainerAvailabilityDao().findById(availabilityId);
                            if (slot == null) {
                                throw new com.gym.exception.ValidationException(
                                        I18n.tr("schedule.error.slotGone"));
                            }
                            if (slot.getStatus() == AvailabilityStatus.CLOSED) {
                                throw new com.gym.exception.ValidationException(
                                        I18n.tr("schedule.error.slotClosed"));
                            }
                            int confirmed = 0;
                            for (Session other : new SessionDao().findAll()) {
                                if (other.getStatus() == SessionStatus.CONFIRMED
                                        && availabilityId.equals(other.getAvailabilityId())) {
                                    confirmed++;
                                }
                            }
                            if (confirmed >= slot.getMaxCustomers()) {
                                throw new com.gym.exception.ValidationException(
                                        I18n.tr("schedule.error.slotFull"));
                            }
                            finalDate = slot.getDate();
                            finalTime = slot.getStartTime();
                        }
                        Session session = new Session(0, customerId, trainerId, finalDate,
                                finalTime, duration, target, availabilityId, null,
                                price, null,
                                notes.isBlank() ? null : notes);
                        return new SessionDao().insert(session);
                    },
                    inserted -> {
                        feedback.showSnackbar(I18n.tr("schedule.snackbar.booked",
                                target == SessionStatus.REQUESTED
                                        ? I18n.tr("schedule.toast.requested")
                                        : I18n.tr("schedule.toast.booked"),
                                inserted.getId(), inserted.getDate(), inserted.getStartTime()));
                        loadSchedule();
                    },
                    error -> feedback.showSnackbar(
                            I18n.tr("schedule.snackbar.bookError", error.getMessage())));
        });
        cancel.setOnAction(e -> dialog.hide());
        feedback.showDialog(dialog);
    }

    private String trainerName(int trainerId) {
        for (Trainer trainer : trainerRoster) {
            if (trainer.getId() == trainerId) {
                return trainer.getFullName();
            }
        }
        return I18n.tr("schedule.record.coachFallback", trainerId);
    }

    public void onConfirmClick() {
        applyLifecycle(SessionStatus.CONFIRMED, I18n.tr("schedule.toast.confirmed"));
    }

    public void onConfirm(int sessionId) {
        onConfirmClick();
    }

    public void onCompleteClick() {
        applyLifecycle(SessionStatus.COMPLETED, I18n.tr("schedule.toast.completed"));
    }

    public void onComplete(int sessionId) {
        onCompleteClick();
    }

    public void onNoShowClick() {
        applyLifecycle(SessionStatus.NO_SHOW, I18n.tr("schedule.toast.noShow"));
    }

    public void onNoShow(int sessionId) {
        onNoShowClick();
    }

    public void onReserve() {
        openTrainerPickerMenu(SessionStatus.CONFIRMED, false);
    }

    /**
     * Rule-10 cancel: destructive, so it confirms first and records the reason. The notice
     * verdict mirrors the CLI — >= 2h before start is a free cancellation, later cancels are
     * still marked CANCELLED with the reason recorded.
     */
    public void onCancel() {
        SessionRecord session = selectedSession;
        if (session == null) {
            feedback.showSnackbar(I18n.tr("schedule.snackbar.selectFirst"));
            return;
        }
        M3TextField reasonField = new M3TextField(I18n.tr("schedule.dialog.reasonLabel"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        reasonField.setSupportingText(I18n.tr("schedule.dialog.reasonHint"));
        M3Button keep = M3Button.text(I18n.tr("schedule.dialog.keep"));
        M3Button confirm = M3Button.text(I18n.tr("schedule.dialog.confirmCancel"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("schedule.dialog.cancelTitle"),
                new VBox(10,
                        new Label(I18n.tr("schedule.dialog.cancelBody", session.customerName(),
                                session.start(), session.date())),
                        reasonField),
                keep, confirm);
        dialog.setDefaultAction(confirm::activate);
        keep.setOnAction(e -> dialog.hide());
        confirm.setOnAction(e -> {
            String reason = reasonField.getText() == null ? "" : reasonField.getText().trim();
            if (reason.isEmpty()) {
                reasonField.setError(true);
                return;
            }
            dialog.hide();
            int sessionId = session.sessionId();
            Data.submit(
                    () -> {
                        Session current = new SessionDao().findById(sessionId);
                        if (current == null) {
                            throw new com.gym.exception.ValidationException(
                                    I18n.tr("schedule.error.sessionGone"));
                        }
                        long minutesUntilStart = java.time.Duration.between(
                                LocalDateTime.now(),
                                LocalDateTime.of(LocalDate.parse(current.getDate()),
                                        LocalTime.parse(current.getStartTime()))).toMinutes();
                        current.setStatus(SessionStatus.CANCELLED);
                        current.setCancelReason(reason);
                        new SessionDao().update(current);
                        return minutesUntilStart >= 120
                                ? I18n.tr("schedule.rule.freeCancel", minutesUntilStart)
                                : I18n.tr("schedule.rule.lateCancel");
                    },
                    verdict -> {
                        feedback.showSnackbar(I18n.tr("schedule.snackbar.cancelled", verdict));
                        loadSchedule();
                    },
                    error -> feedback.showSnackbar(
                            I18n.tr("schedule.snackbar.cancelError", error.getMessage())));
        });
        feedback.showDialog(dialog);
    }

    /**
     * Toggles the coach rail between the full roster and only the coaches with open slots this
     * week (real open-slot counts), answering with a snackbar either way.
     */
    public void showAvailableTrainers() {
        showingAvailableOnly = !showingAvailableOnly;
        applyCoachRail();
        btnShowAvailableTrainers.setText(showingAvailableOnly
                ? I18n.tr("schedule.action.showAll")
                : I18n.tr("schedule.action.availableMatrix"));
        feedback.showSnackbar(showingAvailableOnly
                ? I18n.tr("schedule.snackbar.showingAvailable")
                : I18n.tr("schedule.snackbar.showingAll"));
    }

    /** Shows an anchored menu; without a window (headless preview) it answers via snackbar. */
    private void showMenuBelow(Node anchor, M3Menu menu, String fallback) {
        if (anchor.getScene() == null || anchor.getScene().getWindow() == null) {
            feedback.showSnackbar(fallback);
            return;
        }
        menu.showBelow(anchor);
    }

    /**
     * Hands the selected CONFIRMED session to the Live Workout HUD through the owning shell
     * (the same openScreenViaRail pathway as the roster handoff, so the rail selection stays
     * on Schedule). Standalone previews answer with a snackbar.
     */
    public void onRunLive() {
        if (selectedSession == null) {
            feedback.showSnackbar(I18n.tr("schedule.snackbar.selectFirst"));
            return;
        }
        int sessionId = selectedSession.sessionId();
        if (viewRoot.getScene() == null
                || !(viewRoot.getScene().getRoot() instanceof javafx.scene.Parent sceneRoot)) {
            feedback.showSnackbar(I18n.tr("schedule.snackbar.runLiveWindow"));
            return;
        }
        Object shell = sceneRoot.getProperties().get(AppShellController.SHELL_CONTROLLER_KEY);
        if (shell instanceof AppShellController controller) {
            controller.openScreenViaRail("navSchedule", Screen.LIVE_WORKOUT_HUD,
                    hud -> {
                        if (hud instanceof LiveWorkoutController liveHud) {
                            liveHud.startSession(sessionId);
                        }
                    });
            return;
        }
        feedback.showSnackbar(I18n.tr("schedule.snackbar.runLiveWindow"));
    }

    public GridPane getAgendaGrid() { return agendaGrid; }
    public M3Button getBtnRunLive() { return btnRunLive; }
    public M3TextField getSearchTrainerField() { return searchTrainerField; }
    public ListView<String> getTrainerListView() { return trainerListView; }
    public Label getLblInspectorTitle() { return lblInspectorTitle; }
    public Label getLblSessionStatus() { return lblSessionStatus; }
    public Label getLblAthleteName() { return lblAthleteName; }
    public Label getLblCoachName() { return lblCoachName; }
    public Label getLblSessionTime() { return lblSessionTime; }
    public Label getLblPriceOrSub() { return lblPriceOrSub; }
    public M3DonutChart getSlotDonutChart() { return slotDonutChart; }
    public M3Timeline getSessionTimeline() { return sessionTimeline; }
    public M3Button getBtnConfirmAction() { return btnConfirmAction; }
    public M3Button getBtnCompleteAction() { return btnCompleteAction; }
    public M3Button getBtnNoShowAction() { return btnNoShowAction; }
    public M3Button getBtnCancelAction() { return btnCancelAction; }
    public M3SplitButton getActionSplitButton() { return actionSplitButton; }
    public M3IconButton getBtnPrevWeek() { return btnPrevWeek; }
    public Label getLblCurrentDateRange() { return lblCurrentDateRange; }
    public M3IconButton getBtnNextWeek() { return btnNextWeek; }
    public M3Button getBtnToday() { return btnToday; }
    public M3Button getBtnShowAvailableTrainers() { return btnShowAvailableTrainers; }
    public M3Chip getChipFilterConfirmed() { return chipFilterConfirmed; }
    public M3Chip getChipFilterRequested() { return chipFilterRequested; }
    public M3Chip getChipFilterCancelled() { return chipFilterCancelled; }
    public VBox getInspectorContainer() { return inspectorContainer; }
    public M3IconButton getBtnCloseInspector() { return btnCloseInspector; }
}
