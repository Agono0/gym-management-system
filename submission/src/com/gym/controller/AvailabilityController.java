package com.gym.controller;

import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.button.M3SplitButton;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chart.M3ActivityCalendar;
import io.m3fx.controls.chart.M3Heatmap;

import com.gym.dao.SessionDao;
import com.gym.dao.TrainerAvailabilityDao;
import com.gym.dao.TrainerDao;
import com.gym.model.AvailabilityStatus;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.Trainer;
import com.gym.model.TrainerAvailability;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.UiKit;

import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.selection.M3Switch;
import io.m3fx.controls.sheet.M3BottomSheet;
import io.m3fx.controls.slider.M3Slider;
import io.m3fx.controls.textfield.M3TextField;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Pane;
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
 * Controller for the Trainer Availability &amp; Slot Capacity Matrix screen.
 * Data contract (DECISIONS.md 77/78, task C8): the coach selector, density heatmap, occupancy
 * line and slot controls run on real {@code TrainerAvailabilityDao} slots and rule-17
 * CONFIRMED occupancy per slot ({@code SessionDao}); the batch publisher really creates the
 * week's slots via {@code TrainerAvailabilityDao.insert} (rule 8: startTime < endTime,
 * maxCustomers > 0 - the DAO owns the validation), the per-slot cap persists via
 * {@code TrainerAvailabilityDao.update}, and the app-bar arrow navigates back to the schedule
 * screen through the owning shell. The activity calendar counts real CONFIRMED sessions.
 *
 * <p>The node tree is loaded from {@code availability.fxml} (Scene Builder compatible) and
 * wired in {@link #wireView()}: control strip, density banner, activity calendar, bottom command
 * bar, batch publisher sheet.
 */
public class AvailabilityController implements ScreenController {

    private static DateTimeFormatter rangeStartFmt() {
        return DateTimeFormatter.ofPattern("MMM dd", I18n.locale());
    }

    private static DateTimeFormatter rangeEndFmt() {
        return DateTimeFormatter.ofPattern("MMM dd, yyyy", I18n.locale());
    }
    /** Typed dates: yyyy-M-d, so 2026-1-9 and 2026-01-09 both read as the same day. */
    private static final DateTimeFormatter TYPED_DATE = DateTimeFormatter.ofPattern("uuuu-M-d");

    /** Typed times: H:mm, so 7:00 and 07:00 both read as the same hour. */
    private static final DateTimeFormatter TYPED_TIME = DateTimeFormatter.ofPattern("H:mm");

    /** The date format the batch form reads, shown under a field whose text it cannot parse. */
    private static final String DATE_FORMAT_HINT = "yyyy-MM-dd";

    /** The time format the batch form reads, shown under a field whose text it cannot parse. */
    private static final String TIME_FORMAT_HINT = "HH:mm";

    /** Short weekday labels for the heatmap rows and the peak readout (re-read per locale). */
    private List<String> dayLabels() {
        return List.of(I18n.tr("availability.day.mon"), I18n.tr("availability.day.tue"),
                I18n.tr("availability.day.wed"), I18n.tr("availability.day.thu"),
                I18n.tr("availability.day.fri"), I18n.tr("availability.day.sat"),
                I18n.tr("availability.day.sun"));
    }

    // ---- View fields (injected from the screen FXML) ----
    @FXML private StackPane viewRoot;
    @FXML private M3TopAppBar topAppBar;
    @FXML private StackPane controlStrip;
    @FXML private M3SplitButton btnCoachSelector;
    @FXML private M3IconButton btnPrevWeek;
    @FXML private Label lblDateRange;
    @FXML private M3IconButton btnNextWeek;
    @FXML private M3Button btnToday;
    @FXML private M3Button btnApplyDailyCap;
    @FXML private M3Button btnBatchPublish;
    @FXML private M3Card cardDensityBanner;
    @FXML private Label lblDensityStats;
    @FXML private M3Heatmap heatmapDensity;
    @FXML private M3ActivityCalendar calendarGrid;
    @FXML private ScrollPane pageScroll;
    @FXML private StackPane bottomCommandBar;
    @FXML private Label lblSelectedSlotTitle;
    @FXML private Label lblSlotOccupancy;
    @FXML private M3Switch switchSlotOpen;
    @FXML private M3Slider sliderSlotCap;
    @FXML private Label lblSlotCapValue;
    @FXML private M3Button btnSaveSlotCap;
    @FXML private M3BottomSheet bottomSheetBatchPublish;
    @FXML private M3IconButton btnCloseBottomSheet;
    @FXML private M3TextField txtBatchStartDate;
    @FXML private M3TextField txtBatchEndDate;
    @FXML private M3TextField txtBatchStartTime;
    @FXML private M3TextField txtBatchEndTime;
    @FXML private Label lblBatchValidation;
    @FXML private M3Button btnCancelBatch;
    @FXML private M3Button btnConfirmBatchPublish;

    /** Hosts M3 status messages and dialogs for this screen (attached to the scene root at runtime). */
    private final M3Overlay feedback = new M3Overlay();

    /** Monday of the week shown in the header; refreshed by the navigation buttons. */
    private LocalDate weekStart = LocalDate.now().with(DayOfWeek.MONDAY);

    /** Real coach roster for the selector (TrainerDao). */
    private final List<Trainer> trainerRoster = new ArrayList<>();
    /** The currently selected coach (-1 before the first snapshot). */
    private int selectedTrainerId = -1;
    /** The week's real slots for the selected coach (TrainerAvailabilityDao). */
    private final List<TrainerAvailability> weekSlots = new ArrayList<>();
    /** CONFIRMED session count per availability id (rule 17 occupancy). */
    private final Map<Integer, Integer> confirmedBySlot = new HashMap<>();
    /** The slot currently selected in the bottom command bar, or null. */
    private TrainerAvailability selectedSlot;
    /** True while the bar repaints the open/closed switch, so a repaint never writes a row. */
    private boolean updatingSlotSwitch;
    /** Content host around the workspace: swaps loading/error states around DAO loads. */
    @FXML private StackPane contentHost;
    /** The workspace node, restored after loading/error states. */
    @FXML private Node workspaceView;
    /** Shown between the banner and the calendar when the week has no published slots. */
    @FXML private VBox emptyWeekState;

    /** Runtime replacement for the wizard {@code M3Stepper}: the daily cap picker. */
    @FXML private M3Slider dailyCapSlider;

    /** Runtime replacement for the wizard {@code M3Stepper}: the batch cap picker. */
    @FXML private M3Slider batchCapSlider;
    @FXML private M3IconButton btnNavBack;
    @FXML private M3Button emptyWeekAction;
    @FXML private M3Button slotPickerBtn;
    @FXML private M3Button deleteSlotBtn;

    /**
     * Builds the complete Trainer Availability view and initializes all behavior. Same ordering
     * semantics the FXMLLoader used to provide: the node tree exists and every field is
     * assigned before the former {@code initialize()} work runs.
     */
    public AvailabilityController() {
        viewRoot = FxmlSupport.load(this, "availability");
        wireView();


        installFeedbackLayer(viewRoot);
        wireCoachSelector();
        wireSlotControls();
        loadSchedule();
    }

    /**
     * Wires behavior onto the nodes loaded from {@code availability.fxml}: node ids, handlers,
     * the runtime caption text and the switch listener.
     */
    private void wireView() {
        topAppBar.setId("topAppBar");
        controlStrip.setId("controlStrip");
        btnCoachSelector.setId("btnCoachSelector");
        btnPrevWeek.setId("btnPrevWeek");
        lblDateRange.setId("lblDateRange");
        btnNextWeek.setId("btnNextWeek");
        btnToday.setId("btnToday");
        dailyCapSlider.setId("stepperDailyCap"); // replaces the former wizard stepper
        btnApplyDailyCap.setId("btnApplyDailyCap");
        btnBatchPublish.setId("btnBatchPublish");
        cardDensityBanner.setId("cardDensityBanner");
        lblDensityStats.setId("lblDensityStats");
        heatmapDensity.setId("heatmapDensity");
        calendarGrid.setId("calendarGrid");
        bottomCommandBar.setId("bottomCommandBar");
        lblSelectedSlotTitle.setId("lblSelectedSlotTitle");
        lblSlotOccupancy.setId("lblSlotOccupancy");
        switchSlotOpen.setId("switchSlotOpen");
        sliderSlotCap.setId("sliderSlotCap");
        lblSlotCapValue.setId("lblSlotCapValue");
        btnSaveSlotCap.setId("btnSaveSlotCap");
        bottomSheetBatchPublish.setId("bottomSheetBatchPublish");
        btnCloseBottomSheet.setId("btnCloseBottomSheet");
        txtBatchStartDate.setId("txtBatchStartDate");
        txtBatchEndDate.setId("txtBatchEndDate");
        txtBatchStartTime.setId("txtBatchStartTime");
        txtBatchEndTime.setId("txtBatchEndTime");
        batchCapSlider.setId("stepperBatchCap"); // replaces the former wizard stepper
        lblBatchValidation.setId("lblBatchValidation");
        btnCancelBatch.setId("btnCancelBatch");
        btnConfirmBatchPublish.setId("btnConfirmBatchPublish");
        btnNavBack.setOnAction(e -> onNavigateBack());
        btnPrevWeek.setOnAction(e -> onPrevWeek());
        btnNextWeek.setOnAction(e -> onNextWeek());
        btnToday.setOnAction(e -> onToday());
        btnApplyDailyCap.setOnAction(e -> onApplyDailyCap());
        btnBatchPublish.setOnAction(e -> onBatchPublish());
        emptyWeekAction.setOnAction(e -> onBatchPublish());
        slotPickerBtn.setOnAction(e -> openSlotPickerMenu());
        deleteSlotBtn.setOnAction(e -> onDeleteSlot());
        btnSaveSlotCap.setOnAction(e -> onSaveSlotCap());
        btnCloseBottomSheet.setOnAction(e -> onCloseBottomSheet());
        btnCancelBatch.setOnAction(e -> onCancelBatch());
        btnConfirmBatchPublish.setOnAction(e -> onConfirmBatchPublish());
        // Everything on this screen writes the week's availability: the daily cap, the batch
        // publish, the slot picker, the slot's open switch and cap, and deleting a slot.
        for (javafx.scene.Node control : new javafx.scene.Node[] {btnApplyDailyCap,
                btnBatchPublish, emptyWeekAction, slotPickerBtn, deleteSlotBtn, btnSaveSlotCap,
                btnConfirmBatchPublish, switchSlotOpen, sliderSlotCap, dailyCapSlider,
                batchCapSlider}) {
            com.gym.ui.PermissionGate.apply(control, com.gym.model.Permission.AVAILABILITY_WRITE);
        }
        // Repainting the switch from refreshSlotBar is not the user flipping it: without this
        // guard, selecting a slot fires onToggleSlotOpen and performs an UPDATE nobody asked for.
        switchSlotOpen.selectedProperty().addListener((obs, wasOpen, isOpen) -> {
            if (updatingSlotSwitch) {
                return;
            }
            onToggleSlotOpen(isOpen);
        });

        // Runtime values the markup cannot carry (formatted copy).
        lblSelectedSlotTitle.setText(I18n.tr("availability.slot.selected",
                I18n.tr("availability.slot.nonePicker")));
        lblSlotOccupancy.setText(I18n.tr("availability.slot.occupancy", "-"));
        lblSlotCapValue.setText(I18n.tr("availability.slot.capAthletes", 4));
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }

    /**
     * The screen previously pinned {@code stepperDailyCap} as an {@link M3Stepper}, but a wizard
     * stepper cannot express a numeric daily cap and renders empty without step titles. Swap in
     * the same slider pattern the per-slot cap already uses (bottom command bar) and retire the
     * stepper.
     */
    /** Turns the coach split button into a working selector over the real coaching staff. */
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

    /** Switches the visible week to the chosen real coach and reloads the slots. */
    private void selectCoach(int trainerId) {
        selectedTrainerId = trainerId;
        for (Trainer trainer : trainerRoster) {
            if (trainer.getId() == trainerId) {
                btnCoachSelector.setText(coachLabel(trainer));
            }
        }
        loadSchedule();
    }

    /**
     * Coach label for the selector and its menu: the name reads in its own direction, and the
     * Latin "#id" run is isolated so it cannot reorder with Arabic wording around it.
     */
    private static String coachLabel(Trainer trainer) {
        return trainer.getFullName() + " " + I18n.isolate("(#" + trainer.getId() + ")");
    }

    /**
     * Wires the per-slot cap caption. The open/closed switch is wired in {@link #wireView()} to
     * {@link #onToggleSlotOpen(boolean)}, which writes the status through
     * {@code TrainerAvailabilityDao.update} (rule 8) and answers from the saved row — a second
     * listener that announced the flip as a demo is exactly the stale copy this screen no
     * longer carries.
     */
    private void wireSlotControls() {
        lblSlotCapValue.setText(I18n.tr("availability.slot.capAthletes",
                (int) sliderSlotCap.getValue()));
        sliderSlotCap.valueProperty().addListener((obs, o, v) ->
                lblSlotCapValue.setText(I18n.tr("availability.slot.capAthletes", v.intValue())));
    }

    /**
     * Loads the selected coach's real slots for the rendered week on a background task:
     * {@code TrainerAvailabilityDao} rows plus rule-17 CONFIRMED occupancy per slot
     * ({@code SessionDao}). Shows loading/error states around the workspace.
     */
    private void loadSchedule() {
        Data.loadAsync(contentHost,
            () -> {
                Data.ensureReady();
                LocalDate weekEnd = weekStart.plusDays(6);
                List<TrainerAvailability> slots = new ArrayList<>();
                Map<Integer, Integer> confirmed = new HashMap<>();
                if (selectedTrainerId > 0) {
                    for (TrainerAvailability slot :
                            new TrainerAvailabilityDao().findByTrainerId(selectedTrainerId)) {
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
                Map<LocalDate, Integer> confirmedByDate =
                        (Map<LocalDate, Integer>) read[3];
                trainerRoster.clear();
                trainerRoster.addAll((List<Trainer>) read[2]);
                if (selectedTrainerId <= 0 && !trainerRoster.isEmpty()) {
                    selectedTrainerId = trainerRoster.get(0).getId();
                }
                for (Trainer trainer : trainerRoster) {
                    if (trainer.getId() == selectedTrainerId) {
                        btnCoachSelector.setText(coachLabel(trainer));
                    }
                }
                selectedSlot = null;
                lblSelectedSlotTitle.setText(I18n.tr("availability.slot.selected",
                        I18n.tr("availability.slot.noneBelow")));
                lblSlotOccupancy.setText(I18n.tr("availability.slot.occupancy", "-"));
                wireCoachSelector();
                refreshWeekView();
                populateActivityCalendar(confirmedByDate);
            },
            error -> contentHost.getChildren().setAll(UiKit.errorState(
                    error.getMessage() == null ? error.toString() : error.getMessage(),
                    this::loadSchedule)));
    }

    /** Rule-17 CONFIRMED occupancy of one slot. */
    private int confirmedInSlot(int availabilityId) {
        return confirmedBySlot.getOrDefault(availabilityId, 0);
    }

    /** The real slot list of the rendered week, sorted by date and start time. */
    private List<TrainerAvailability> sortedWeekSlots() {
        List<TrainerAvailability> sorted = new ArrayList<>(weekSlots);
        sorted.sort((a, b) -> {
            int byDate = a.getDate().compareTo(b.getDate());
            return byDate != 0 ? byDate : a.getStartTime().compareTo(b.getStartTime());
        });
        return sorted;
    }

    /**
     * Fills the annual activity calendar from the CONFIRMED sessions the load task already read
     * (the FX thread never touches the DAO). One cell per day of the calendar's year, capped at
     * the control's nine-step scale.
     */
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

    /** Re-renders the week header, the density heatmap and the banner stats for weekStart.
     *  The heatmap intensity is the REAL rule-17 CONFIRMED occupancy per slot hour, aggregated
     *  across every slot in that cell (0 when a slot has no cap or no session). */
    private void refreshWeekView() {
        int weekNumber = weekStart.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear());
        lblDateRange.setText(I18n.tr("availability.week.range", rangeStartFmt().format(weekStart),
                rangeEndFmt().format(weekStart.plusDays(6)), weekNumber));
        heatmapDensity.setDimensions(7, DENSITY_HOURS);
        heatmapDensity.setRowLabels(dayLabels());
        DensityGrid grid = slotDensity(weekSlots, confirmedBySlot);
        for (int day = 0; day < 7; day++) {
            for (int column = 0; column < DENSITY_HOURS; column++) {
                heatmapDensity.setValue(day, column, grid.intensity()[day][column]);
            }
        }
        double saturation = grid.capacity() == 0 ? 0
                : 100.0 * grid.confirmed() / grid.capacity();
        String peak = grid.peakRow() < 0 ? I18n.tr("availability.banner.noPeak")
                : dayLabels().get(grid.peakRow()) + " "
                        + String.format("%02d:00", grid.peakCol() + DENSITY_FIRST_HOUR);
        lblDensityStats.setText(I18n.tr("availability.banner.stats",
                String.valueOf(grid.confirmed()), String.valueOf(grid.capacity()),
                String.format("%.1f", saturation), peak));
        emptyWeekState.setVisible(weekSlots.isEmpty());
        emptyWeekState.setManaged(weekSlots.isEmpty());
        refreshSlotBar();
    }

    /** Heatmap grid columns: the gym's 06:00-21:00 opening window, matching the control's labels. */
    private static final int DENSITY_FIRST_HOUR = 6;
    private static final int DENSITY_HOURS = 16;

    /**
     * One week of density for the heatmap: the booked/capacity intensity of every weekday-hour
     * cell, the week's rule-17 totals and the busiest cell (row/column, or -1 when nothing in
     * the week is booked).
     */
    record DensityGrid(double[][] intensity, int confirmed, int capacity, int peakRow, int peakCol) {
    }

    /**
     * Aggregates the week's slots into one intensity per weekday and hour. The heatmap used to be
     * written slot by slot, so when two coaches published a slot in the same hour the second one
     * overwrote the first instead of adding to it: the cell showed one slot's occupancy and the
     * banner's peak pointed at whichever slot happened to come last.
     *
     * @param weekSlots the slots of the rendered week
     * @param confirmedBySlot rule-17 CONFIRMED occupancy per availability id
     * @return the intensity grid plus the week's totals and peak cell
     */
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
                intensity[day][column] = Math.min(1.0, booked[day][column] / capacity[day][column]);
                if (booked[day][column] > 0 && intensity[day][column] > peak) {
                    peak = intensity[day][column];
                    peakRow = day;
                    peakCol = column;
                }
            }
        }
        return new DensityGrid(intensity, confirmed, totalCapacity, peakRow, peakCol);
    }

    /** Refreshes the bottom command bar against the currently selected real slot. */
    private void refreshSlotBar() {
        if (selectedSlot == null) {
            lblSelectedSlotTitle.setText(I18n.tr("availability.slot.selected",
                    I18n.tr("availability.slot.noneList")));
            lblSlotOccupancy.setText(I18n.tr("availability.slot.occupancy", "-"));
            // Nothing is selected, so the switch must not keep the last slot's state (and this
            // repaint must not read as the user flipping it).
            setSlotSwitch(false);
            return;
        }
        int booked = confirmedInSlot(selectedSlot.getId());
        lblSelectedSlotTitle.setText(I18n.tr("availability.slot.selected",
                I18n.isolate(selectedSlot.getDate() + " " + selectedSlot.getStartTime() + "-"
                        + selectedSlot.getEndTime() + " (#" + selectedSlot.getId() + ")")));
        lblSlotOccupancy.setText(I18n.tr("availability.slot.occupancyFull", booked,
                selectedSlot.getMaxCustomers()));
        sliderSlotCap.setValue(Math.max(sliderSlotCap.getMin(),
                Math.min(sliderSlotCap.getMax(), selectedSlot.getMaxCustomers())));
        lblSlotCapValue.setText(I18n.tr("availability.slot.capAthletes", selectedSlot.getMaxCustomers()));
        setSlotSwitch(selectedSlot.getStatus() != AvailabilityStatus.CLOSED);
    }

    /** Sets the open/closed switch without re-entering {@link #onToggleSlotOpen(boolean)}. */
    private void setSlotSwitch(boolean open) {
        updatingSlotSwitch = true;
        try {
            switchSlotOpen.setSelected(open);
        } finally {
            updatingSlotSwitch = false;
        }
    }

    /**
     * Rule 13/17 derived status: a stored OPEN slot whose CONFIRMED occupancy reached its cap
     * reads FULL, the same answer {@code GymRulesHelper.effectiveSlotStatus} derives, from the
     * occupancy this screen already holds instead of a second DAO read on the FX thread.
     */
    private AvailabilityStatus derivedStatus(TrainerAvailability slot) {
        if (slot.getStatus() == AvailabilityStatus.CLOSED) {
            return AvailabilityStatus.CLOSED;
        }
        return confirmedInSlot(slot.getId()) >= slot.getMaxCustomers()
                ? AvailabilityStatus.FULL : AvailabilityStatus.OPEN;
    }

    /** Localized status word, isolated so it keeps its own direction inside a mixed sentence. */
    private static String statusLabel(AvailabilityStatus status) {
        String key = switch (status) {
            case FULL -> "availability.status.full";
            case CLOSED -> "availability.status.closed";
            default -> "availability.status.open";
        };
        return I18n.isolate(I18n.tr(key));
    }

    /** Validates the batch publisher form (Rules 8 & 9) and reports problems inline. */
    private boolean validateBatchForm() {
        LocalDate start = parseIsoDate(txtBatchStartDate);
        LocalDate end = parseIsoDate(txtBatchEndDate);
        LocalTime startTime = parseTime(txtBatchStartTime);
        LocalTime endTime = parseTime(txtBatchEndTime);

        lblBatchValidation.setText("");
        boolean valid = true;
        if (start == null) {
            markFormatError(txtBatchStartDate, DATE_FORMAT_HINT);
            valid = false;
        } else {
            clearFormatError(txtBatchStartDate);
        }
        if (end == null) {
            markFormatError(txtBatchEndDate, DATE_FORMAT_HINT);
            valid = false;
        } else {
            clearFormatError(txtBatchEndDate);
        }
        if (start != null && end != null && end.isBefore(start)) {
            lblBatchValidation.setText(I18n.tr("availability.validation.dateOrder"));
            valid = false;
        }
        if (startTime == null) {
            markFormatError(txtBatchStartTime, TIME_FORMAT_HINT);
            valid = false;
        } else {
            clearFormatError(txtBatchStartTime);
        }
        if (endTime == null) {
            markFormatError(txtBatchEndTime, TIME_FORMAT_HINT);
            valid = false;
        } else {
            clearFormatError(txtBatchEndTime);
        }
        if (startTime != null && endTime != null && !endTime.isAfter(startTime)) {
            lblBatchValidation.setText(I18n.tr("availability.validation.timeOrder"));
            valid = false;
        }
        if (!valid && lblBatchValidation.getText().isEmpty()) {
            lblBatchValidation.setText(I18n.tr("availability.validation.format"));
        }
        return valid;
    }

    /** Flags a field the form could not read and names the format it accepts under it. */
    private static void markFormatError(M3TextField field, String acceptedFormat) {
        field.setError(true);
        field.setSupportingText(I18n.isolate(acceptedFormat));
    }

    /** Clears the error flag and the format hint once the field reads. */
    private static void clearFormatError(M3TextField field) {
        field.setError(false);
        field.setSupportingText("");
    }

    /**
     * The digits and separators an Arabic keyboard actually produces, mapped to what the parsers
     * read: Arabic-Indic (U+0660-U+0669) and Persian (U+06F0-U+06F9) digits become ASCII, the
     * Arabic decimal separator becomes a dot, the Arabic comma becomes a comma, and the
     * invisible marks a right-to-left keyboard inserts are dropped.
     */
    private static String normalizeNumericInput(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder normalized = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= '\u0660' && c <= '\u0669') {
                normalized.append((char) ('0' + (c - '\u0660')));
            } else if (c >= '\u06F0' && c <= '\u06F9') {
                normalized.append((char) ('0' + (c - '\u06F0')));
            } else if (c == '\u066B') {
                normalized.append('.');
            } else if (c == '\u060C') {
                normalized.append(',');
            } else if (c == '\u200E' || c == '\u200F' || c == '\u061C' || c == '\u00A0') {
                continue;
            } else {
                normalized.append(c);
            }
        }
        return normalized.toString().trim();
    }

    /** Reads a typed date: ISO order, with a slash or a dot as the separator if that is typed. */
    private LocalDate parseIsoDate(M3TextField field) {
        String text = normalizeNumericInput(field.getText())
                .replace('/', '-')
                .replace('.', '-');
        if (text.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(text, TYPED_DATE);
        } catch (DateTimeParseException notADate) {
            return null;
        }
    }

    /** Reads a typed time: HH:mm, 7:00, and the same with a dot as the separator. */
    private LocalTime parseTime(M3TextField field) {
        String text = normalizeNumericInput(field.getText()).replace('.', ':');
        if (text.isEmpty()) {
            return null;
        }
        try {
            return LocalTime.parse(text, TYPED_TIME);
        } catch (DateTimeParseException notATime) {
            return null;
        }
    }

    /**
     * Applies the slider cap to every slot of the selected coach on the selected slot's day
     * (a real per-day rule-8 cap batch via {@code TrainerAvailabilityDao.update}).
     */
    public void onApplyDailyCap() {
        if (selectedTrainerId <= 0) {
            feedback.showStatus(I18n.tr("availability.status.selectCoach"));
            return;
        }
        LocalDate day = selectedSlot != null ? LocalDate.parse(selectedSlot.getDate())
                : LocalDate.now();
        int cap = dailyCapSlider != null ? (int) dailyCapSlider.getValue() : 4;
        int trainerId = selectedTrainerId;
        Data.submit(
                () -> {
                    // Re-read the coach's slots inside the task: the week list belongs to the FX
                    // thread, and walking (then mutating) it from this worker raced the UI.
                    int updated = 0;
                    TrainerAvailabilityDao dao = new TrainerAvailabilityDao();
                    for (TrainerAvailability slot : dao.findByTrainerId(trainerId)) {
                        if (day.toString().equals(slot.getDate())) {
                            slot.setMaxCustomers(cap);
                            dao.update(slot);
                            updated++;
                        }
                    }
                    return updated;
                },
                updated -> {
                    feedback.showStatus(I18n.tr("availability.status.capApplied",
                            cap, updated, day));
                    loadSchedule();
                },
                error -> feedback.showStatus(I18n.tr("availability.status.capFailed",
                        error.getMessage())));
    }

    /** Opens the batch publisher sheet prefilled for the visible week. */
    public void onBatchPublish() {
        txtBatchStartDate.setText(weekStart.toString());
        txtBatchEndDate.setText(weekStart.plusDays(6).toString());
        showBatchSheet();
    }

    /**
     * Shows the batch publisher the way the rest of the app shows a sheet: the overlay supplies
     * the scrim, the slide-in, Escape and drag-to-dismiss, and the focus move into the sheet.
     */
    private void showBatchSheet() {
        bottomSheetBatchPublish.setVisible(true);
        feedback.showSheet(bottomSheetBatchPublish);
    }

    /**
     * Saves the per-slot cap through {@code TrainerAvailabilityDao.update} (rule 8:
     * maxCustomers > 0 is the DAO's floor). Requires a selected real slot.
     */
    public void onSaveSlotCap() {
        if (selectedSlot == null) {
            feedback.showStatus(I18n.tr("availability.status.pickSlotCap"));
            return;
        }
        int cap = sliderSlotCap != null ? (int) sliderSlotCap.getValue() : 4;
        int slotId = selectedSlot.getId();
        Data.submit(
                () -> {
                    TrainerAvailability current = new TrainerAvailabilityDao().findById(slotId);
                    if (current == null) {
                        throw new com.gym.exception.ValidationException(
                                I18n.tr("availability.error.slotGone"));
                    }
                    current.setMaxCustomers(cap);
                    new TrainerAvailabilityDao().update(current);
                    return current;
                },
                saved -> {
                    feedback.showStatus(I18n.tr("availability.status.capSaved",
                            cap, saved.getDate(), saved.getStartTime()));
                    loadSchedule();
                },
                error -> feedback.showStatus(I18n.tr("availability.status.capSaveFailed",
                        error.getMessage())));
    }

    public void onCloseBottomSheet() {
        bottomSheetBatchPublish.hide();
    }

    public void onCancelBatch() {
        onCloseBottomSheet();
    }

    /**
     * Rule 8 batch publish: REALLY creates the slots for every day in the range, one
     * TrainerAvailabilityDao.insert per hour between start and end with the chosen cap (the
     * DAO validates start < end and maxCustomers > 0). Requires a selected coach.
     */
    public void onConfirmBatchPublish() {
        if (selectedTrainerId <= 0) {
            feedback.showStatus(I18n.tr("availability.status.selectCoachSlots"));
            return;
        }
        if (!validateBatchForm()) {
            return;
        }
        LocalDate start = parseIsoDate(txtBatchStartDate);
        LocalDate end = parseIsoDate(txtBatchEndDate);
        LocalTime startTime = parseTime(txtBatchStartTime);
        LocalTime endTime = parseTime(txtBatchEndTime);
        int cap = batchCapSlider != null ? (int) batchCapSlider.getValue() : 4;
        txtBatchStartDate.setError(false);
        txtBatchEndDate.setError(false);
        txtBatchStartTime.setError(false);
        txtBatchEndTime.setError(false);
        Data.submit(
                () -> {
                    int created = 0;
                    LocalDate day = start;
                    while (!day.isAfter(end)) {
                        LocalTime time = startTime;
                        while (time.isBefore(endTime)) {
                            TrainerAvailability slot = new TrainerAvailability(0,
                                    selectedTrainerId, day.toString(), time.toString(),
                                    time.plusHours(1).toString(), cap,
                                    AvailabilityStatus.OPEN);
                            new TrainerAvailabilityDao().insert(slot);
                            created++;
                            time = time.plusHours(1);
                        }
                        day = day.plusDays(1);
                    }
                    return created;
                },
                created -> {
                    bottomSheetBatchPublish.hide();
                    feedback.showStatus(I18n.tr("availability.status.published",
                            created, selectedTrainerId));
                    loadSchedule();
                },
                error -> {
                    feedback.showStatus(I18n.tr("availability.status.publishFailed",
                            error.getMessage()));
                    loadSchedule();
                });
    }

    /** Opens the slot picker over the selected coach's real slots for the rendered week. */
    private void openSlotPickerMenu() {
        M3Menu menu = new M3Menu();
        List<TrainerAvailability> sorted = sortedWeekSlots();
        if (sorted.isEmpty()) {
            menu.item(I18n.tr("availability.menu.noSlots"), () -> { });
        }
        for (TrainerAvailability slot : sorted) {
            int booked = confirmedInSlot(slot.getId());
            AvailabilityStatus status = derivedStatus(slot);
            menu.item(I18n.isolate(slot.getDate() + " " + slot.getStartTime() + "-"
                            + slot.getEndTime()) + " · "
                            + I18n.isolate(booked + "/" + slot.getMaxCustomers()) + " · "
                            + statusLabel(status),
                    () -> {
                        selectedSlot = slot;
                        refreshSlotBar();
                    });
        }
        showMenuBelow(lblSelectedSlotTitle, menu, I18n.tr("availability.status.pickerWindow"));
    }

    /** Rule 17 guard + rule 8 delete: refuses while CONFIRMED sessions occupy the slot. */
    private void onDeleteSlot() {
        if (selectedSlot == null) {
            feedback.showStatus(I18n.tr("availability.status.pickSlot"));
            return;
        }
        if (confirmedInSlot(selectedSlot.getId()) > 0) {
            feedback.showStatus(I18n.tr("availability.status.slotOccupied"));
            return;
        }
        M3Button keep = M3Button.text(I18n.tr("availability.dialog.keepSlot"));
        M3Button delete = M3Button.text(I18n.tr("availability.action.deleteSlot"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("availability.dialog.deleteTitle"),
                new Label(I18n.tr("availability.dialog.deleteBody", selectedSlot.getId(),
                        selectedSlot.getDate(), selectedSlot.getStartTime())),
                keep, delete);
        dialog.setDefaultAction(delete::activate);
        keep.setOnAction(e -> dialog.hide());
        delete.setOnAction(e -> {
            dialog.hide();
            int slotId = selectedSlot.getId();
            Data.submit(
                    () -> {
                        new TrainerAvailabilityDao().delete(slotId);
                        return slotId;
                    },
                    deleted -> {
                        feedback.showStatus(I18n.tr("availability.status.slotDeleted", deleted));
                        selectedSlot = null;
                        loadSchedule();
                    },
                    error -> feedback.showStatus(I18n.tr("availability.status.slotDeleteFailed",
                            error.getMessage())));
        });
        feedback.showDialog(dialog);
    }

    /** Rule 8 open/close: persists the slot status through {@code TrainerAvailabilityDao.update}. */
    private void onToggleSlotOpen(boolean isOpen) {
        if (selectedSlot == null) {
            feedback.showStatus(I18n.tr("availability.status.pickSlotStatus"));
            refreshSlotBar();
            return;
        }
        int slotId = selectedSlot.getId();
        Data.submit(
                () -> {
                    TrainerAvailability current = new TrainerAvailabilityDao().findById(slotId);
                    if (current == null) {
                        throw new com.gym.exception.ValidationException(
                                I18n.tr("availability.error.slotGone"));
                    }
                    current.setStatus(isOpen ? AvailabilityStatus.OPEN : AvailabilityStatus.CLOSED);
                    new TrainerAvailabilityDao().update(current);
                    return current;
                },
                saved -> feedback.showStatus(I18n.tr("availability.status.slotStatus",
                        saved.getId(), statusLabel(derivedStatus(saved)))),
                error -> {
                    feedback.showStatus(I18n.tr("availability.status.statusFailed", error.getMessage()));
                    refreshSlotBar();
                });
    }

    /** Steps one week back and reloads that week's slots: the list is filtered per week inside
     *  {@link #loadSchedule()}, so repainting alone would redraw the old rows under a new label. */
    public void onPrevWeek() {
        weekStart = weekStart.minusWeeks(1);
        loadSchedule();
    }

    /** Steps one week forward and reloads that week's slots. */
    public void onNextWeek() {
        weekStart = weekStart.plusWeeks(1);
        loadSchedule();
    }

    /** Jumps to the current week and reloads its slots. */
    public void onToday() {
        weekStart = LocalDate.now().with(DayOfWeek.MONDAY);
        loadSchedule();
    }

    /**
     * The app-bar arrow navigates back to the schedule screen through the owning shell (the
     * same openScreenViaRail pathway as the roster handoff); standalone previews answer with a
     * status message.
     */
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

    /** Shows an anchored menu; without a window (headless preview) it answers via status message. */
    private void showMenuBelow(Node anchor, M3Menu menu, String fallback) {
        if (anchor.getScene() == null || anchor.getScene().getWindow() == null) {
            feedback.showStatus(fallback);
            return;
        }
        menu.showBelow(anchor);
    }

    /**
     * Hosts the shared feedback overlay on the scene root while this screen is visible. Attach
     * and detach are deferred with {@link Platform#runLater(Runnable) Platform.runLater} so the
     * children list of the scene root (or of the pane hosting this screen) is never mutated
     * re-entrantly while the shell swaps screen content.
     */
    /**
     * Puts the screen's feedback layer in the screen's own root, the way the pages that declare it
     * in their FXML carry it: it fills the page, it takes clicks only where it draws, and it leaves
     * the scene with the page, so a dialog opened here cannot outlive the screen it belongs to.
     *
     * @param root the screen root
     */
    private void installFeedbackLayer(javafx.scene.layout.Pane root) {
        if (!root.getChildren().contains(feedback)) {
            root.getChildren().add(feedback);
        }
    }
}
