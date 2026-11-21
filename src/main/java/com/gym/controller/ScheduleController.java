package com.gym.controller;

import com.gym.dao.CustomerDao;
import com.gym.dao.SessionDao;
import com.gym.dao.TrainerAvailabilityDao;
import com.gym.dao.TrainerDao;
import com.gym.model.AvailabilityStatus;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.Trainer;
import com.gym.model.TrainerAvailability;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.UiKit;
import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.button.M3SplitButton;
import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chart.M3DonutChart;
import io.m3fx.controls.chip.ChipVariant;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.data.M3Timeline;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.IconButtonVariant;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.core.theme.ColorRole;
import javafx.collections.FXCollections;
import javafx.application.Platform;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.RowConstraints;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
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
 * <p>The node tree is built in {@link #buildView()} — the programmatic replacement for the
 * former schedule.fxml: week navigation bar, coach rail, agenda matrix, session inspector.
 */
public class ScheduleController implements ScreenController {

    /** Day columns of the agenda matrix — the whole week, Mon through Sun. */
    private static final int DAY_COLUMNS = 7;
    private static final int FIRST_HOUR = 7;
    private static final int LAST_HOUR = 20;
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("EEE dd");
    private static final DateTimeFormatter RANGE_START_FMT = DateTimeFormatter.ofPattern("MMM dd");
    private static final DateTimeFormatter RANGE_END_FMT = DateTimeFormatter.ofPattern("MMM dd, yyyy");

    // ---- View fields (the former fx:id injections, now built by buildView) ----
    private StackPane viewRoot;
    private GridPane agendaGrid;
    private VBox topBarContainer;
    private HBox timeNavRow;
    private Label headerSubtitle;
    private HBox subtitleRow;
    /** Current width class of this screen; drives the header and agenda reflow. */
    private WindowSizeClass headerWidthClass = WindowSizeClass.EXPANDED;
    private M3TextField searchTrainerField;
    private ListView<String> trainerListView;
    private Label lblInspectorTitle;
    private Label lblSessionStatus;
    private Label lblAthleteName;
    private Label lblCoachName;
    private Label lblSessionTime;
    private Label lblPriceOrSub;
    private M3DonutChart slotDonutChart;
    private M3Timeline sessionTimeline;
    private M3Button btnConfirmAction;
    private M3Button btnCompleteAction;
    private M3Button btnNoShowAction;
    private M3Button btnCancelAction;
    private M3SplitButton actionSplitButton;
    private M3IconButton btnPrevWeek;
    private Label lblCurrentDateRange;
    private M3IconButton btnNextWeek;
    private M3Button btnToday;
    private M3Button btnShowAvailableTrainers;
    private M3Chip chipFilterConfirmed;
    private M3Chip chipFilterRequested;
    private M3Chip chipFilterCancelled;
    private VBox inspectorContainer;
    private M3IconButton btnCloseInspector;
    private M3Button btnRunLive;

    /** Start (Monday) of the week shown in the header; refreshed by the navigation buttons. */
    private LocalDate weekStart = LocalDate.now().with(DayOfWeek.MONDAY);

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

    /** Demo session cards currently on the agenda grid, in placement order. */
    private final List<M3Card> agendaCards = new ArrayList<>();

    /** The session currently loaded into the inspector, or null before the first click. */
    private SessionRecord selectedSession;

    /** Whether the coach rail currently shows only this week's available coaches. */
    private boolean showingAvailableOnly;

    /** Content host around the agenda: swaps loading/error states around DAO loads. */
    private StackPane contentHost;
    /** The scrollable agenda node, restored after loading/error states. */
    private javafx.scene.Node agendaView;

    /**
     * Builds the complete Schedule &amp; Timetable view and initializes all behavior. Same
     * ordering semantics the FXMLLoader used to provide: the node tree exists and every field is
     * assigned before the former {@code initialize()} work runs.
     */
    public ScheduleController() {
        // Top app bar & time navigation.
        M3TopAppBar topAppBar = new M3TopAppBar(I18n.tr("schedule.title"),
                io.m3fx.controls.appbar.TopAppBarVariant.SMALL);
        topAppBar.setNavigationIcon(M3Icon.symbol("arrow_back"));

        timeNavRow = new HBox(8);
        timeNavRow.setAlignment(Pos.CENTER_LEFT);
        timeNavRow.setPadding(new Insets(4, 16, 12, 24));
        btnPrevWeek = new M3IconButton(M3Icon.symbol("chevron_left"), IconButtonVariant.STANDARD);
        btnPrevWeek.setAccessibleText(I18n.tr("schedule.a11y.prevWeek"));
        btnPrevWeek.setOnAction(e -> onPrevWeek());
        lblCurrentDateRange = new Label("Oct 26 - Nov 01, 2026");
        lblCurrentDateRange.getStyleClass().add("m3-list-headline");
        // The date range never ellipsizes ("Nov 1…" in the 600px shots): its min is its full
        // text, so below expanded the controls row spills instead of squeezing the label.
        lblCurrentDateRange.setMinWidth(Region.USE_PREF_SIZE);
        btnNextWeek = new M3IconButton(M3Icon.symbol("chevron_right"), IconButtonVariant.STANDARD);
        btnNextWeek.setAccessibleText(I18n.tr("schedule.a11y.nextWeek"));
        btnNextWeek.setOnAction(e -> onNextWeek());
        btnToday = new M3Button(I18n.tr("schedule.action.today"), ButtonVariant.TONAL);
        btnToday.getStyleClass().add("m3-button-tonal");
        btnToday.setOnAction(e -> onToday());
        actionSplitButton = new M3SplitButton(I18n.tr("schedule.action.book"), ButtonVariant.FILLED, null);
        actionSplitButton.getStyleClass().add("m3-split-button-filled");
        actionSplitButton.setOnAction(e -> onBook());
        Region navSpacer = new Region();
        HBox.setHgrow(navSpacer, Priority.ALWAYS);
        // Inline subtitle (expanded widths); below expanded applyHeaderLayout() moves it onto
        // its own row so the time controls never squeeze it to "This week's ses…".
        headerSubtitle = styledLabel(I18n.tr("schedule.subtitle"), "m3-list-supporting");
        headerSubtitle.setWrapText(true);
        timeNavRow.getChildren().addAll(
                headerSubtitle,
                navSpacer,
                btnPrevWeek,
                lblCurrentDateRange,
                btnNextWeek,
                btnToday,
                new Separator(Orientation.VERTICAL),
                actionSplitButton);
        subtitleRow = new HBox();
        subtitleRow.setAlignment(Pos.CENTER_LEFT);
        subtitleRow.setPadding(new Insets(4, 16, 0, 24));
        subtitleRow.getChildren().add(headerSubtitle);

        topBarContainer = new VBox(8);
        topBarContainer.getStyleClass().add("top-bar-container");
        topBarContainer.getChildren().addAll(topAppBar, timeNavRow);

        // Left filter & resource rail.
        VBox filterRail = new VBox(16);
        filterRail.getStyleClass().add("filter-rail");
        filterRail.setMinWidth(210);
        filterRail.setPadding(new Insets(16));
        searchTrainerField = new M3TextField(I18n.tr("schedule.search.label"),
                io.m3fx.controls.textfield.TextFieldVariant.FILLED);
        // Compact rail copy: the previous prompt ("Search Coaches or Classes") and supporting
        // text ("Filters the coach roster below") ran past the 210px rail's inner width and
        // slivered with an ellipsis in the 600px shots.
        searchTrainerField.setSupportingText(I18n.tr("schedule.search.helper"));
        trainerListView = new ListView<>();
        VBox.setVgrow(trainerListView, Priority.ALWAYS);
        btnShowAvailableTrainers = new M3Button(I18n.tr("schedule.action.availableMatrix"),
                ButtonVariant.OUTLINED);
        btnShowAvailableTrainers.getStyleClass().add("m3-button-outlined");
        btnShowAvailableTrainers.setMaxWidth(Double.MAX_VALUE);
        btnShowAvailableTrainers.setOnAction(e -> showAvailableTrainers());
        filterRail.getChildren().addAll(
                searchTrainerField,
                styledLabel(I18n.tr("schedule.rail.title"), "m3-list-overline"),
                trainerListView,
                btnShowAvailableTrainers);

        // Center calendar matrix.
        VBox calendarPane = new VBox(8);
        calendarPane.getStyleClass().add("calendar-matrix-pane");
        calendarPane.setPadding(new Insets(12));
        FlowPane statusFilterStrip = new FlowPane(8, 4);
        chipFilterConfirmed = new M3Chip(I18n.tr("schedule.filter.confirmed"), ChipVariant.ASSIST);
        chipFilterConfirmed.setSelected(true);
        chipFilterRequested = new M3Chip(I18n.tr("schedule.filter.requested"), ChipVariant.ASSIST);
        chipFilterRequested.setSelected(true);
        chipFilterCancelled = new M3Chip(I18n.tr("schedule.filter.cancelled"), ChipVariant.ASSIST);
        chipFilterCancelled.setSelected(false);
        statusFilterStrip.getChildren().addAll(chipFilterConfirmed, chipFilterRequested, chipFilterCancelled);
        agendaGrid = new GridPane();
        agendaGrid.setHgap(8);
        agendaGrid.setVgap(8);
        agendaGrid.getStyleClass().add("agenda-grid-container");
        // Q4: fitToWidth(true) squeezed the seven day columns into any viewport and garbled
        // the day headers at compact widths (600px shots); even at expanded the viewport is
        // narrower than the columns' content width, so squeezing there re-truncated every
        // header and chip. The agenda therefore always keeps its column widths and scrolls
        // horizontally when they overrun the viewport, and the card labels wrap (set in
        // createSessionCard) so whatever width a column lands on never ellipsizes.
        ScrollPane agendaScroll = new ScrollPane(agendaGrid);
        agendaScroll.setFitToWidth(false);
        agendaScroll.setFitToHeight(false);
        agendaView = agendaScroll;
        // Content host so the real-data week load can swap the agenda for loading/error states.
        contentHost = new StackPane(agendaScroll);
        VBox.setVgrow(contentHost, Priority.ALWAYS);
        calendarPane.getChildren().addAll(statusFilterStrip, contentHost);

        // Right contextual inspector side sheet.
        inspectorContainer = new VBox(16);
        inspectorContainer.getStyleClass().add("sidesheet-surface");
        inspectorContainer.setMinWidth(280);
        inspectorContainer.setMaxWidth(380);
        inspectorContainer.setPadding(new Insets(20));

        HBox inspectorHeader = new HBox();
        inspectorHeader.setAlignment(Pos.CENTER_LEFT);
        lblInspectorTitle = new Label(I18n.tr("schedule.inspector.title"));
        lblInspectorTitle.getStyleClass().add("m3-list-headline");
        btnCloseInspector = new M3IconButton(M3Icon.symbol("close"), IconButtonVariant.STANDARD);
        btnCloseInspector.setAccessibleText(I18n.tr("schedule.a11y.closeInspector"));
        btnCloseInspector.setOnAction(e -> onCloseInspector());
        Region inspectorSpacer = new Region();
        HBox.setHgrow(inspectorSpacer, Priority.ALWAYS);
        inspectorHeader.getChildren().addAll(lblInspectorTitle, inspectorSpacer, btnCloseInspector);

        M3Card summaryCard = new M3Card(CardVariant.OUTLINED);
        summaryCard.getStyleClass().add("inspector-summary-card");
        VBox summaryContent = new VBox(10);
        summaryContent.setPadding(new Insets(14));
        lblSessionStatus = new Label(I18n.tr("schedule.status.confirmed"));
        lblSessionStatus.getStyleClass().add("badge-confirmed");
        lblAthleteName = new Label(I18n.tr("schedule.inspector.athlete", "John Doe"));
        lblAthleteName.getStyleClass().add("m3-list-headline");
        lblCoachName = new Label(I18n.tr("schedule.inspector.coach", "Marcus Vance"));
        lblCoachName.getStyleClass().add("m3-list-supporting");
        lblSessionTime = new Label(I18n.tr("schedule.inspector.time", "08:00", "09:00 AM", 60));
        lblSessionTime.getStyleClass().add("m3-list-supporting");
        lblPriceOrSub = new Label(I18n.tr("schedule.inspector.pricePlaceholder"));
        lblPriceOrSub.getStyleClass().add("m3-list-supporting");
        slotDonutChart = new M3DonutChart();
        slotDonutChart.setPrefSize(120, 120);
        summaryContent.getChildren().addAll(lblSessionStatus, lblAthleteName, lblCoachName,
                lblSessionTime, lblPriceOrSub, slotDonutChart);
        summaryCard.setContent(summaryContent);

        sessionTimeline = new M3Timeline();
        VBox.setVgrow(sessionTimeline, Priority.ALWAYS);

        VBox lifecycleButtons = new VBox(8);
        btnConfirmAction = new M3Button(I18n.tr("schedule.action.confirm"), ButtonVariant.FILLED);
        btnConfirmAction.getStyleClass().add("m3-button-filled");
        btnConfirmAction.setMaxWidth(Double.MAX_VALUE);
        btnConfirmAction.setOnAction(e -> onConfirmClick());
        btnCompleteAction = new M3Button(I18n.tr("schedule.action.complete"), ButtonVariant.TONAL);
        btnCompleteAction.getStyleClass().add("m3-button-tonal");
        btnCompleteAction.setMaxWidth(Double.MAX_VALUE);
        btnCompleteAction.setOnAction(e -> onCompleteClick());
        btnNoShowAction = new M3Button(I18n.tr("schedule.action.noShow"), ButtonVariant.OUTLINED);
        btnNoShowAction.getStyleClass().add("m3-button-outlined");
        btnNoShowAction.setMaxWidth(Double.MAX_VALUE);
        btnNoShowAction.setOnAction(e -> onNoShowClick());
        btnCancelAction = new M3Button(I18n.tr("schedule.action.cancel"), ButtonVariant.TEXT);
        btnCancelAction.getStyleClass().add("m3-button-text-danger");
        btnCancelAction.setMaxWidth(Double.MAX_VALUE);
        btnCancelAction.setOnAction(e -> onCancel());
        btnRunLive = new M3Button(I18n.tr("schedule.action.runLive"), ButtonVariant.FILLED);
        btnRunLive.getStyleClass().add("m3-button-filled");
        btnRunLive.setMaxWidth(Double.MAX_VALUE);
        btnRunLive.setOnAction(e -> onRunLive());
        lifecycleButtons.getChildren().addAll(btnConfirmAction, btnCompleteAction,
                btnNoShowAction, btnCancelAction, btnRunLive);

        inspectorContainer.getChildren().addAll(
                inspectorHeader,
                summaryCard,
                styledLabel(I18n.tr("schedule.inspector.auditTrail"), "m3-list-overline"),
                sessionTimeline,
                lifecycleButtons);

        SplitPane workspaceSplit = new SplitPane(filterRail, calendarPane, inspectorContainer);
        workspaceSplit.setDividerPositions(0.25, 0.72);

        BorderPane layout = new BorderPane();
        layout.setTop(topBarContainer);
        layout.setCenter(workspaceSplit);

        viewRoot = new StackPane();
        viewRoot.getStyleClass().add("schedule-root");
        viewRoot.getChildren().add(layout);


    // fx:id parity: every node the markup used to tag with fx:id keeps its JavaFX id, so
    // CSS #id selectors, Node.lookup("#..."), the cross-screen rail navigation
    // (findById("navCustomers") and friends) and the interaction tests keep working unchanged.
        agendaGrid.setId("agendaGrid");
        searchTrainerField.setId("searchTrainerField");
        trainerListView.setId("trainerListView");
        lblInspectorTitle.setId("lblInspectorTitle");
        lblSessionStatus.setId("lblSessionStatus");
        lblAthleteName.setId("lblAthleteName");
        lblCoachName.setId("lblCoachName");
        lblSessionTime.setId("lblSessionTime");
        lblPriceOrSub.setId("lblPriceOrSub");
        slotDonutChart.setId("slotDonutChart");
        sessionTimeline.setId("sessionTimeline");
        btnConfirmAction.setId("btnConfirmAction");
        btnCompleteAction.setId("btnCompleteAction");
        btnNoShowAction.setId("btnNoShowAction");
        btnCancelAction.setId("btnCancelAction");
        actionSplitButton.setId("actionSplitButton");
        btnPrevWeek.setId("btnPrevWeek");
        lblCurrentDateRange.setId("lblCurrentDateRange");
        btnNextWeek.setId("btnNextWeek");
        btnToday.setId("btnToday");
        btnShowAvailableTrainers.setId("btnShowAvailableTrainers");
        chipFilterConfirmed.setId("chipFilterConfirmed");
        chipFilterRequested.setId("chipFilterRequested");
        chipFilterCancelled.setId("chipFilterCancelled");
        inspectorContainer.setId("inspectorContainer");
        btnCloseInspector.setId("btnCloseInspector");
        installFeedbackLayer(agendaGrid);
        updateDateRangeLabel();
        wireStatusFilters();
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
        // The inspector is contextual: it starts collapsed so the agenda (this screen's primary
        // answer) gets the full width, and opens over the session the user clicks.
        collapseInspector();
        loadSchedule();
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
        chipFilterConfirmed.setOnAction(e -> applyAgendaFilter());
        chipFilterRequested.setOnAction(e -> applyAgendaFilter());
        chipFilterCancelled.setOnAction(e -> applyAgendaFilter());
    }

    /** Shows only the agenda cards whose status chip is selected; an empty result is reachable. */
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
    }

    private void updateDateRangeLabel() {
        lblCurrentDateRange.setText(RANGE_START_FMT.format(weekStart)
                + " - " + RANGE_END_FMT.format(weekStart.plusDays(6)));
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
        if (inspectorContainer.getParent() instanceof SplitPane split) {
            split.setDividerPositions(0.28);
        }
    }

    /** Reveals the inspector and rebalances the split to rail / agenda / inspector. */
    private void expandInspector() {
        inspectorContainer.setVisible(true);
        inspectorContainer.setManaged(true);
        if (inspectorContainer.getParent() instanceof SplitPane split) {
            split.setDividerPositions(0.25, 0.72);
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
                contentHost.getChildren().set(0, agendaView);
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
        collapseInspector();
        selectedSession = null;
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
        ColumnConstraints timeCol = new ColumnConstraints(64);
        // Day columns get an explicit 116px pref: content-driven prefs (the card's pref width
        // chain undercounts the card + content chrome by ~17px) squeezed the real text area
        // below its measured width and re-truncated every chip; 116 leaves ~70px of text after
        // the chrome — room for every chip line. Columns overrun the viewport below expanded+
        // (the Q4 horizontal-scroll decision).
        ColumnConstraints dayCol = new ColumnConstraints(116);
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
        for (int h = FIRST_HOUR; h <= LAST_HOUR; h++) {
            RowConstraints hourRow = new RowConstraints(56);
            hourRow.setMinHeight(Region.USE_PREF_SIZE);
            rows.add(hourRow);
        }
        agendaGrid.getRowConstraints().setAll(rows);

        for (int d = 0; d < DAY_COLUMNS; d++) {
            Label header = new Label(DAY_FMT.format(weekStart.plusDays(d)));
            header.getStyleClass().add("m3-list-headline");
            header.setWrapText(true);
            GridPane.setHalignment(header, HPos.CENTER);
            agendaGrid.add(header, d + 1, 0);
        }

        for (int h = FIRST_HOUR; h <= LAST_HOUR; h++) {
            Label time = new Label(String.format("%02d:00", h));
            time.getStyleClass().add("m3-list-overline");
            GridPane.setValignment(time, VPos.TOP);
            agendaGrid.add(time, 0, h - FIRST_HOUR + 1);
        }
        for (SessionRecord session : weekSessions) {
            int hour;
            try {
                hour = Integer.parseInt(session.start().substring(0, 2));
            } catch (RuntimeException e) {
                continue;
            }
            if (hour < FIRST_HOUR || hour > LAST_HOUR) {
                continue;
            }
            M3Card card = createSessionCard(session);
            agendaCards.add(card);
            agendaGrid.add(card, session.date().getDayOfWeek().getValue() - DayOfWeek.MONDAY.getValue() + 1,
                    hour - FIRST_HOUR + 1);
        }
        applyAgendaFilter();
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
        box.setPadding(new Insets(6));
        M3Card card = new M3Card(CardVariant.OUTLINED);
        card.setContent(box);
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

    /** Loads a real session into the inspector with rule-18-aware lifecycle buttons. */
    private void openInspector(SessionRecord session) {
        selectedSession = session;
        lblInspectorTitle.setText(I18n.tr("schedule.inspector.title"));
        lblSessionStatus.setText(statusLabel(session.status()));
        lblAthleteName.setText(I18n.tr("schedule.inspector.athlete", session.customerName()));
        lblCoachName.setText(I18n.tr("schedule.inspector.coach", session.trainerName()));
        LocalTime start = LocalTime.parse(session.start());
        lblSessionTime.setText(I18n.tr("schedule.inspector.time", session.start(),
                start.plusMinutes(session.durationMin()).toString(), session.durationMin()));
        lblPriceOrSub.setText(session.notes() == null || session.notes().isBlank()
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
                            DAY_FMT.format(LocalDate.parse(slot.getDate())), slot.getStartTime(),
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

    /**
     * The booking dialog: customer, coach and slot are already picked; the date/time and the
     * notes are editable. Submitting inserts the session through {@code SessionDao} with the
     * rule-1 status (CONFIRMED inside a slot or admin override, REQUESTED outside slots) and
     * the default 60-minute duration.
     */
    private void openBookingDialog(int customerId, int trainerId, SessionStatus target,
                                   Integer availabilityId, String date, String startTime) {
        M3TextField dateField = new M3TextField(I18n.tr("schedule.dialog.dateLabel"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        dateField.setSupportingText(I18n.tr("schedule.dialog.dateHint"));
        dateField.setText(date);
        M3TextField timeField = new M3TextField(I18n.tr("schedule.dialog.timeLabel"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        timeField.setSupportingText(I18n.tr("schedule.dialog.timeHint"));
        timeField.setText(startTime);
        M3TextField notesField = new M3TextField(I18n.tr("schedule.dialog.notesLabel"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        notesField.setSupportingText(I18n.tr("schedule.dialog.notesHint"));

        M3Button cancel = M3Button.text(I18n.tr("schedule.dialog.cancel"));
        M3Button book = M3Button.text(target == SessionStatus.REQUESTED
                ? I18n.tr("schedule.dialog.request") : I18n.tr("schedule.dialog.book"));
        M3Dialog dialog = M3Dialog.basic(target == SessionStatus.REQUESTED
                        ? I18n.tr("schedule.dialog.requestTitle")
                        : I18n.tr("schedule.dialog.bookTitle"),
                new VBox(10, dateField, timeField, notesField), cancel, book);
        dialog.setDefaultAction(book::activate);
        book.setOnAction(e -> {
            String bookingDate = dateField.getText() == null ? "" : dateField.getText().trim();
            String bookingTime = timeField.getText() == null ? "" : timeField.getText().trim();
            boolean dateOk = bookingDate.matches("\\d{4}-\\d{2}-\\d{2}");
            boolean timeOk = bookingTime.matches("\\d{2}:\\d{2}");
            dateField.setError(!dateOk);
            timeField.setError(!timeOk);
            if (!dateOk || !timeOk) {
                return;
            }
            dialog.hide();
            String notes = notesField.getText() == null ? "" : notesField.getText().trim();
            Data.submit(
                    () -> {
                        Session session = new Session(0, customerId, trainerId, bookingDate,
                                bookingTime, 60, target, availabilityId, null,
                                java.math.BigDecimal.ZERO, null,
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

    public void onSubscribe() {
        feedback.showSnackbar(I18n.tr("schedule.snackbar.subscribeDemo"));
    }

    public void onRenewSubscription() {
        feedback.showSnackbar(I18n.tr("schedule.snackbar.renewDemo"));
    }

    public void onCancelSubscription() {
        feedback.showSnackbar(I18n.tr("schedule.snackbar.cancelSubDemo"));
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

    public void showTrainerSlots(int trainerId) {
        feedback.showSnackbar(I18n.tr("schedule.snackbar.trainerSlots", trainerId));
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
