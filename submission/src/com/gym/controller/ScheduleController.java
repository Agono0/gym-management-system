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
import com.gym.model.StaffRole;
import com.gym.model.Trainer;
import com.gym.model.TrainerAvailability;
import com.gym.ui.Data;
import com.gym.ui.Dialogs;
import com.gym.ui.I18n;
import com.gym.ui.Money;
import com.gym.ui.SessionContext;
import com.gym.ui.UiKit;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.button.M3SplitButton;
import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.chip.ChipVariant;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chart.M3DonutChart;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.data.M3Timeline;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.IconButtonVariant;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.picker.M3DatePicker;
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
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ScheduleController implements ScreenController {

    private static final int DAY_COLUMNS = 7;
    private static final int MAX_RANGE_DAYS = 31;
    private static final int FIRST_HOUR = 7;
    private static final int LAST_HOUR = 20;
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

    @FXML private StackPane viewRoot;
    @FXML private GridPane agendaGrid;
    @FXML private VBox topBarContainer;
    @FXML private HBox timeNavRow;
    @FXML private Label headerSubtitle;
    @FXML private HBox subtitleRow;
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
    @FXML private Label lblSlotCapacity;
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
    @FXML private M3Button btnCustomRange;
    @FXML private M3Button btnShowAvailableTrainers;
    @FXML private M3Chip chipFilterConfirmed;
    @FXML private M3Chip chipFilterRequested;
    @FXML private M3Chip chipFilterCancelled;
    @FXML private VBox inspectorContainer;
    @FXML private SplitPane inspectorSplit;
    @FXML private M3IconButton btnCloseInspector;

    private LocalDate weekStart = LocalDate.now().with(DayOfWeek.MONDAY);
    private LocalDate rangeStart = weekStart;
    private LocalDate rangeEnd = weekStart.plusDays(DAY_COLUMNS - 1);
    private LocalDate[] captureWindow;
    private boolean rangeRenderComplete;

    private int firstHour = FIRST_HOUR;
    private int lastHour = LAST_HOUR;
    private VBox agendaEmptyState;
    private boolean syncingStatusFilters;

    private M3Overlay feedback;

    private record SessionRecord(int sessionId, LocalDate date, String start, int durationMin,
                                 String customerName, int trainerId, String trainerName,
                                 SessionStatus status, Integer availabilityId, Integer slotCap,
                                 int confirmedInSlot, String price, String notes) {
    }

    private record WeekSnapshot(List<SessionRecord> sessions, List<Trainer> trainers,
                                List<TrainerAvailability> slots,
                                List<Customer> bookableCustomers) {
    }

    private final List<SessionRecord> weekSessions = new ArrayList<>();
    private final List<Trainer> trainerRoster = new ArrayList<>();
    private final List<TrainerAvailability> weekSlots = new ArrayList<>();
    private final List<Customer> bookableCustomers = new ArrayList<>();

    private final List<M3Card> agendaCards = new ArrayList<>();
    private final List<Integer> coachRailIds = new ArrayList<>();
    private Integer coachFilterId;

    private SessionRecord selectedSession;

    private boolean showingAvailableOnly;

    @FXML private StackPane contentHost;
    @FXML private javafx.scene.Node agendaView;

    public ScheduleController() {
        viewRoot = FxmlSupport.load(this, "schedule");
        wireView();

        feedback = UiKit.installFeedback(viewRoot);
        updateDateRangeLabel();
        wireStatusFilters();
        collapseInspector();
        loadSchedule();
    }

    private void wireView() {
        btnPrevWeek.setOnAction(e -> onPrevWeek());
        btnNextWeek.setOnAction(e -> onNextWeek());
        btnToday.setOnAction(e -> onToday());
        btnCustomRange.setOnAction(e -> onCustomRange());
        actionSplitButton.setOnAction(e -> onBook());
        btnShowAvailableTrainers.setOnAction(e -> showAvailableTrainers());
        btnCloseInspector.setOnAction(e -> onCloseInspector());
        btnConfirmAction.setOnAction(e -> onConfirmClick());
        btnCompleteAction.setOnAction(e -> onCompleteClick());
        btnNoShowAction.setOnAction(e -> onNoShowClick());
        btnCancelAction.setOnAction(e -> onCancel());
        for (javafx.scene.Node control : new javafx.scene.Node[] {actionSplitButton,
                btnConfirmAction, btnCompleteAction, btnNoShowAction, btnCancelAction}) {
            com.gym.ui.PermissionGate.apply(control, com.gym.model.Permission.BOOKING_WRITE);
        }

        lblCurrentDateRange.setMinWidth(Region.USE_PREF_SIZE);
        clearInspector();

        headerSubtitle.getStyleClass().add("m3-list-supporting");
        subtitleRow.getChildren().add(headerSubtitle);

        wireCoachRailSearch();
        wireCoachRailFilter();
        applyHeaderLayout();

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


    private void wireCoachRailSearch() {
        searchTrainerField.getInput().textProperty().addListener((obs, o, query) ->
                applyCoachRail());
    }

    private void wireCoachRailFilter() {
        trainerListView.setOnMouseClicked(e -> toggleCoachFilter(
                trainerListView.getSelectionModel().getSelectedIndex()));
        trainerListView.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER
                    || e.getCode() == javafx.scene.input.KeyCode.SPACE) {
                toggleCoachFilter(trainerListView.getSelectionModel().getSelectedIndex());
                e.consume();
            }
        });
    }

    private void toggleCoachFilter(int railIndex) {
        if (railIndex < 0 || railIndex >= coachRailIds.size()) {
            return;
        }
        int trainerId = coachRailIds.get(railIndex);
        coachFilterId = coachFilterId != null && coachFilterId == trainerId ? null : trainerId;
        if (coachFilterId == null) {
            trainerListView.getSelectionModel().clearSelection();
        }
        applyAgendaFilter();
    }

    private void applyCoachRail() {
        String query = searchTrainerField.getInput().getText() == null
                ? "" : searchTrainerField.getInput().getText().trim().toLowerCase(Locale.ROOT);
        List<String> visible = new ArrayList<>();
        coachRailIds.clear();
        for (Trainer trainer : trainerRoster) {
            if (showingAvailableOnly && openSlotCount(trainer.getId()) == 0) {
                continue;
            }
            String summary = I18n.tr("schedule.rail.openSlots", trainer.getFullName()
                    .replaceFirst("(?i)^coach\\s+", ""), openSlotCount(trainer.getId()));
            String searchable = summary + " — " + displayValue(trainer.getSpecialization());
            if (query.isEmpty()
                    || searchable.toLowerCase(Locale.ROOT).contains(query)) {
                visible.add(summary);
                coachRailIds.add(trainer.getId());
            }
        }
        trainerListView.getItems().setAll(visible);
        trainerListView.getSelectionModel().clearSelection();
        if (coachFilterId != null) {
            int index = coachRailIds.indexOf(coachFilterId);
            if (index >= 0) {
                trainerListView.getSelectionModel().select(index);
            }
        }
    }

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
        return inRange(date, rangeStart, rangeEnd);
    }

    private int dayCount() {
        long days = java.time.temporal.ChronoUnit.DAYS.between(rangeStart, rangeEnd) + 1;
        return (int) Math.max(1, Math.min(MAX_RANGE_DAYS, days));
    }

    private void wireStatusFilters() {
        chipFilterConfirmed.setOnAction(e -> onStatusFilterChanged());
        chipFilterRequested.setOnAction(e -> onStatusFilterChanged());
        chipFilterCancelled.setOnAction(e -> onStatusFilterChanged());
    }

    private void onStatusFilterChanged() {
        if (!syncingStatusFilters) {
            applyAgendaFilter();
        }
    }

    private void applyAgendaFilter() {
        for (M3Card card : agendaCards) {
            Object status = card.getProperties().get("sessionStatus");
            Object trainer = card.getProperties().get("trainerId");
            boolean coachShown = coachFilterId == null
                    || (trainer instanceof Integer id && id.intValue() == coachFilterId);
            boolean show = coachShown && switch (String.valueOf(status)) {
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

    public void onCustomRange() {
        M3DatePicker fromField = new M3DatePicker(rangeStart);
        M3DatePicker toField = new M3DatePicker(rangeEnd);
        fromField.setMaxWidth(Double.MAX_VALUE);
        toField.setMaxWidth(Double.MAX_VALUE);
        M3Button cancel = M3Button.text(I18n.tr("schedule.dialog.cancel"));
        M3Button apply = M3Button.text(I18n.tr("schedule.range.apply"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("schedule.range.title"),
                new VBox(10,
                        new Label(I18n.tr("schedule.range.hint")),
                        new VBox(4, new Label(I18n.tr("schedule.range.from")), fromField),
                        new VBox(4, new Label(I18n.tr("schedule.range.to")), toField)),
                cancel, apply);
        dialog.setDefaultAction(apply::activate);
        cancel.setOnAction(e -> dialog.hide());
        apply.setOnAction(e -> {
            LocalDate start = fromField.getValue();
            LocalDate end = toField.getValue();
            if (start == null || end == null) {
                feedback.showStatus(I18n.tr("schedule.range.incomplete"));
                return;
            }
            if (java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1 > MAX_RANGE_DAYS) {
                feedback.showStatus(I18n.tr("schedule.range.tooLong", MAX_RANGE_DAYS));
                return;
            }
            dialog.hide();
            setRange(start, end);
        });
        Dialogs.show(feedback, dialog);
    }

    public void applyRangeForCapture(LocalDate start, LocalDate end) {
        captureWindow = new LocalDate[] {start, end};
        setRange(start, end);
    }

    public boolean agendaReadyForCapture() {
        if (!rangeRenderComplete) {
            return false;
        }
        if (captureWindow != null
                && (!rangeStart.equals(captureWindow[0]) || !rangeEnd.equals(captureWindow[1]))) {
            return false;
        }
        return agendaCards.stream().anyMatch(Node::isVisible);
    }

    public void showOnlyStatusForCapture(SessionStatus status) {
        if (status == SessionStatus.CANCELLED) {
            cancelFirstConfirmedForCapture();
        }
        syncingStatusFilters = true;
        try {
            chipFilterConfirmed.setSelected(status == SessionStatus.CONFIRMED);
            chipFilterRequested.setSelected(status == SessionStatus.REQUESTED);
            chipFilterCancelled.setSelected(status == SessionStatus.CANCELLED);
        } finally {
            syncingStatusFilters = false;
        }
        loadSchedule();
    }

    private void cancelFirstConfirmedForCapture() {
        for (SessionRecord record : weekSessions) {
            if (record.status() == SessionStatus.CANCELLED) {
                return;
            }
        }
        for (SessionRecord record : weekSessions) {
            if (record.status() != SessionStatus.CONFIRMED) {
                continue;
            }
            try {
                Session session = new SessionDao().findById(record.sessionId());
                if (session != null) {
                    session.setStatus(SessionStatus.CANCELLED);
                    session.setCancelReason(I18n.tr("schedule.filter.cancelled"));
                    new SessionDao().update(session);
                }
            } catch (com.gym.exception.DatabaseException
                     | com.gym.exception.ValidationException ex) {
                feedback.showStatus(String.valueOf(ex.getMessage()));
            }
            return;
        }
    }

    public void showAllStatuses() {
        coachFilterId = null;
        if (trainerListView != null) {
            trainerListView.getSelectionModel().clearSelection();
        }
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

    private void updateAgendaEmptyState() {
        if (!contentHost.getChildren().contains(agendaView)) {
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
            message = coachFilterId != null
                    ? I18n.tr("schedule.empty.coachFiltered")
                    : I18n.tr("schedule.empty.filtered");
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
        lblCurrentDateRange.setText(rangeStartFmt().format(rangeStart)
                + " - " + rangeEndFmt().format(rangeEnd));
    }

    public void onPrevWeek() {
        shiftRange(-dayCount());
    }

    public void onNextWeek() {
        shiftRange(dayCount());
    }

    public void onToday() {
        LocalDate monday = LocalDate.now().with(DayOfWeek.MONDAY);
        setRange(monday, monday.plusDays(DAY_COLUMNS - 1));
    }

    private void shiftRange(int days) {
        setRange(rangeStart.plusDays(days), rangeEnd.plusDays(days));
    }

    private void setRange(LocalDate start, LocalDate end) {
        LocalDate from = start == null ? LocalDate.now() : start;
        LocalDate to = end == null ? from.plusDays(DAY_COLUMNS - 1) : end;
        if (to.isBefore(from)) {
            LocalDate swap = from;
            from = to;
            to = swap;
        }
        if (java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1 > MAX_RANGE_DAYS) {
            to = from.plusDays(MAX_RANGE_DAYS - 1);
        }
        rangeStart = from;
        rangeEnd = to;
        weekStart = from.with(DayOfWeek.MONDAY);
        updateDateRangeLabel();
        loadSchedule();
    }

    private void collapseInspector() {
        inspectorContainer.setVisible(false);
        inspectorContainer.setManaged(false);
        if (inspectorSplit != null) {
            inspectorSplit.getItems().remove(inspectorContainer);
            inspectorSplit.setDividerPositions(0.28);
        }
    }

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

    private void loadSchedule() {
        rangeRenderComplete = false;
        Data.loadAsync(contentHost,
            () -> {
                Data.ensureReady();
                return buildWeekSnapshot(rangeStart, rangeEnd);
            },
            snapshot -> {
                contentHost.getChildren().setAll(agendaView);
                applyWeek(snapshot);
            },
            error -> contentHost.getChildren().setAll(UiKit.errorState(
                    error.getMessage() == null ? error.toString() : error.getMessage(),
                    this::loadSchedule)));
    }

    private WeekSnapshot buildWeekSnapshot(LocalDate start, LocalDate end) throws Exception {
        Data.ensureReady();
        LocalDate weekEnd = end;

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
                    || !inRange(LocalDate.parse(session.getDate()), start, weekEnd)) {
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
        rangeRenderComplete = true;
        clearInspector();
        collapseInspector();
        feedback.showStatus(I18n.tr("schedule.status.weekLoaded", weekSessions.size(),
                lblCurrentDateRange.getText()));
    }

    private void renderWeek() {
        agendaGrid.getChildren().clear();
        agendaCards.clear();
        computeHourRange();
        ColumnConstraints timeCol = new ColumnConstraints(64);
        ColumnConstraints dayCol = new ColumnConstraints();
        dayCol.setMinWidth(84);
        dayCol.setPrefWidth(112);
        dayCol.setHgrow(Priority.ALWAYS);
        List<ColumnConstraints> columns = new ArrayList<>();
        columns.add(timeCol);
        for (int d = 0; d < dayCount(); d++) {
            columns.add(dayCol);
        }
        agendaGrid.getColumnConstraints().setAll(columns);
        List<RowConstraints> rows = new ArrayList<>();
        rows.add(new RowConstraints(32));
        for (int h = firstHour; h <= lastHour; h++) {
            RowConstraints hourRow = new RowConstraints(56);
            final int hourOfRow = h;
            if (weekSessions.stream().anyMatch(sr -> sessionHour(sr) == hourOfRow)) {
                hourRow.setMinHeight(SESSION_ROW_MIN_HEIGHT);
            }
            rows.add(hourRow);
        }
        agendaGrid.getRowConstraints().setAll(rows);

        for (int d = 0; d < dayCount(); d++) {
            Label header = new Label(dayFmt().format(rangeStart.plusDays(d)));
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
            if (hour < 0 || hour > 23) {
                continue;
            }
            int column = (int) java.time.temporal.ChronoUnit.DAYS.between(rangeStart, session.date()) + 1;
            if (column < 1 || column > dayCount()) {
                continue;
            }
            M3Card card = createSessionCard(session);
            agendaCards.add(card);
            agendaGrid.add(card, column, hour - firstHour + 1);
        }
        applyAgendaFilter();
    }

    private static final double SESSION_ROW_MIN_HEIGHT = 100;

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

    private M3Card createSessionCard(SessionRecord session) {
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
        card.getProperties().put("trainerId", session.trainerId());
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

    private static String statusLabel(SessionStatus status) {
        return switch (status) {
            case REQUESTED -> I18n.tr("schedule.status.requested");
            case CONFIRMED -> I18n.tr("schedule.status.confirmed");
            case COMPLETED -> I18n.tr("schedule.status.completed");
            case NO_SHOW -> I18n.tr("schedule.status.noShow");
            case CANCELLED -> I18n.tr("schedule.status.cancelled");
        };
    }

    private static String chipStatusLabel(SessionStatus status) {
        return switch (status) {
            case REQUESTED -> I18n.tr("schedule.chip.requested");
            case CONFIRMED -> I18n.tr("schedule.chip.confirmed");
            case COMPLETED -> I18n.tr("schedule.chip.completed");
            case NO_SHOW -> I18n.tr("schedule.chip.noShow");
            case CANCELLED -> I18n.tr("schedule.chip.cancelled");
        };
    }

    static String compactName(String fullName) {
        String trimmed = fullName == null ? "" : fullName.trim();
        int space = trimmed.indexOf(' ');
        if (space <= 0 || space + 1 >= trimmed.length()) {
            return trimmed;
        }
        char next = trimmed.charAt(space + 1);
        if (!Character.isLetter(next)) {
            return trimmed;
        }
        if (!isLatinLetter(next)) {
            return trimmed.substring(0, space);
        }
        return trimmed.substring(0, space) + " " + Character.toUpperCase(next) + ".";
    }

    private static boolean isLatinLetter(char c) {
        return Character.isLetter(c) && Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN;
    }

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
        setLine(lblSlotCapacity, null);
        sessionTimeline.getItems().clear();
        com.gym.ui.PermissionGate.setDisabled(btnConfirmAction,
                com.gym.model.Permission.BOOKING_WRITE, true);
        com.gym.ui.PermissionGate.setDisabled(btnCompleteAction,
                com.gym.model.Permission.BOOKING_WRITE, true);
        com.gym.ui.PermissionGate.setDisabled(btnNoShowAction,
                com.gym.model.Permission.BOOKING_WRITE, true);
        com.gym.ui.PermissionGate.setDisabled(btnCancelAction,
                com.gym.model.Permission.BOOKING_WRITE, true);
    }

    private static void setLine(Label label, String text) {
        boolean hasText = text != null && !text.isBlank();
        label.setText(hasText ? text : "");
        label.setVisible(hasText);
        label.setManaged(hasText);
    }

    private static String priceLine(String price) {
        return I18n.tr("schedule.inspector.price",
                price == null || price.isBlank()
                        ? I18n.tr("schedule.inspector.notesNone")
                        : Money.currency() + " " + price);
    }

    private void openInspector(SessionRecord session) {
        selectedSession = session;
        lblInspectorTitle.setText(I18n.tr("schedule.inspector.title"));
        setLine(lblSessionStatus, statusLabel(session.status()));
        setLine(lblAthleteName, I18n.tr("schedule.inspector.athlete", session.customerName()));
        setLine(lblCoachName, I18n.tr("schedule.inspector.coach", session.trainerName()));
        LocalTime start = LocalTime.parse(session.start());
        setLine(lblSessionTime, I18n.tr("schedule.inspector.time", session.start(),
                start.plusMinutes(session.durationMin()).toString(), session.durationMin()));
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
            setLine(lblSlotCapacity, I18n.tr("schedule.inspector.slotCapacity",
                    session.confirmedInSlot(), slotCap));
        } else {
            slotDonutChart.setCenterHeadline("—");
            setLine(lblSlotCapacity, null);
        }
        sessionTimeline.getItems().clear();
        sessionTimeline.addItem(session.date().toString(), I18n.tr("schedule.timeline.booked"),
                I18n.tr("schedule.timeline.bookedDetail", session.start()),
                M3Timeline.Status.COMPLETED);
        sessionTimeline.addItem("—", I18n.tr("schedule.timeline.currentStatus"),
                statusLabel(session.status()),
                session.status() == SessionStatus.COMPLETED
                        ? M3Timeline.Status.COMPLETED : M3Timeline.Status.ACTIVE);
        com.gym.ui.PermissionGate.setDisabled(btnConfirmAction,
                com.gym.model.Permission.BOOKING_WRITE, session.status() != SessionStatus.REQUESTED);
        com.gym.ui.PermissionGate.setDisabled(btnCompleteAction,
                com.gym.model.Permission.BOOKING_WRITE, session.status() != SessionStatus.CONFIRMED);
        com.gym.ui.PermissionGate.setDisabled(btnNoShowAction,
                com.gym.model.Permission.BOOKING_WRITE, session.status() != SessionStatus.CONFIRMED);
        com.gym.ui.PermissionGate.setDisabled(btnCancelAction,
                com.gym.model.Permission.BOOKING_WRITE, session.status() != SessionStatus.CONFIRMED);
        expandInspector();
    }

    private void applyLifecycle(SessionStatus target, String successMessage) {
        if (selectedSession == null) {
            feedback.showStatus(I18n.tr("schedule.status.selectFirst"));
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
                    feedback.showStatus(I18n.tr("schedule.status.lifecycle", successMessage,
                            updated.getId(), statusLabel(updated.getStatus())));
                    loadSchedule();
                },
                error -> feedback.showStatus(
                        I18n.tr("schedule.status.updateError", error.getMessage())));
    }

    public void onBook() {
        M3Menu menu = new M3Menu();
        menu.item(I18n.tr("schedule.menu.bookInside"), () -> openSlotPickerDialog(null));
        menu.item(I18n.tr("schedule.menu.requestOutside"), () ->
                openTrainerPickerMenu(SessionStatus.REQUESTED, false));
        if (SessionContext.role() == StaffRole.ADMIN) {
            menu.item(I18n.tr("schedule.menu.reserve"), () ->
                    openTrainerPickerMenu(SessionStatus.CONFIRMED, false));
        }
        showMenuBelow(actionSplitButton, menu,
                I18n.tr("schedule.status.bookingStandalone"));
    }

    private static final double PICKER_WIDTH = 440;
    private static final double MEMBER_PICKER_WIDTH = 440;
    private static final int MEMBER_MATCH_LIMIT = 6;
    private M3TextField bookingMemberSearch;

    private record BookableSlot(int trainerId, String coach, LocalDate day, String start,
                                int slotId, int booked, int capacity) {
    }

    private List<BookableSlot> bookableSlots() {
        List<BookableSlot> open = new ArrayList<>();
        for (TrainerAvailability slot : weekSlots) {
            if (slot.getStatus() == AvailabilityStatus.CLOSED) {
                continue;
            }
            LocalDate day = LocalDate.parse(slot.getDate());
            if (!inRenderedWeek(day)) {
                continue;
            }
            int booked = 0;
            for (SessionRecord session : weekSessions) {
                if (session.availabilityId() != null && session.availabilityId() == slot.getId()
                        && session.status() == SessionStatus.CONFIRMED) {
                    booked++;
                }
            }
            if (booked >= slot.getMaxCustomers()) {
                continue;
            }
            open.add(new BookableSlot(slot.getTrainerId(), trainerName(slot.getTrainerId()), day,
                    slot.getStartTime(), slot.getId(), booked, slot.getMaxCustomers()));
        }
        return open;
    }

    private void openSlotPickerDialog(String typedSearch) {
        List<BookableSlot> open = bookableSlots();
        VBox body = new VBox(12);
        body.setId("slotPickerBody");
        body.setPrefWidth(PICKER_WIDTH);
        body.setMaxWidth(PICKER_WIDTH);
        M3Button cancel = M3Button.text(I18n.tr("availability.batch.cancel"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("schedule.action.book"), body, cancel);
        cancel.setOnAction(e -> dialog.hide());
        dialog.setDefaultAction(cancel::activate);
        if (open.isEmpty()) {
            Label none = new Label(I18n.tr("schedule.menu.noOpenSlots"));
            none.getStyleClass().add("body-medium");
            none.setWrapText(true);
            body.getChildren().add(none);
            Dialogs.show(feedback, dialog);
            return;
        }

        M3TextField search = new M3TextField(I18n.tr("schedule.book.search"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        search.setId("slotPickerSearch");
        if (typedSearch != null) {
            search.setText(typedSearch);
        }

        javafx.scene.layout.FlowPane coachRow = new javafx.scene.layout.FlowPane(8, 8);
        coachRow.setId("slotPickerCoaches");
        coachRow.setPrefWrapLength(PICKER_WIDTH - 16);
        javafx.scene.layout.FlowPane dayRow = new javafx.scene.layout.FlowPane(8, 8);
        dayRow.setId("slotPickerDays");
        dayRow.setPrefWrapLength(PICKER_WIDTH - 16);
        VBox rows = new VBox(6);
        rows.setId("slotPickerRows");
        ScrollPane scroller = new ScrollPane(rows);
        scroller.setId("slotPickerScroll");
        scroller.setFitToWidth(true);
        scroller.setPrefViewportWidth(PICKER_WIDTH - 16);
        scroller.setPrefHeight(260);
        scroller.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);

        Map<Integer, String> coaches = new LinkedHashMap<>();
        for (BookableSlot slot : open) {
            coaches.putIfAbsent(slot.trainerId(), slot.coach());
        }
        java.util.concurrent.atomic.AtomicReference<Integer> coach =
                new java.util.concurrent.atomic.AtomicReference<>(coaches.keySet().iterator().next());
        java.util.concurrent.atomic.AtomicReference<LocalDate> day =
                new java.util.concurrent.atomic.AtomicReference<>(null);

        Runnable[] render = new Runnable[1];
        Runnable renderDays = () -> {
            dayRow.getChildren().clear();
            ToggleGroup group = new ToggleGroup();
            java.util.List<LocalDate> days = new ArrayList<>();
            for (BookableSlot slot : open) {
                if (slot.trainerId() == coach.get() && !days.contains(slot.day())) {
                    days.add(slot.day());
                }
            }
            if (day.get() == null || !days.contains(day.get())) {
                day.set(days.isEmpty() ? null : days.get(0));
            }
            for (LocalDate candidate : days) {
                M3Chip chip = new M3Chip(dayFmt().format(candidate), ChipVariant.FILTER);
                chip.setSelected(candidate.equals(day.get()));
                chip.setToggleGroup(group);
                chip.setOnAction(e -> {
                    day.set(candidate);
                    render[0].run();
                });
                dayRow.getChildren().add(chip);
            }
        };
        render[0] = () -> {
            rows.getChildren().clear();
            String query = search.getText() == null ? "" : search.getText().trim().toLowerCase();
            for (BookableSlot slot : open) {
                if (slot.trainerId() != coach.get() || !slot.day().equals(day.get())) {
                    continue;
                }
                String line = I18n.tr("schedule.book.places",
                        I18n.isolate(String.valueOf(slot.booked())),
                        I18n.isolate(String.valueOf(slot.capacity())));
                if (!query.isEmpty()
                        && !(slot.start() + " " + slot.coach() + " " + line)
                                .toLowerCase(Locale.ROOT).contains(query)) {
                    continue;
                }
                Label time = new Label(slot.start());
                time.getStyleClass().add("title-medium");
                Label detail = new Label(slot.coach() + " · " + line);
                detail.getStyleClass().add("body-small");
                VBox row = new VBox(2, time, detail);
                row.setId("slotPickerRow" + slot.slotId());
                row.setMaxWidth(Double.MAX_VALUE);
                row.getStyleClass().add("slot-picker-row");
                row.setOnMouseClicked(clicked -> {
                    dialog.hide();
                    javafx.animation.PauseTransition handover =
                            new javafx.animation.PauseTransition(
                                    javafx.util.Duration.millis(220));
                    handover.setOnFinished(done -> openCustomerMenu(slot.trainerId(),
                            SessionStatus.CONFIRMED, slot.slotId(), slot.day().toString(),
                            slot.start()));
                    handover.play();
                });
                rows.getChildren().add(row);
            }
            if (rows.getChildren().isEmpty()) {
                Label empty = new Label(I18n.tr("table.noMatch"));
                empty.getStyleClass().add("body-small");
                rows.getChildren().add(empty);
            }
        };

        ToggleGroup coachGroup = new ToggleGroup();
        Map<Integer, M3Chip> coachChips = new LinkedHashMap<>();
        for (Map.Entry<Integer, String> entry : coaches.entrySet()) {
            M3Chip chip = new M3Chip(entry.getValue(), ChipVariant.FILTER);
            chip.setSelected(entry.getKey().equals(coach.get()));
            chip.setToggleGroup(coachGroup);
            chip.setOnAction(e -> {
                coach.set(entry.getKey());
                day.set(null);
                renderDays.run();
                render[0].run();
            });
            coachChips.put(entry.getKey(), chip);
            coachRow.getChildren().add(chip);
        }
        Runnable followTheSearch = () -> {
            String typed = search.getText() == null
                    ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
            if (typed.isEmpty()) {
                return;
            }
            for (Map.Entry<Integer, String> entry : coaches.entrySet()) {
                if (entry.getKey() != coach.get()
                        && entry.getValue().toLowerCase(Locale.ROOT).contains(typed)) {
                    coach.set(entry.getKey());
                    day.set(null);
                    coachChips.get(entry.getKey()).setSelected(true);
                    renderDays.run();
                    return;
                }
            }
        };
        search.textProperty().addListener((obs, was, now) -> {
            followTheSearch.run();
            render[0].run();
        });
        followTheSearch.run();
        renderDays.run();
        render[0].run();
        body.getChildren().addAll(coachRow, dayRow, search, scroller);
        Dialogs.show(feedback, dialog);
    }

    public void openSlotPickerForCapture(String query) {
        openSlotPickerWhenLoaded(query == null || query.isBlank() ? null : query, 0);
    }

    private void openSlotPickerWhenLoaded(String query, int attempt) {
        if (weekSlots.isEmpty() && attempt < 60) {
            Platform.runLater(() -> openSlotPickerWhenLoaded(query, attempt + 1));
            return;
        }
        openSlotPickerDialog(query);
    }

    private void openTrainerPickerMenu(SessionStatus target, boolean useSlot) {
        M3Menu menu = new M3Menu();
        if (trainerRoster.isEmpty()) {
            menu.item(I18n.tr("schedule.menu.noCoaches"), () -> { });
        }
        for (Trainer trainer : trainerRoster) {
            menu.item(trainer.getFullName() + " — " + displayValue(trainer.getSpecialization()),
                    () -> openCustomerMenu(trainer.getId(), target, null,
                            rangeStart.plusDays(1).toString(), "10:00"));
        }
        showMenuBelow(actionSplitButton, menu, I18n.tr("schedule.status.bookingWindow"));
    }

    private void openCustomerMenu(int trainerId, SessionStatus target, Integer availabilityId,
                                  String date, String startTime) {
        M3TextField search = new M3TextField(I18n.tr("membership.picker.prompt"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        search.setId("bookingMemberSearch");
        M3IconButton clear = new M3IconButton(M3Icon.symbol("close"),
                IconButtonVariant.STANDARD);
        clear.setId("bookingMemberClear");
        HBox fieldRow = new HBox(8, search, clear);
        fieldRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(search, Priority.ALWAYS);
        clear.setOnAction(e -> {
            search.setText("");
            search.getInput().requestFocus();
        });

        VBox matches = new VBox(6);
        matches.setId("bookingMemberMatches");
        ScrollPane scroller = new ScrollPane(matches);
        scroller.setId("bookingMemberScroll");
        scroller.setFitToWidth(true);
        scroller.setPrefViewportWidth(MEMBER_PICKER_WIDTH - 16);
        scroller.setPrefHeight(240);
        scroller.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);

        VBox body = new VBox(12, fieldRow, scroller);
        body.setId("bookingMemberBody");
        body.setPrefWidth(MEMBER_PICKER_WIDTH);
        body.setMaxWidth(MEMBER_PICKER_WIDTH);
        M3Button cancel = M3Button.text(I18n.tr("availability.batch.cancel"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("schedule.dialog.bookTitle"), body, cancel);
        cancel.setOnAction(e -> dialog.hide());
        dialog.setDefaultAction(cancel::activate);

        java.util.List<Customer> listed = new ArrayList<>();
        java.util.concurrent.atomic.AtomicInteger highlighted =
                new java.util.concurrent.atomic.AtomicInteger(-1);

        Runnable render = () -> {
            matches.getChildren().clear();
            listed.clear();
            highlighted.set(-1);
            String typed = search.getText() == null ? "" : search.getText().trim();
            listed.addAll(matchingMembers(typed));
            for (int i = 0; i < listed.size(); i++) {
                Customer customer = listed.get(i);
                Label name = new Label(customer.getFullName());
                name.getStyleClass().add("body-medium");
                Label phone = new Label(customer.getPhone() == null ? "" : customer.getPhone());
                phone.getStyleClass().add("body-small");
                VBox row = new VBox(2, name, phone);
                row.setId("bookingMemberRow" + customer.getId());
                row.getStyleClass().add("slot-picker-row");
                row.setMaxWidth(Double.MAX_VALUE);
                int index = i;
                row.setOnMouseClicked(clicked -> {
                    highlighted.set(index);
                    pickMember(dialog, customer, trainerId, target, availabilityId, date, startTime);
                });
                matches.getChildren().add(row);
            }
            if (listed.isEmpty()) {
                Label empty = new Label(I18n.tr("table.noMatch"));
                empty.getStyleClass().add("body-small");
                matches.getChildren().add(empty);
            }
        };

        Runnable highlight = () -> {
            int at = highlighted.get();
            for (int i = 0; i < matches.getChildren().size(); i++) {
                Node row = matches.getChildren().get(i);
                row.getStyleClass().remove("typeahead-row-highlighted");
                if (i == at) {
                    row.getStyleClass().add("typeahead-row-highlighted");
                }
            }
        };

        search.textProperty().addListener((obs, was, now) -> render.run());
        search.getInput().addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            KeyCode code = event.getCode();
            if (code == KeyCode.DOWN || code == KeyCode.UP) {
                if (!listed.isEmpty()) {
                    int next = highlighted.get() + (code == KeyCode.DOWN ? 1 : -1);
                    highlighted.set(Math.max(0, Math.min(listed.size() - 1, next)));
                    highlight.run();
                }
                event.consume();
            } else if (code == KeyCode.ENTER) {
                int at = highlighted.get();
                if (at < 0 && !listed.isEmpty()) {
                    at = 0;
                }
                if (at >= 0 && at < listed.size()) {
                    pickMember(dialog, listed.get(at), trainerId, target, availabilityId,
                            date, startTime);
                }
                event.consume();
            }
        });
        render.run();
        bookingMemberSearch = search;
        Dialogs.show(feedback, dialog);
    }

    private java.util.List<Customer> matchingMembers(String typed) {
        java.util.List<Customer> found = new ArrayList<>();
        String lowered = typed == null ? "" : typed.trim().toLowerCase(Locale.ROOT);
        String digits = lowered.replaceAll("[^0-9]", "");
        for (Customer customer : bookableCustomers) {
            String name = customer.getFullName() == null ? "" : customer.getFullName();
            String phone = customer.getPhone() == null ? "" : customer.getPhone();
            boolean hit = lowered.isEmpty()
                    || name.toLowerCase(Locale.ROOT).contains(lowered)
                    || (!digits.isEmpty() && phone.replaceAll("[^0-9]", "").contains(digits));
            if (hit) {
                found.add(customer);
            }
            if (found.size() >= MEMBER_MATCH_LIMIT) {
                break;
            }
        }
        return found;
    }

    private void pickMember(M3Dialog dialog, Customer customer, int trainerId,
                            SessionStatus target, Integer availabilityId, String date,
                            String startTime) {
        dialog.hide();
        javafx.animation.PauseTransition handover =
                new javafx.animation.PauseTransition(javafx.util.Duration.millis(220));
        handover.setOnFinished(done -> openBookingDialog(customer.getId(), trainerId, target,
                availabilityId, date, startTime));
        handover.play();
    }

    public void openMemberStepForCapture(String query) {
        openMemberStepWhenLoaded(query, 0);
    }

    private void openMemberStepWhenLoaded(String query, int attempt) {
        if (weekSlots.isEmpty() && attempt < 60) {
            Platform.runLater(() -> openMemberStepWhenLoaded(query, attempt + 1));
            return;
        }
        List<BookableSlot> open = bookableSlots();
        if (open.isEmpty()) {
            return;
        }
        BookableSlot slot = open.get(0);
        openCustomerMenu(slot.trainerId(), SessionStatus.CONFIRMED, slot.slotId(),
                slot.day().toString(), slot.start());
        if (query != null && !query.isBlank() && bookingMemberSearch != null) {
            bookingMemberSearch.setText(query);
        }
    }

    private static int parseDuration(String text) {
        try {
            return Integer.parseInt(text == null ? "" : text.trim());
        } catch (NumberFormatException notANumber) {
            return -1;
        }
    }

    private static BigDecimal parsePrice(String text) {
        try {
            BigDecimal price = new BigDecimal(text == null ? "" : text.trim());
            return price.compareTo(BigDecimal.ZERO) < 0 || price.stripTrailingZeros().scale() > 2
                    ? null : price;
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    private BigDecimal trainerRate(int trainerId) {
        for (Trainer trainer : trainerRoster) {
            if (trainer.getId() == trainerId && trainer.getHourlyRate() != null) {
                return trainer.getHourlyRate();
            }
        }
        return null;
    }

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

    private void openBookingDialog(int customerId, int trainerId, SessionStatus target,
                                   Integer availabilityId, String date, String startTime) {
        M3TextField dateField = new M3TextField(I18n.tr("schedule.dialog.dateLabel"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        dateField.setId("bookingDateField");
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
        M3TextField durationField = new M3TextField(I18n.tr("schedule.dialog.durationLabel"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        durationField.setSupportingText(I18n.tr("schedule.dialog.durationHint"));
        durationField.setText(Integer.toString(slotDuration(availabilityId)));
        durationField.setDisable(availabilityId != null);
        M3TextField priceField = new M3TextField(I18n.tr("schedule.dialog.priceLabel"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        priceField.setSupportingText(I18n.tr("schedule.dialog.priceHint"));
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
                        feedback.showStatus(I18n.tr("schedule.status.booked",
                                target == SessionStatus.REQUESTED
                                        ? I18n.tr("schedule.toast.requested")
                                        : I18n.tr("schedule.toast.booked"),
                                inserted.getId(), inserted.getDate(), inserted.getStartTime()));
                        loadSchedule();
                    },
                    error -> feedback.showStatus(
                            I18n.tr("schedule.status.bookError", error.getMessage())));
        });
        cancel.setOnAction(e -> dialog.hide());
        Dialogs.show(feedback, dialog);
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
        if (SessionContext.role() != StaffRole.ADMIN) {
            feedback.showStatus(I18n.tr("rule16.status.adminOnly"));
            return;
        }
        openTrainerPickerMenu(SessionStatus.CONFIRMED, false);
    }

    public void onCancel() {
        SessionRecord session = selectedSession;
        if (session == null) {
            feedback.showStatus(I18n.tr("schedule.status.selectFirst"));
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
                        feedback.showStatus(I18n.tr("schedule.status.cancelledNotice", verdict));
                        loadSchedule();
                    },
                    error -> feedback.showStatus(
                            I18n.tr("schedule.status.cancelError", error.getMessage())));
        });
        Dialogs.show(feedback, dialog, Dialogs.Dismiss.EXPLICIT);
    }

    public void showAvailableTrainers() {
        showingAvailableOnly = !showingAvailableOnly;
        applyCoachRail();
        btnShowAvailableTrainers.setText(showingAvailableOnly
                ? I18n.tr("schedule.action.showAll")
                : I18n.tr("schedule.action.availableMatrix"));
        feedback.showStatus(showingAvailableOnly
                ? I18n.tr("schedule.status.showingAvailable")
                : I18n.tr("schedule.status.showingAll"));
    }

    private void showMenuBelow(Node anchor, M3Menu menu, String fallback) {
        if (anchor.getScene() == null || anchor.getScene().getWindow() == null) {
            feedback.showStatus(fallback);
            return;
        }
        menu.showBelow(anchor);
    }

    public GridPane getAgendaGrid() { return agendaGrid; }
    public M3TextField getSearchTrainerField() { return searchTrainerField; }
    public ListView<String> getTrainerListView() { return trainerListView; }
    public Label getLblInspectorTitle() { return lblInspectorTitle; }
    public Label getLblSessionStatus() { return lblSessionStatus; }
    public Label getLblAthleteName() { return lblAthleteName; }
    public Label getLblCoachName() { return lblCoachName; }
    public Label getLblSessionTime() { return lblSessionTime; }
    public Label getLblPriceOrSub() { return lblPriceOrSub; }
    public M3DonutChart getSlotDonutChart() { return slotDonutChart; }
    public Label getLblSlotCapacity() { return lblSlotCapacity; }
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
