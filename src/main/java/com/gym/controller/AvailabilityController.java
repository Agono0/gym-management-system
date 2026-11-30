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

import io.m3fx.controls.effect.M3GlassPane;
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
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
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
    @FXML private M3GlassPane controlStrip;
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
    @FXML private M3GlassPane bottomCommandBar;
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

    /** Hosts M3 snackbars and dialogs for this screen (attached to the scene root at runtime). */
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


        installFeedbackLayer(topAppBar);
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
        switchSlotOpen.selectedProperty().addListener((obs, wasOpen, isOpen) ->
                onToggleSlotOpen(isOpen));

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
            coachMenu.item(trainer.getFullName() + " (#" + trainer.getId() + ")",
                    () -> selectCoach((int) id));
        }
        btnCoachSelector.setMenu(coachMenu);
    }

    /** Switches the visible week to the chosen real coach and reloads the slots. */
    private void selectCoach(int trainerId) {
        selectedTrainerId = trainerId;
        for (Trainer trainer : trainerRoster) {
            if (trainer.getId() == trainerId) {
                btnCoachSelector.setText(trainer.getFullName() + " (#" + trainerId + ")");
            }
        }
        loadSchedule();
    }

    /** Wires the per-slot cap caption, the open/closed switch and the save action. */
    private void wireSlotControls() {
        lblSlotCapValue.setText(I18n.tr("availability.slot.capAthletes",
                (int) sliderSlotCap.getValue()));
        sliderSlotCap.valueProperty().addListener((obs, o, v) ->
                lblSlotCapValue.setText(I18n.tr("availability.slot.capAthletes", v.intValue())));
        switchSlotOpen.selectedProperty().addListener((obs, wasOpen, isOpen) ->
                feedback.showSnackbar(isOpen
                        ? I18n.tr("availability.snackbar.openedDemo", currentSlotLabel())
                        : I18n.tr("availability.snackbar.closedDemo", currentSlotLabel())));
    }

    /** The demo slot identity shown in the bottom command bar. */
    private String currentSlotLabel() {
        return lblSelectedSlotTitle.getText() != null
                ? lblSelectedSlotTitle.getText().replace(
                        I18n.tr("availability.slot.selected").replace("{0}", ""), "")
                : "#SLOT-882";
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
                for (Session session : new SessionDao().findAll()) {
                    if (session.getStatus() == SessionStatus.CONFIRMED
                            && session.getAvailabilityId() != null) {
                        confirmed.merge(session.getAvailabilityId(), 1, Integer::sum);
                    }
                }
                List<Trainer> trainers = new TrainerDao().findAll();
                return new Object[] {slots, confirmed, trainers};
            },
            read -> {
                contentHost.getChildren().set(0, workspaceView);
                weekSlots.clear();
                @SuppressWarnings("unchecked")
                List<TrainerAvailability> slots = (List<TrainerAvailability>) read[0];
                weekSlots.addAll(slots);
                confirmedBySlot.clear();
                confirmedBySlot.putAll((Map<Integer, Integer>) read[1]);
                trainerRoster.clear();
                trainerRoster.addAll((List<Trainer>) read[2]);
                if (selectedTrainerId <= 0 && !trainerRoster.isEmpty()) {
                    selectedTrainerId = trainerRoster.get(0).getId();
                }
                for (Trainer trainer : trainerRoster) {
                    if (trainer.getId() == selectedTrainerId) {
                        btnCoachSelector.setText(trainer.getFullName() + " (#"
                                + trainer.getId() + ")");
                    }
                }
                selectedSlot = null;
                lblSelectedSlotTitle.setText(I18n.tr("availability.slot.selected",
                        I18n.tr("availability.slot.noneBelow")));
                lblSlotOccupancy.setText(I18n.tr("availability.slot.occupancy", "-"));
                wireCoachSelector();
                refreshWeekView();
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

    /** Fills the annual activity calendar from the real CONFIRMED sessions of the year. */
    private void populateActivityCalendar() {
        LocalDate day = LocalDate.of(calendarGrid.getYear(), 1, 1);
        Map<LocalDate, Integer> confirmedByDate = new HashMap<>();
        try {
            for (Session session : new SessionDao().findAll()) {
                if (session.getStatus() == SessionStatus.CONFIRMED
                        && session.getDate() != null && !session.getDate().isBlank()) {
                    confirmedByDate.merge(LocalDate.parse(session.getDate()), 1, Integer::sum);
                }
            }
        } catch (com.gym.exception.DatabaseException e) {
            // A failed session read leaves the calendar empty rather than inventing bookings.
            return;
        }
        while (day.getYear() == calendarGrid.getYear()) {
            int count = confirmedByDate.getOrDefault(day, 0);
            if (count > 0) {
                calendarGrid.setCount(day, Math.min(9, count));
            }
            day = day.plusDays(1);
        }
    }

    /** Re-renders the week header, the density heatmap and the banner stats for weekStart.
     *  The heatmap intensity is the REAL rule-17 CONFIRMED occupancy per slot hour (0 when a
     *  slot has no cap or no session). */
    private void refreshWeekView() {
        int weekNumber = weekStart.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear());
        lblDateRange.setText(I18n.tr("availability.week.range", rangeStartFmt().format(weekStart),
                rangeEndFmt().format(weekStart.plusDays(6)), weekNumber));
        heatmapDensity.setDimensions(7, 16);
        heatmapDensity.setRowLabels(dayLabels());
        int confirmed = 0;
        int capacity = 0;
        int peakRow = 0;
        int peakCol = 0;
        double peakValue = -1;
        for (TrainerAvailability slot : weekSlots) {
            LocalDate date = LocalDate.parse(slot.getDate());
            int day = date.getDayOfWeek().getValue() - 1;
            int hour;
            try {
                hour = Integer.parseInt(slot.getStartTime().substring(0, 2));
            } catch (RuntimeException e) {
                continue;
            }
            if (day < 0 || day > 6 || hour < 6 || hour > 21) {
                continue;
            }
            int booked = confirmedBySlot.getOrDefault(slot.getId(), 0);
            if (slot.getStatus() != AvailabilityStatus.CLOSED) {
                capacity += slot.getMaxCustomers();
                confirmed += Math.min(booked, slot.getMaxCustomers());
            }
            double intensity = slot.getMaxCustomers() == 0 ? 0
                    : Math.min(1.0, booked * 1.0 / slot.getMaxCustomers());
            heatmapDensity.setValue(day, hour - 6, intensity);
            if (intensity > peakValue) {
                peakValue = intensity;
                peakRow = day;
                peakCol = hour - 6;
            }
        }
        double saturation = capacity == 0 ? 0 : 100.0 * confirmed / capacity;
        String peak = peakValue < 0 ? I18n.tr("availability.banner.noPeak")
                : dayLabels().get(peakRow) + " " + String.format("%02d:00", peakCol + 6);
        lblDensityStats.setText(I18n.tr("availability.banner.stats",
                String.valueOf(confirmed), String.valueOf(capacity),
                String.format("%.1f", saturation), peak));
        emptyWeekState.setVisible(weekSlots.isEmpty());
        emptyWeekState.setManaged(weekSlots.isEmpty());
        refreshSlotBar();
    }

    /** Refreshes the bottom command bar against the currently selected real slot. */
    private void refreshSlotBar() {
        if (selectedSlot == null) {
            lblSelectedSlotTitle.setText(I18n.tr("availability.slot.selected",
                    I18n.tr("availability.slot.noneList")));
            lblSlotOccupancy.setText(I18n.tr("availability.slot.occupancy", "-"));
            return;
        }
        int booked = confirmedInSlot(selectedSlot.getId());
        lblSelectedSlotTitle.setText(I18n.tr("availability.slot.selected", selectedSlot.getDate()
                + " " + selectedSlot.getStartTime() + "-"
                + selectedSlot.getEndTime() + " (#" + selectedSlot.getId() + ")"));
        lblSlotOccupancy.setText(I18n.tr("availability.slot.occupancyFull", booked,
                selectedSlot.getMaxCustomers()));
        sliderSlotCap.setValue(Math.max(sliderSlotCap.getMin(),
                Math.min(sliderSlotCap.getMax(), selectedSlot.getMaxCustomers())));
        lblSlotCapValue.setText(I18n.tr("availability.slot.capAthletes", selectedSlot.getMaxCustomers()));
        switchSlotOpen.setSelected(selectedSlot.getStatus() != AvailabilityStatus.CLOSED);
    }

    /** Selects the next real slot in date/time order (used by the slot navigation). */
    private void selectFirstSlot() {
        List<TrainerAvailability> sorted = sortedWeekSlots();
        selectedSlot = sorted.isEmpty() ? null : sorted.get(0);
        refreshSlotBar();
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
            txtBatchStartDate.setError(true);
            valid = false;
        }
        if (end == null) {
            txtBatchEndDate.setError(true);
            valid = false;
        }
        if (start != null && end != null && end.isBefore(start)) {
            lblBatchValidation.setText(I18n.tr("availability.validation.dateOrder"));
            valid = false;
        }
        if (startTime == null) {
            txtBatchStartTime.setError(true);
            valid = false;
        }
        if (endTime == null) {
            txtBatchEndTime.setError(true);
            valid = false;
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

    private LocalDate parseIsoDate(M3TextField field) {
        try {
            return LocalDate.parse(field.getText().trim());
        } catch (Exception e) {
            return null;
        }
    }

    private LocalTime parseTime(M3TextField field) {
        try {
            return LocalTime.parse(field.getText().trim());
        } catch (Exception e) {
            return null;
        }
    }

    public void setCalendar(int trainerId, String date) {
        // UI presentation stub
    }

    public void setSlots(int trainerId, String date, String startTime) {
        // UI action stub
    }

    public void setSlotCap(int availabilityId, int maxCustomers) {
        // UI action stub
    }

    /**
     * Applies the slider cap to every slot of the selected coach on the selected slot's day
     * (a real per-day rule-8 cap batch via {@code TrainerAvailabilityDao.update}).
     */
    public void onApplyDailyCap() {
        if (selectedTrainerId <= 0) {
            feedback.showSnackbar(I18n.tr("availability.snackbar.selectCoach"));
            return;
        }
        LocalDate day = selectedSlot != null ? LocalDate.parse(selectedSlot.getDate())
                : LocalDate.now();
        int cap = dailyCapSlider != null ? (int) dailyCapSlider.getValue() : 4;
        Data.submit(
                () -> {
                    int updated = 0;
                    for (TrainerAvailability slot : sortedWeekSlots()) {
                        if (day.toString().equals(slot.getDate())) {
                            slot.setMaxCustomers(cap);
                            new TrainerAvailabilityDao().update(slot);
                            updated++;
                        }
                    }
                    return updated;
                },
                updated -> {
                    feedback.showSnackbar(I18n.tr("availability.snackbar.capApplied",
                            cap, updated, day));
                    loadSchedule();
                },
                error -> feedback.showSnackbar(I18n.tr("availability.snackbar.capFailed",
                        error.getMessage())));
    }

    /** Opens the batch publisher sheet prefilled for the visible week. */
    public void onBatchPublish() {
        txtBatchStartDate.setText(weekStart.toString());
        txtBatchEndDate.setText(weekStart.plusDays(6).toString());
        bottomSheetBatchPublish.setVisible(true);
    }

    /**
     * Saves the per-slot cap through {@code TrainerAvailabilityDao.update} (rule 8:
     * maxCustomers > 0 is the DAO's floor). Requires a selected real slot.
     */
    public void onSaveSlotCap() {
        if (selectedSlot == null) {
            feedback.showSnackbar(I18n.tr("availability.snackbar.pickSlotCap"));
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
                    feedback.showSnackbar(I18n.tr("availability.snackbar.capSaved",
                            cap, saved.getDate(), saved.getStartTime()));
                    loadSchedule();
                },
                error -> feedback.showSnackbar(I18n.tr("availability.snackbar.capSaveFailed",
                        error.getMessage())));
    }

    public void onCloseBottomSheet() {
        bottomSheetBatchPublish.setVisible(false);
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
            feedback.showSnackbar(I18n.tr("availability.snackbar.selectCoachSlots"));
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
                    bottomSheetBatchPublish.setVisible(false);
                    feedback.showSnackbar(I18n.tr("availability.snackbar.published",
                            created, selectedTrainerId));
                    loadSchedule();
                },
                error -> {
                    feedback.showSnackbar(I18n.tr("availability.snackbar.publishFailed",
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
            menu.item(slot.getDate() + " " + slot.getStartTime() + "-" + slot.getEndTime()
                    + " · " + booked + "/" + slot.getMaxCustomers() + " · " + slot.getStatus(),
                    () -> {
                        selectedSlot = slot;
                        refreshSlotBar();
                    });
        }
        showMenuBelow(lblSelectedSlotTitle, menu, I18n.tr("availability.snackbar.pickerWindow"));
    }

    /** Rule 17 guard + rule 8 delete: refuses while CONFIRMED sessions occupy the slot. */
    private void onDeleteSlot() {
        if (selectedSlot == null) {
            feedback.showSnackbar(I18n.tr("availability.snackbar.pickSlot"));
            return;
        }
        if (confirmedInSlot(selectedSlot.getId()) > 0) {
            feedback.showSnackbar(I18n.tr("availability.snackbar.slotOccupied"));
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
                        feedback.showSnackbar(I18n.tr("availability.snackbar.slotDeleted", deleted));
                        selectedSlot = null;
                        loadSchedule();
                    },
                    error -> feedback.showSnackbar(I18n.tr("availability.snackbar.slotDeleteFailed",
                            error.getMessage())));
        });
        feedback.showDialog(dialog);
    }

    /** Rule 8 open/close: persists the slot status through {@code TrainerAvailabilityDao.update}. */
    private void onToggleSlotOpen(boolean isOpen) {
        if (selectedSlot == null) {
            feedback.showSnackbar(I18n.tr("availability.snackbar.pickSlotStatus"));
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
                saved -> feedback.showSnackbar(I18n.tr("availability.snackbar.slotStatus",
                        saved.getId(), saved.getStatus())),
                error -> {
                    feedback.showSnackbar(I18n.tr("availability.snackbar.statusFailed", error.getMessage()));
                    refreshSlotBar();
                });
    }

    public void onPrevWeek() {
        weekStart = weekStart.minusWeeks(1);
        refreshWeekView();
    }

    public void onNextWeek() {
        weekStart = weekStart.plusWeeks(1);
        refreshWeekView();
    }

    public void onToday() {
        weekStart = LocalDate.now().with(DayOfWeek.MONDAY);
        refreshWeekView();
    }

    /** Short week label used by the daily-cap snackbar. */
    private String weekButtonText() {
        return I18n.tr("availability.week.of", rangeStartFmt().format(weekStart));
    }

    /**
     * The app-bar arrow navigates back to the schedule screen through the owning shell (the
     * same openScreenViaRail pathway as the roster handoff); standalone previews answer with a
     * snackbar.
     */
    public void onNavigateBack() {
        if (viewRoot.getScene() == null
                || !(viewRoot.getScene().getRoot() instanceof javafx.scene.Parent sceneRoot)) {
            feedback.showSnackbar(I18n.tr("availability.snackbar.backWindow"));
            return;
        }
        Object shell = sceneRoot.getProperties().get(AppShellController.SHELL_CONTROLLER_KEY);
        if (shell instanceof AppShellController controller) {
            controller.openScreenViaRail("navSchedule", Screen.SCHEDULE, null);
            return;
        }
        feedback.showSnackbar(I18n.tr("availability.snackbar.backWindow"));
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
}
