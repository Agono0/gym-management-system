package com.gym.controller;

import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.button.M3ButtonGroup;
import io.m3fx.controls.button.M3SplitButton;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chart.M3ActivityCalendar;
import io.m3fx.controls.chart.M3Heatmap;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.selection.M3Switch;
import io.m3fx.controls.sheet.M3BottomSheet;
import io.m3fx.controls.textfield.M3TextField;

import com.gym.dao.SessionDao;
import com.gym.dao.TrainerAvailabilityDao;
import com.gym.dao.TrainerDao;
import com.gym.model.AvailabilityStatus;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.Trainer;
import com.gym.model.TrainerAvailability;
import com.gym.ui.Data;
import com.gym.ui.Dialogs;
import com.gym.ui.I18n;
import com.gym.ui.UiKit;

import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Trainer scheduling: the hours a coach works, as a short choice rather than a control panel.
 *
 * <p>Setting availability is one decision - which day, how many customers an hour, publish - and
 * editing an existing hour is the same sheet with the day already filled in, plus Save and Delete
 * on the same surface. The week grid above stays as the picture of the week, not as the place the
 * editing happens.
 */
public class AvailabilityController implements ScreenController {

    private static final int DENSITY_FIRST_HOUR = 6;
    private static final int DENSITY_HOURS = 16;

    /**
     * What an hour with published places but no bookings is drawn as, so the grid can tell it
     * apart from an hour nobody published. Booked hours are drawn by how full they are.
     */
    private static final double PUBLISHED_FLOOR = 0.12;

    private static final int[] CAP_OPTIONS = {2, 4, 6, 8, 10};

    private static final DateTimeFormatter TYPED_DATE = DateTimeFormatter.ofPattern("uuuu-M-d");
    private static final DateTimeFormatter TYPED_TIME = DateTimeFormatter.ofPattern("H:mm");

    @FXML private StackPane viewRoot;
    @FXML private M3TopAppBar topAppBar;
    @FXML private StackPane controlStrip;
    @FXML private M3SplitButton btnCoachSelector;
    @FXML private M3IconButton btnPrevWeek;
    @FXML private Label lblDateRange;
    @FXML private M3IconButton btnNextWeek;
    @FXML private M3Button btnToday;
    @FXML private M3Button btnPublishHours;
    @FXML private M3Button btnPublishHoursCard;
    @FXML private M3Card cardDensityBanner;
    @FXML private Label lblDensityHeadline;
    @FXML private Label lblDensityStats;
    @FXML private M3Heatmap heatmapDensity;
    @FXML private Label lblHoursCount;
    @FXML private VBox hoursList;
    @FXML private VBox emptyWeekState;
    @FXML private M3Button emptyWeekAction;
    @FXML private M3TextField txtHoursSearch;
    @FXML private M3IconButton btnClearHoursSearch;
    @FXML private VBox emptySearchState;
    @FXML private M3ActivityCalendar calendarGrid;
    @FXML private ScrollPane pageScroll;
    @FXML private StackPane contentHost;
    @FXML private Node workspaceView;
    @FXML private M3IconButton btnNavBack;

    @FXML private M3BottomSheet sheet;
    @FXML private Label lblSheetTitle;
    @FXML private Label lblSheetSubtitle;
    @FXML private VBox daySection;
    @FXML private HBox dayChipHost;
    @FXML private VBox windowSection;
    @FXML private M3TextField txtStartTime;
    @FXML private M3TextField txtEndTime;
    @FXML private HBox capChipHost;
    @FXML private HBox statusSection;
    @FXML private M3Switch switchSlotOpen;
    @FXML private Label lblStatusValue;
    @FXML private Label lblSheetValidation;
    @FXML private M3Button btnSheetDelete;
    @FXML private M3Button btnSheetCancel;
    @FXML private M3Button btnSheetSave;
    @FXML private M3IconButton btnSheetClose;
    @FXML private M3TextField txtHourSearch;
    @FXML private Label lblHourPickTarget;
    @FXML private FlowPane hourPickHost;

    private M3Overlay feedback;
    private M3ButtonGroup dayChips;
    private M3ButtonGroup capChips;

    private LocalDate weekStart = LocalDate.now().with(DayOfWeek.MONDAY);
    private final List<Trainer> trainerRoster = new ArrayList<>();
    private int selectedTrainerId = -1;
    private final List<TrainerAvailability> weekSlots = new ArrayList<>();
    private final Map<Integer, Integer> confirmedBySlot = new HashMap<>();
    private TrainerAvailability editing;
    private String hoursQuery = "";
    private boolean pickingEnd;

    public AvailabilityController() {
        viewRoot = FxmlSupport.load(this, "availability");
        wireView();
        feedback = UiKit.installFeedback(viewRoot);
        wireCoachSelector();
        loadSchedule();
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }

    private void wireView() {
        topAppBar.setId("topAppBar");
        controlStrip.setId("controlStrip");
        btnCoachSelector.setId("btnCoachSelector");
        btnPrevWeek.setId("btnPrevWeek");
        lblDateRange.setId("lblDateRange");
        btnNextWeek.setId("btnNextWeek");
        btnToday.setId("btnToday");
        btnPublishHours.setId("btnPublishHours");
        btnPublishHoursCard.setId("btnPublishHoursCard");
        cardDensityBanner.setId("cardDensityBanner");
        lblDensityHeadline.setId("lblDensityHeadline");
        lblDensityStats.setId("lblDensityStats");
        heatmapDensity.setId("heatmapDensity");
        hoursList.setId("hoursList");
        lblHoursCount.setId("lblHoursCount");
        emptyWeekState.setId("emptyWeekState");
        emptyWeekAction.setId("emptyWeekAction");
        txtHoursSearch.setId("txtHoursSearch");
        btnClearHoursSearch.setId("btnClearHoursSearch");
        emptySearchState.setId("emptySearchState");
        txtHourSearch.setId("txtHourSearch");
        lblHourPickTarget.setId("lblHourPickTarget");
        hourPickHost.setId("hourPickHost");
        calendarGrid.setId("calendarGrid");
        sheet.setId("bottomSheetBatchPublish");
        lblSheetTitle.setId("lblSheetTitle");
        lblSheetValidation.setId("lblBatchValidation");
        txtStartTime.setId("txtBatchStartTime");
        txtEndTime.setId("txtBatchEndTime");
        btnSheetSave.setId("btnConfirmBatchPublish");
        btnSheetDelete.setId("btnDeleteSlot");
        btnSheetCancel.setId("btnCancelBatch");
        btnSheetClose.setId("btnCloseBottomSheet");

        btnNavBack.setOnAction(e -> onNavigateBack());
        btnPrevWeek.setOnAction(e -> onPrevWeek());
        btnNextWeek.setOnAction(e -> onNextWeek());
        btnToday.setOnAction(e -> onToday());
        btnPublishHours.setOnAction(e -> openCreate());
        btnPublishHoursCard.setOnAction(e -> openCreate());
        emptyWeekAction.setOnAction(e -> openCreate());
        btnSheetClose.setOnAction(e -> closeSheet());
        btnSheetCancel.setOnAction(e -> closeSheet());
        btnSheetSave.setOnAction(e -> onSaveSheet());
        btnSheetDelete.setOnAction(e -> onDeleteSlot());
        switchSlotOpen.selectedProperty().addListener((obs, was, now) -> refreshStatusWord());

        for (Node control : new Node[] {btnPublishHours, btnPublishHoursCard, emptyWeekAction,
                btnSheetSave, btnSheetDelete, switchSlotOpen}) {
            com.gym.ui.PermissionGate.apply(control, com.gym.model.Permission.AVAILABILITY_WRITE);
        }
        txtHoursSearch.textProperty().addListener((obs, was, now) -> {
            hoursQuery = now == null ? "" : now.trim();
            refreshSearchChrome();
            rebuildHoursList();
        });
        txtHoursSearch.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                clearHoursSearch();
                e.consume();
            }
        });
        btnClearHoursSearch.setOnAction(e -> clearHoursSearch());
        txtHourSearch.textProperty().addListener((obs, was, now) -> filterHourChips(now));
        buildDayChips();
        buildCapChips();
        buildHourChips();
        javafx.application.Platform.runLater(txtHoursSearch::requestFocus);
    }

    private void wireCoachSelector() {
        M3Menu coachMenu = new M3Menu();
        if (trainerRoster.isEmpty()) {
            coachMenu.item(I18n.tr("availability.menu.noCoaches"), () -> { });
        }
        for (Trainer trainer : trainerRoster) {
            long id = trainer.getId();
            coachMenu.item(coachLabel(trainer), () -> selectCoach((int) id));
        }
        btnCoachSelector.setMenu(coachMenu);
    }

    public void focusCoach(int trainerId) {
        if (trainerId <= 0) {
            return;
        }
        selectedTrainerId = trainerId;
        for (Trainer trainer : trainerRoster) {
            if (trainer.getId() == trainerId) {
                btnCoachSelector.setText(coachLabel(trainer));
                break;
            }
        }
        loadSchedule();
    }

    private void selectCoach(int trainerId) {
        selectedTrainerId = trainerId;
        for (Trainer trainer : trainerRoster) {
            if (trainer.getId() == trainerId) {
                btnCoachSelector.setText(coachLabel(trainer));
            }
        }
        loadSchedule();
    }

    private static String coachLabel(Trainer trainer) {
        return trainer.getFullName() + " " + I18n.isolate("(#" + trainer.getId() + ")");
    }

    private static String slotCapCopy(int customers) {
        return I18n.countCopy("availability.slot.capAthletes.one",
                "availability.slot.capAthletes.few", "availability.slot.capAthletes", customers);
    }

    private List<String> dayLabels() {
        return List.of(I18n.tr("availability.day.mon"), I18n.tr("availability.day.tue"),
                I18n.tr("availability.day.wed"), I18n.tr("availability.day.thu"),
                I18n.tr("availability.day.fri"), I18n.tr("availability.day.sat"),
                I18n.tr("availability.day.sun"));
    }

    // ---------------------------------------------------------------- loading

    private void loadSchedule() {
        // The query runs on a worker thread, so it must ask for the coach this pass was started
        // for, not whatever selectedTrainerId holds by the time the worker runs. The first pass of
        // a fresh screen starts before any coach is chosen (id -1) and therefore finds nothing; the
        // success callback re-runs the load once a coach is picked.
        final int queriedTrainerId = selectedTrainerId;
        Data.loadAsync(contentHost,
            () -> {
                Data.ensureReady();
                LocalDate weekEnd = weekStart.plusDays(6);
                List<TrainerAvailability> slots = new ArrayList<>();
                Map<Integer, Integer> confirmed = new HashMap<>();
                if (queriedTrainerId > 0) {
                    for (TrainerAvailability slot :
                            new TrainerAvailabilityDao().findByTrainerId(queriedTrainerId)) {
                        if (slot.getDate() == null || slot.getDate().isBlank()) {
                            continue;
                        }
                        LocalDate date = LocalDate.parse(slot.getDate());
                        if (date.isBefore(weekStart) || date.isAfter(weekEnd)) {
                            continue;
                        }
                        slots.add(slot);
                    }
                }
                Map<LocalDate, Integer> confirmedByDate = new HashMap<>();
                for (Session session : new SessionDao().findAll()) {
                    if (session.getStatus() != SessionStatus.CONFIRMED) {
                        continue;
                    }
                    if (session.getAvailabilityId() != null) {
                        confirmed.merge(session.getAvailabilityId(), 1, Integer::sum);
                    }
                    if (session.getDate() != null && !session.getDate().isBlank()) {
                        confirmedByDate.merge(LocalDate.parse(session.getDate()), 1, Integer::sum);
                    }
                }
                List<Trainer> trainers = new TrainerDao().findAll();
                return new Object[] {slots, confirmed, trainers, confirmedByDate};
            },
            read -> {
                contentHost.getChildren().set(0, workspaceView);
                weekSlots.clear();
                @SuppressWarnings("unchecked")
                List<TrainerAvailability> slots = (List<TrainerAvailability>) read[0];
                weekSlots.addAll(slots);
                confirmedBySlot.clear();
                confirmedBySlot.putAll((Map<Integer, Integer>) read[1]);
                @SuppressWarnings("unchecked")
                Map<LocalDate, Integer> confirmedByDate = (Map<LocalDate, Integer>) read[3];
                trainerRoster.clear();
                trainerRoster.addAll((List<Trainer>) read[2]);
                if (selectedTrainerId <= 0 && !trainerRoster.isEmpty()) {
                    selectedTrainerId = trainerRoster.get(0).getId();
                    if (queriedTrainerId <= 0) {
                        // This pass asked for coach -1 and got an empty week. Now that the roster
                        // has picked the coach it opens on, ask again for that coach.
                        loadSchedule();
                        return;
                    }
                }
                for (Trainer trainer : trainerRoster) {
                    if (trainer.getId() == selectedTrainerId) {
                        btnCoachSelector.setText(coachLabel(trainer));
                    }
                }
                wireCoachSelector();
                refreshWeekView();
                populateActivityCalendar(confirmedByDate);
            },
            error -> contentHost.getChildren().setAll(UiKit.errorState(
                    error.getMessage() == null ? error.toString() : error.getMessage(),
                    this::loadSchedule)));
    }

    private int confirmedInSlot(int availabilityId) {
        return confirmedBySlot.getOrDefault(availabilityId, 0);
    }

    private List<TrainerAvailability> sortedWeekSlots() {
        List<TrainerAvailability> sorted = new ArrayList<>(weekSlots);
        sorted.sort((a, b) -> {
            int byDate = a.getDate().compareTo(b.getDate());
            return byDate != 0 ? byDate : a.getStartTime().compareTo(b.getStartTime());
        });
        return sorted;
    }

    private void populateActivityCalendar(Map<LocalDate, Integer> confirmedByDate) {
        int year = calendarGrid.getYear();
        Map<LocalDate, Integer> yearCounts = new HashMap<>();
        for (Map.Entry<LocalDate, Integer> entry : confirmedByDate.entrySet()) {
            LocalDate date = entry.getKey();
            if (date != null && date.getYear() == year) {
                yearCounts.put(date, Math.min(9, Math.max(0, entry.getValue())));
            }
        }
        calendarGrid.setActivities(yearCounts);
    }

    // ---------------------------------------------------------------- week view

    private void refreshWeekView() {
        int weekNumber = weekStart.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear());
        lblDateRange.setText(I18n.tr("availability.week.range",
                DateTimeFormatter.ofPattern("MMM dd", I18n.locale()).format(weekStart),
                DateTimeFormatter.ofPattern("MMM dd, yyyy", I18n.locale())
                        .format(weekStart.plusDays(6)), weekNumber));
        heatmapDensity.setDimensions(7, DENSITY_HOURS);
        heatmapDensity.setRowLabels(dayLabels());
        List<String> hourLabels = new ArrayList<>();
        for (int hour = DENSITY_FIRST_HOUR; hour < DENSITY_FIRST_HOUR + DENSITY_HOURS; hour++) {
            hourLabels.add(String.format("%02d", hour));
        }
        heatmapDensity.setColLabels(hourLabels);
        DensityGrid grid = slotDensity(weekSlots, confirmedBySlot);
        for (int day = 0; day < 7; day++) {
            for (int column = 0; column < DENSITY_HOURS; column++) {
                heatmapDensity.setValue(day, column, grid.intensity()[day][column]);
            }
        }
        String peak = grid.peakRow() < 0 ? I18n.tr("availability.banner.noPeak")
                : dayLabels().get(grid.peakRow()) + " "
                        + String.format("%02d:00", grid.peakCol() + DENSITY_FIRST_HOUR);
        if (grid.capacity() == 0) {
            lblDensityHeadline.setText(I18n.tr("availability.banner.noCapacityHeadline"));
            lblDensityStats.setText(I18n.tr("availability.banner.noCapacityStats"));
        } else {
            double saturation = 100.0 * grid.confirmed() / grid.capacity();
            lblDensityHeadline.setText(I18n.tr("availability.banner.headline",
                    String.format("%.0f", saturation)));
            lblDensityStats.setText(I18n.tr("availability.banner.stats",
                    String.valueOf(grid.confirmed()), String.valueOf(grid.capacity()), peak));
        }
        rebuildHoursList();
    }

    static DensityGrid slotDensity(List<TrainerAvailability> weekSlots,
            Map<Integer, Integer> confirmedBySlot) {
        double[][] booked = new double[7][DENSITY_HOURS];
        double[][] capacity = new double[7][DENSITY_HOURS];
        int confirmed = 0;
        int totalCapacity = 0;
        if (weekSlots != null) {
            for (TrainerAvailability slot : weekSlots) {
                if (slot == null || slot.getDate() == null || slot.getStartTime() == null) {
                    continue;
                }
                LocalDate date;
                try {
                    date = LocalDate.parse(slot.getDate().trim());
                } catch (RuntimeException malformedDate) {
                    continue;
                }
                int day = date.getDayOfWeek().getValue() - 1;
                int hour;
                try {
                    hour = Integer.parseInt(slot.getStartTime().trim().substring(0, 2));
                } catch (RuntimeException malformedTime) {
                    continue;
                }
                int column = hour - DENSITY_FIRST_HOUR;
                if (day < 0 || day > 6 || column < 0 || column >= DENSITY_HOURS) {
                    continue;
                }
                int bookedInSlot = confirmedBySlot == null ? 0
                        : confirmedBySlot.getOrDefault(slot.getId(), 0);
                booked[day][column] += bookedInSlot;
                if (slot.getStatus() != AvailabilityStatus.CLOSED) {
                    capacity[day][column] += slot.getMaxCustomers();
                    confirmed += Math.min(bookedInSlot, slot.getMaxCustomers());
                    totalCapacity += slot.getMaxCustomers();
                }
            }
        }
        double[][] intensity = new double[7][DENSITY_HOURS];
        int peakRow = -1;
        int peakCol = -1;
        double peak = 0;
        for (int day = 0; day < 7; day++) {
            for (int column = 0; column < DENSITY_HOURS; column++) {
                if (capacity[day][column] <= 0) {
                    continue;
                }
                if (booked[day][column] <= 0) {
                    // Published, nobody booked yet: visible, but clearly not full.
                    intensity[day][column] = PUBLISHED_FLOOR;
                    continue;
                }
                intensity[day][column] = Math.min(1.0, booked[day][column] / capacity[day][column]);
                if (intensity[day][column] > peak) {
                    peak = intensity[day][column];
                    peakRow = day;
                    peakCol = column;
                }
            }
        }
        return new DensityGrid(intensity, confirmed, totalCapacity, peakRow, peakCol);
    }

    record DensityGrid(double[][] intensity, int confirmed, int capacity, int peakRow, int peakCol) {
    }

    private void rebuildHoursList() {
        hoursList.getChildren().clear();
        List<TrainerAvailability> all = sortedWeekSlots();
        List<TrainerAvailability> shown = new ArrayList<>();
        for (TrainerAvailability slot : all) {
            if (matchesHoursQuery(slot)) {
                shown.add(slot);
            }
        }
        boolean searching = !hoursQuery.isEmpty();
        lblHoursCount.setText(searching
                ? I18n.tr("availability.hours.countFiltered",
                        String.valueOf(shown.size()), String.valueOf(all.size()))
                : I18n.countCopy("availability.hours.count.one",
                        "availability.hours.count.few", "availability.hours.count", all.size()));
        boolean noSlots = all.isEmpty();
        boolean noMatch = !noSlots && shown.isEmpty();
        emptyWeekState.setVisible(noSlots);
        emptyWeekState.setManaged(noSlots);
        emptySearchState.setVisible(noMatch);
        emptySearchState.setManaged(noMatch);
        hoursList.setVisible(!noSlots && !noMatch);
        hoursList.setManaged(!noSlots && !noMatch);
        for (TrainerAvailability slot : shown) {
            hoursList.getChildren().add(hourRow(slot));
        }
    }

    /** A row matches on its day, its date, its hours, its capacity, its bookings or its status. */
    private boolean matchesHoursQuery(TrainerAvailability slot) {
        if (hoursQuery.isEmpty()) {
            return true;
        }
        LocalDate date = LocalDate.parse(slot.getDate());
        String haystack = dayLabels().get(date.getDayOfWeek().getValue() - 1) + " "
                + date + " "
                + slot.getStartTime() + " " + slot.getEndTime() + " "
                + slot.getMaxCustomers() + " "
                + confirmedInSlot(slot.getId()) + " "
                + statusWord(derivedStatus(slot));
        return haystack.toLowerCase(java.util.Locale.ROOT)
                .contains(hoursQuery.toLowerCase(java.util.Locale.ROOT));
    }

    private String statusWord(AvailabilityStatus status) {
        String key = switch (status) {
            case FULL -> "availability.status.full";
            case CLOSED -> "availability.status.closed";
            default -> "availability.status.open";
        };
        return I18n.tr(key);
    }

    private void clearHoursSearch() {
        hoursQuery = "";
        if (!txtHoursSearch.getText().isEmpty()) {
            txtHoursSearch.setText("");
        }
        refreshSearchChrome();
        rebuildHoursList();
        txtHoursSearch.requestFocus();
    }

    private void refreshSearchChrome() {
        boolean hasQuery = !hoursQuery.isEmpty();
        btnClearHoursSearch.setVisible(hasQuery);
        btnClearHoursSearch.setManaged(hasQuery);
    }

    // -------------------------------------------------- picking an hour in the sheet

    private void buildHourChips() {
        hourPickHost.getChildren().clear();
        for (int hour = DENSITY_FIRST_HOUR; hour < DENSITY_FIRST_HOUR + DENSITY_HOURS; hour++) {
            String label = String.format("%02d:00", hour);
            M3Button chip = M3Button.outlined(label);
            chip.setOnAction(e -> pickHour(label));
            hourPickHost.getChildren().add(chip);
        }
        refreshPickTarget();
    }

    private void pickHour(String hour) {
        if (pickingEnd) {
            txtEndTime.setText(hour);
            pickingEnd = false;
        } else {
            txtStartTime.setText(hour);
            pickingEnd = true;
        }
        refreshPickTarget();
        filterHourChips(txtHourSearch.getText());
    }

    private void refreshPickTarget() {
        lblHourPickTarget.setText(I18n.tr(pickingEnd
                ? "availability.sheet.pickEnd" : "availability.sheet.pickStart"));
    }

    private void filterHourChips(String query) {
        String needle = query == null ? "" : query.trim().toLowerCase(java.util.Locale.ROOT);
        String earliest = pickingEnd && txtStartTime.getText() != null
                ? txtStartTime.getText().trim() : "";
        for (Node node : hourPickHost.getChildren()) {
            if (node instanceof M3Button chip) {
                boolean typed = needle.isEmpty() || chip.getText().contains(needle);
                boolean afterStart = earliest.isEmpty() || chip.getText().compareTo(earliest) > 0;
                boolean match = typed && afterStart;
                chip.setVisible(match);
                chip.setManaged(match);
            }
        }
    }

    private void resetHourPicker() {
        pickingEnd = false;
        txtHourSearch.setText("");
        filterHourChips("");
        refreshPickTarget();
    }

    private Node hourRow(TrainerAvailability slot) {
        LocalDate date = LocalDate.parse(slot.getDate());
        Label when = new Label(I18n.tr("availability.hours.row",
                I18n.isolate(dayLabels().get(date.getDayOfWeek().getValue() - 1) + " "
                        + date.getDayOfMonth()),
                slot.getStartTime(), slot.getEndTime()));
        when.getStyleClass().add("title-small");
        Label capacity = new Label(slotCapCopy(slot.getMaxCustomers()));
        capacity.getStyleClass().add("body-small");
        Label booked = new Label(I18n.countCopy("availability.hours.booked.one",
                "availability.hours.booked.few", "availability.hours.booked",
                confirmedInSlot(slot.getId())));
        booked.getStyleClass().add("body-small");
        Label status = new Label(statusLabel(derivedStatus(slot)));
        status.getStyleClass().add("body-small");
        M3Button edit = M3Button.text(I18n.tr("availability.action.editSlot"));
        edit.setOnAction(e -> openEdit(slot));

        HBox row = new HBox(16, when, capacity, booked, status, new javafx.scene.layout.Region(), edit);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        row.getStyleClass().add("hours-row");
        row.setOnMouseClicked(e -> openEdit(slot));
        ((javafx.scene.layout.Region) row.getChildren().get(4))
                .setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(row.getChildren().get(4), javafx.scene.layout.Priority.ALWAYS);
        com.gym.ui.PermissionGate.apply(edit, com.gym.model.Permission.AVAILABILITY_WRITE);
        return row;
    }

    private AvailabilityStatus derivedStatus(TrainerAvailability slot) {
        if (slot.getStatus() == AvailabilityStatus.CLOSED) {
            return AvailabilityStatus.CLOSED;
        }
        return confirmedInSlot(slot.getId()) >= slot.getMaxCustomers()
                ? AvailabilityStatus.FULL : AvailabilityStatus.OPEN;
    }

    private static String statusLabel(AvailabilityStatus status) {
        String key = switch (status) {
            case FULL -> "availability.status.full";
            case CLOSED -> "availability.status.closed";
            default -> "availability.status.open";
        };
        return I18n.isolate(I18n.tr(key));
    }

    // ---------------------------------------------------------------- the sheet

    private void buildDayChips() {
        dayChips = new M3ButtonGroup();
        dayChips.setSelectionMode(M3ButtonGroup.SelectionMode.SINGLE);
        dayChips.setId("dayChips");
        dayChipHost.getChildren().setAll(dayChips);
        for (int i = 0; i < 7; i++) {
            dayChips.addButton(M3Button.text(" "));
        }
        refreshDayChips();
    }

    private void refreshDayChips() {
        List<M3Button> buttons = dayChips.getButtons();
        for (int i = 0; i < buttons.size(); i++) {
            LocalDate day = weekStart.plusDays(i);
            buttons.get(i).setText(dayLabels().get(i) + " " + day.getDayOfMonth());
            buttons.get(i).setDisable(editing != null);
        }
    }

    private void buildCapChips() {
        capChips = new M3ButtonGroup();
        capChips.setSelectionMode(M3ButtonGroup.SelectionMode.SINGLE);
        capChips.setId("capChips");
        capChipHost.getChildren().setAll(capChips);
        for (int option : CAP_OPTIONS) {
            capChips.addButton(M3Button.text(String.valueOf(option)));
        }
        capChips.setSelectedIndex(1);
    }

    private int chosenCapacity() {
        int index = capChips.getSelectedIndex();
        return index >= 0 && index < CAP_OPTIONS.length ? CAP_OPTIONS[index] : CAP_OPTIONS[1];
    }

    private void selectCapacity(int customers) {
        for (int i = 0; i < CAP_OPTIONS.length; i++) {
            if (CAP_OPTIONS[i] == customers) {
                capChips.setSelectedIndex(i);
                return;
            }
        }
        capChips.setSelectedIndex(1);
    }

    private LocalDate chosenDay() {
        int index = Math.max(0, Math.min(6, dayChips.getSelectedIndex()));
        return weekStart.plusDays(index);
    }

    private void openCreate() {
        if (selectedTrainerId <= 0) {
            feedback.showStatus(I18n.tr("availability.status.selectCoachSlots"));
            return;
        }
        editing = null;
        refreshDayChips();
        LocalDate today = LocalDate.now();
        boolean thisWeek = !today.isBefore(weekStart) && !today.isAfter(weekStart.plusDays(6));
        dayChips.setSelectedIndex(thisWeek ? today.getDayOfWeek().getValue() - 1 : 0);
        txtStartTime.setText("07:00");
        txtEndTime.setText("11:00");
        txtStartTime.setDisable(false);
        txtEndTime.setDisable(false);
        selectCapacity(4);
        resetHourPicker();
        statusSection.setVisible(false);
        statusSection.setManaged(false);
        btnSheetDelete.setVisible(false);
        btnSheetDelete.setManaged(false);
        btnSheetSave.setText(I18n.tr("availability.sheet.publish"));
        lblSheetTitle.setText(I18n.tr("availability.sheet.title.create"));
        lblSheetSubtitle.setText(I18n.tr("availability.sheet.subtitle.create", coachName()));
        lblSheetValidation.setText("");
        showSheet();
    }

    private void openEdit(TrainerAvailability slot) {
        editing = slot;
        refreshDayChips();
        LocalDate date = LocalDate.parse(slot.getDate());
        dayChips.setSelectedIndex(date.getDayOfWeek().getValue() - 1);
        txtStartTime.setText(slot.getStartTime());
        txtEndTime.setText(slot.getEndTime());
        txtStartTime.setDisable(false);
        txtEndTime.setDisable(false);
        selectCapacity(slot.getMaxCustomers());
        resetHourPicker();
        statusSection.setVisible(true);
        statusSection.setManaged(true);
        switchSlotOpen.setSelected(slot.getStatus() != AvailabilityStatus.CLOSED);
        refreshStatusWord();
        btnSheetDelete.setVisible(true);
        btnSheetDelete.setManaged(true);
        btnSheetSave.setText(I18n.tr("availability.sheet.save"));
        lblSheetTitle.setText(I18n.tr("availability.sheet.title.edit"));
        lblSheetSubtitle.setText(I18n.tr("availability.hours.row",
                I18n.isolate(dayLabels().get(date.getDayOfWeek().getValue() - 1) + " "
                        + date.getDayOfMonth()),
                slot.getStartTime(), slot.getEndTime()));
        lblSheetValidation.setText("");
        showSheet();
    }

    private String coachName() {
        for (Trainer trainer : trainerRoster) {
            if (trainer.getId() == selectedTrainerId) {
                return trainer.getFullName();
            }
        }
        return I18n.tr("schedule.record.coachFallback", selectedTrainerId);
    }

    private void refreshStatusWord() {
        lblStatusValue.setText(I18n.tr(switchSlotOpen.isSelected()
                ? "availability.sheet.open" : "availability.sheet.closed"));
    }

    private void showSheet() {
        sheet.setVisible(true);
        feedback.showSheet(sheet);
    }

    private void closeSheet() {
        sheet.hide();
        editing = null;
    }

    private LocalTime parseTime(M3TextField field) {
        String text = field.getText() == null ? "" : field.getText().trim().replace('.', ':');
        if (text.isEmpty()) {
            return null;
        }
        try {
            return LocalTime.parse(text, TYPED_TIME);
        } catch (DateTimeParseException notATime) {
            return null;
        }
    }

    private void onSaveSheet() {
        if (editing != null) {
            saveEditedSlot();
            return;
        }
        LocalTime start = parseTime(txtStartTime);
        LocalTime end = parseTime(txtEndTime);
        if (start == null || end == null) {
            lblSheetValidation.setText(I18n.tr("availability.validation.format"));
            return;
        }
        if (!end.isAfter(start)) {
            lblSheetValidation.setText(I18n.tr("availability.validation.timeOrder"));
            return;
        }
        LocalDate day = chosenDay();
        int cap = chosenCapacity();
        int trainerId = selectedTrainerId;
        Data.submit(
                () -> {
                    int created = 0;
                    LocalTime time = start;
                    while (time.isBefore(end)) {
                        new TrainerAvailabilityDao().insert(new TrainerAvailability(0, trainerId,
                                day.toString(), time.toString(), time.plusHours(1).toString(),
                                cap, AvailabilityStatus.OPEN));
                        created++;
                        time = time.plusHours(1);
                    }
                    return created;
                },
                created -> {
                    closeSheet();
                    feedback.showStatus(I18n.tr("availability.status.publishedOn",
                            created, day.toString()));
                    loadSchedule();
                },
                error -> {
                    feedback.showStatus(I18n.tr("availability.status.publishFailed",
                            error.getMessage()));
                    loadSchedule();
                });
    }

    private void saveEditedSlot() {
        LocalTime start = parseTime(txtStartTime);
        LocalTime end = parseTime(txtEndTime);
        if (start == null || end == null) {
            lblSheetValidation.setText(I18n.tr("availability.validation.format"));
            return;
        }
        if (!end.isAfter(start)) {
            lblSheetValidation.setText(I18n.tr("availability.validation.timeOrder"));
            return;
        }
        String window = start + "-" + end;
        for (TrainerAvailability other : weekSlots) {
            if (other.getId() == editing.getId() || !other.getDate().equals(editing.getDate())) {
                continue;
            }
            if (start.toString().compareTo(other.getEndTime()) < 0
                    && end.toString().compareTo(other.getStartTime()) > 0) {
                lblSheetValidation.setText(I18n.tr("availability.validation.overlap",
                        window, other.getStartTime() + "-" + other.getEndTime()));
                return;
            }
        }
        int cap = chosenCapacity();
        boolean open = switchSlotOpen.isSelected();
        int slotId = editing.getId();
        Data.submit(
                () -> {
                    TrainerAvailability current = new TrainerAvailabilityDao().findById(slotId);
                    if (current == null) {
                        throw new com.gym.exception.ValidationException(
                                I18n.tr("availability.error.slotGone"));
                    }
                    current.setMaxCustomers(cap);
                    current.setStartTime(start.toString());
                    current.setEndTime(end.toString());
                    current.setStatus(open ? AvailabilityStatus.OPEN : AvailabilityStatus.CLOSED);
                    new TrainerAvailabilityDao().update(current);
                    return current;
                },
                saved -> {
                    closeSheet();
                    feedback.showStatus(I18n.tr("availability.status.slotSaved",
                            saved.getStartTime() + "-" + saved.getEndTime(),
                            saved.getDate(), slotCapCopy(cap)));
                    loadSchedule();
                },
                error -> {
                    feedback.showStatus(I18n.tr("availability.status.capSaveFailed",
                            error.getMessage()));
                    loadSchedule();
                });
    }

    private void onDeleteSlot() {
        if (editing == null) {
            return;
        }
        TrainerAvailability slot = editing;
        if (confirmedInSlot(slot.getId()) > 0) {
            feedback.showStatus(I18n.tr("availability.status.slotOccupied"));
            return;
        }
        M3Button keep = M3Button.text(I18n.tr("availability.dialog.keepSlot"));
        M3Button delete = M3Button.text(I18n.tr("availability.action.deleteSlot"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("availability.dialog.deleteTitle"),
                new Label(I18n.tr("availability.dialog.deleteBody", slot.getId(),
                        slot.getDate(), slot.getStartTime())),
                keep, delete);
        dialog.setDefaultAction(delete::activate);
        keep.setOnAction(e -> dialog.hide());
        delete.setOnAction(e -> {
            dialog.hide();
            int slotId = slot.getId();
            Data.submit(
                    () -> {
                        new TrainerAvailabilityDao().delete(slotId);
                        return slotId;
                    },
                    deleted -> {
                        closeSheet();
                        feedback.showStatus(I18n.tr("availability.status.slotDeleted", deleted));
                        loadSchedule();
                    },
                    error -> feedback.showStatus(I18n.tr("availability.status.slotDeleteFailed",
                            error.getMessage())));
        });
        Dialogs.show(feedback, dialog, Dialogs.Dismiss.EXPLICIT);
    }

    // ---------------------------------------------------------------- week nav

    public void onPrevWeek() {
        weekStart = weekStart.minusWeeks(1);
        loadSchedule();
    }

    public void onNextWeek() {
        weekStart = weekStart.plusWeeks(1);
        loadSchedule();
    }

    public void onToday() {
        weekStart = LocalDate.now().with(DayOfWeek.MONDAY);
        loadSchedule();
    }

    public void onNavigateBack() {
        if (viewRoot.getScene() == null
                || !(viewRoot.getScene().getRoot() instanceof javafx.scene.Parent sceneRoot)) {
            feedback.showStatus(I18n.tr("availability.status.backWindow"));
            return;
        }
        Object shell = sceneRoot.getProperties().get(AppShellController.SHELL_CONTROLLER_KEY);
        if (shell instanceof AppShellController controller) {
            controller.openScreenViaRail("navSchedule", Screen.SCHEDULE, null);
            return;
        }
        feedback.showStatus(I18n.tr("availability.status.backWindow"));
    }
}
