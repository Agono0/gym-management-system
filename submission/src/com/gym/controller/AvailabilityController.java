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
import com.gym.ui.Dialogs;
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


public class AvailabilityController implements ScreenController {

    private static DateTimeFormatter rangeStartFmt() {
        return DateTimeFormatter.ofPattern("MMM dd", I18n.locale());
    }

    private static DateTimeFormatter rangeEndFmt() {
        return DateTimeFormatter.ofPattern("MMM dd, yyyy", I18n.locale());
    }
    private static final DateTimeFormatter TYPED_DATE = DateTimeFormatter.ofPattern("uuuu-M-d");

    private static final DateTimeFormatter TYPED_TIME = DateTimeFormatter.ofPattern("H:mm");

    private static final String DATE_FORMAT_HINT = "yyyy-MM-dd";

    private static final String TIME_FORMAT_HINT = "HH:mm";

    private List<String> dayLabels() {
        return List.of(I18n.tr("availability.day.mon"), I18n.tr("availability.day.tue"),
                I18n.tr("availability.day.wed"), I18n.tr("availability.day.thu"),
                I18n.tr("availability.day.fri"), I18n.tr("availability.day.sat"),
                I18n.tr("availability.day.sun"));
    }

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

    private M3Overlay feedback;

    private LocalDate weekStart = LocalDate.now().with(DayOfWeek.MONDAY);

    private final List<Trainer> trainerRoster = new ArrayList<>();
    private int selectedTrainerId = -1;
    private final List<TrainerAvailability> weekSlots = new ArrayList<>();
    private final Map<Integer, Integer> confirmedBySlot = new HashMap<>();
    private TrainerAvailability selectedSlot;
    private boolean updatingSlotSwitch;
    @FXML private StackPane contentHost;
    @FXML private Node workspaceView;
    @FXML private VBox emptyWeekState;

    @FXML private M3Slider dailyCapSlider;

    @FXML private M3Slider batchCapSlider;
    @FXML private M3IconButton btnNavBack;
    @FXML private M3Button emptyWeekAction;
    @FXML private M3Button slotPickerBtn;
    @FXML private M3Button deleteSlotBtn;

    public AvailabilityController() {
        viewRoot = FxmlSupport.load(this, "availability");
        wireView();


        feedback = UiKit.installFeedback(viewRoot);
        wireCoachSelector();
        wireSlotControls();
        loadSchedule();
    }

    private void wireView() {
        topAppBar.setId("topAppBar");
        controlStrip.setId("controlStrip");
        btnCoachSelector.setId("btnCoachSelector");
        btnPrevWeek.setId("btnPrevWeek");
        lblDateRange.setId("lblDateRange");
        btnNextWeek.setId("btnNextWeek");
        btnToday.setId("btnToday");
        dailyCapSlider.setId("stepperDailyCap");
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
        batchCapSlider.setId("stepperBatchCap");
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
        for (javafx.scene.Node control : new javafx.scene.Node[] {btnApplyDailyCap,
                btnBatchPublish, emptyWeekAction, slotPickerBtn, deleteSlotBtn, btnSaveSlotCap,
                btnConfirmBatchPublish, switchSlotOpen, sliderSlotCap, dailyCapSlider,
                batchCapSlider}) {
            com.gym.ui.PermissionGate.apply(control, com.gym.model.Permission.AVAILABILITY_WRITE);
        }
        switchSlotOpen.selectedProperty().addListener((obs, wasOpen, isOpen) -> {
            if (updatingSlotSwitch) {
                return;
            }
            onToggleSlotOpen(isOpen);
        });

        lblSelectedSlotTitle.setText(I18n.tr("availability.slot.selected",
                I18n.tr("availability.slot.nonePicker")));
        lblSlotOccupancy.setText(I18n.tr("availability.slot.occupancy", "-"));
        lblSlotCapValue.setText(slotCapCopy(4));
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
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

    private static String slotCapCopy(int athletes) {
        return I18n.countCopy("availability.slot.capAthletes.one",
                "availability.slot.capAthletes.few", "availability.slot.capAthletes", athletes);
    }

    private void wireSlotControls() {
        lblSlotCapValue.setText(slotCapCopy((int) sliderSlotCap.getValue()));
        sliderSlotCap.valueProperty().addListener((obs, o, v) ->
                lblSlotCapValue.setText(slotCapCopy(v.intValue())));
    }

    private void loadSchedule() {
        // The query below runs on a worker thread, so it must ask for the coach this pass was
        // started for, not whatever selectedTrainerId holds by the time the worker runs. The
        // first pass of a fresh screen starts before any coach is chosen (id -1) and therefore
        // finds nothing; the success callback re-runs the load once a coach is picked.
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
                Map<LocalDate, Integer> confirmedByDate =
                        (Map<LocalDate, Integer>) read[3];
                trainerRoster.clear();
                trainerRoster.addAll((List<Trainer>) read[2]);
                if (selectedTrainerId <= 0 && !trainerRoster.isEmpty()) {
                    selectedTrainerId = trainerRoster.get(0).getId();
                    if (queriedTrainerId <= 0) {
                        // This pass asked for coach -1 and got an empty week. Now that the
                        // roster has picked the coach it opens on, ask again for that coach.
                        loadSchedule();
                        return;
                    }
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

    private static final int DENSITY_FIRST_HOUR = 6;
    private static final int DENSITY_HOURS = 16;

    record DensityGrid(double[][] intensity, int confirmed, int capacity, int peakRow, int peakCol) {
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

    private void refreshSlotBar() {
        if (selectedSlot == null) {
            lblSelectedSlotTitle.setText(I18n.tr("availability.slot.selected",
                    I18n.tr("availability.slot.noneList")));
            lblSlotOccupancy.setText(I18n.tr("availability.slot.occupancy", "-"));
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
        lblSlotCapValue.setText(slotCapCopy(selectedSlot.getMaxCustomers()));
        setSlotSwitch(selectedSlot.getStatus() != AvailabilityStatus.CLOSED);
    }

    private void setSlotSwitch(boolean open) {
        updatingSlotSwitch = true;
        try {
            switchSlotOpen.setSelected(open);
        } finally {
            updatingSlotSwitch = false;
        }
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

    private static void markFormatError(M3TextField field, String acceptedFormat) {
        field.setError(true);
        field.setSupportingText(I18n.isolate(acceptedFormat));
    }

    private static void clearFormatError(M3TextField field) {
        field.setError(false);
        field.setSupportingText("");
    }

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

    /** The daily window the batch form opens on, matching the field hints (e.g. 07:00-11:00). */
    private static final String DEFAULT_BATCH_START = "07:00";
    private static final String DEFAULT_BATCH_END = "11:00";

    public void onBatchPublish() {
        txtBatchStartDate.setText(weekStart.toString());
        txtBatchEndDate.setText(weekStart.plusDays(6).toString());
        // A form that refuses on the first press because two fields the user was never told
        // about are empty reads as a dead button, so open it ready to publish.
        if (txtBatchStartTime.getText() == null || txtBatchStartTime.getText().isBlank()) {
            txtBatchStartTime.setText(DEFAULT_BATCH_START);
        }
        if (txtBatchEndTime.getText() == null || txtBatchEndTime.getText().isBlank()) {
            txtBatchEndTime.setText(DEFAULT_BATCH_END);
        }
        lblBatchValidation.setText("");
        clearFormatError(txtBatchStartDate);
        clearFormatError(txtBatchEndDate);
        clearFormatError(txtBatchStartTime);
        clearFormatError(txtBatchEndTime);
        showBatchSheet();
    }

    private void showBatchSheet() {
        bottomSheetBatchPublish.setVisible(true);
        Dialogs.showSheet(feedback, bottomSheetBatchPublish);
    }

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
        Dialogs.show(feedback, dialog, Dialogs.Dismiss.EXPLICIT);
    }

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

    private void showMenuBelow(Node anchor, M3Menu menu, String fallback) {
        if (anchor.getScene() == null || anchor.getScene().getWindow() == null) {
            feedback.showStatus(fallback);
            return;
        }
        menu.showBelow(anchor);
    }

}
