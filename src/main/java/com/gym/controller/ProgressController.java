package com.gym.controller;

import com.gym.model.Attendance;
import com.gym.model.Customer;
import com.gym.model.ProgressRecord;
import com.gym.dao.AttendanceDao;
import com.gym.dao.CustomerDao;
import com.gym.dao.ProgressRecordDao;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.UiKit;
import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chart.M3ActivityCalendar;
import io.m3fx.controls.chart.M3DataPoint;
import io.m3fx.controls.chart.M3DataSeries;
import io.m3fx.controls.chart.M3DonutChart;
import io.m3fx.controls.chart.M3ScatterPlot;
import io.m3fx.controls.chart.M3SplineChart;
import io.m3fx.controls.data.M3StatCard;
import io.m3fx.controls.data.M3Timeline;
import io.m3fx.controls.effect.M3ParticleCanvas;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.segmented.M3SegmentedButton;
import io.m3fx.controls.sheet.M3BottomSheet;
import io.m3fx.controls.slider.M3Slider;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.core.theme.ColorRole;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Controller for Biomechanical Progress &amp; Analytics on real data (C9).
 * Conforms to docs/ui/members/MEMBER_PROGRESS_UI.md Section 7 and the com.gym.ui foundation
 * contracts (app-ui-foundation.md §10).
 *
 * <p>Data: every chart and KPI derives from {@link ProgressRecordDao} rows for a selected
 * customer (selector button, defaulting to the member whose latest record is the most recent),
 * the heatmap is the selected customer's real attendance by date (AttendanceDao), and the
 * header chip counts today's check-ins building-wide. Target weight comes from the records'
 * {@code targetWeightKg} ("No target set" when absent — never a baked number); logging a
 * reading persists a real {@code ProgressRecordDao.insert} whose target carries the last
 * recorded goal forward unless edited. A PR — the new weight strictly below every earlier
 * record — triggers the celebration canvas; the VBT load-velocity scatter stays an honest
 * dash (no data source records velocity yet).
 *
 * <p>The node tree is declared in {@code progress.fxml} and loaded by {@link FxmlSupport}:
 * telemetry ribbon, trajectory chart, density calendar, composition donut, VBT
 * scatter, tape timeline, log-entry sheet.
 */
public class ProgressController implements ScreenController {

    /** Horizon windows in days for 1M / 3M / 6M / 1Y / ALL. */
    private static final int[] HORIZON_DAYS = {31, 92, 183, 365, Integer.MAX_VALUE};

    // ---- View fields (injected from progress.fxml) ----
    @FXML private StackPane rootPane;
    @FXML private BorderPane mainLayout;
    @FXML private M3TopAppBar topAppBar;
    @FXML private VBox headerHost;
    @FXML private HBox appBarRow;
    @FXML private HBox appActions;
    /** Current width class of this screen; drives the header and workspace reflow. */
    private WindowSizeClass headerWidthClass = WindowSizeClass.EXPANDED;
    // ---- workspace reflow nodes (same width-class drive as the header) ----
    @FXML private VBox workspace;
    @FXML private HBox telemetryRibbon;
    private GridPane telemetryGrid;
    @FXML private M3Card splineCard;
    @FXML private VBox densityColumn;
    @FXML private M3Card vbtCard;
    @FXML private M3Card tapeCard;
    @FXML private HBox midRow;
    @FXML private HBox lowerRow;
    @FXML private M3IconButton btnBack;
    @FXML private M3SegmentedButton segTimeHorizon;
    @FXML private M3Button btnLogEntry;
    @FXML private M3Button btnCustomerPicker;
    @FXML private VBox compositionLegend;
    @FXML private M3StatCard statCurrentWeight;
    @FXML private M3StatCard statBodyFat;
    @FXML private M3StatCard statLeanMass;
    @FXML private M3StatCard statVbtMax;
    @FXML private M3SplineChart splineBiometrics;
    @FXML private M3ActivityCalendar activityHeatmap;
    @FXML private M3DonutChart donutComposition;
    @FXML private Label lblRegressionStats;
    @FXML private M3ScatterPlot scatterVbt;
    @FXML private M3Timeline timelineAnthropometrics;
    @FXML private M3ParticleCanvas celebrationCanvas;
    @FXML private M3BottomSheet sheetLogEntry;
    @FXML private M3TextField txtEntryDate;
    @FXML private M3TextField txtWeight;
    @FXML private M3Slider sliderWeight;
    @FXML private M3TextField txtBodyFat;
    @FXML private M3TextField txtTargetWeight;
    @FXML private M3TextField txtMeasurements;

    /** Overlay host for status messages and the modal bottom sheet. */
    @FXML private M3Overlay overlay;
    @FXML private M3IconButton closeLogBtn;
    @FXML private M3Button saveEntryBtn;
    /** Trajectory series kept as fields so horizons and new log entries can reslice them. */
    private M3DataSeries weightSeries;
    private M3DataSeries bodyFatSeries;
    /** The analytics workspace host (loadAsync swaps inside it; charts stay mounted). */
    @FXML private StackPane workspaceStateHost;
    /** Empty/error state overlay shown instead of the workspace when a load fails. */
    @FXML private StackPane workspaceStateOverlay;

    // ---- Loaded state ----
    private List<Customer> customers = List.of();
    private List<ProgressRecord> records = List.of();
    private Map<Integer, List<ProgressRecord>> recordsByCustomer = Map.of();
    private Customer selectedCustomer;
    private List<ProgressRecord> selectedRecords = List.of();

    /** Test access: the log-entry sheet's reading fields. */
    M3TextField getWeightField() {
        return txtWeight;
    }

    /** Test access: the log-entry sheet's body-fat field. */
    M3TextField getBodyFatField() {
        return txtBodyFat;
    }

    /** Test access: the log-entry sheet's tape-measurements field. */
    M3TextField getMeasurementsField() {
        return txtMeasurements;
    }

    /** Test access: true once the screen has a member selected (its load has landed). */
    boolean hasSelectedCustomer() {
        return selectedCustomer != null;
    }

    /** Creates the screen, loads its FXML and starts the first real data load. */
    public ProgressController() {
        rootPane = FxmlSupport.load(this, "progress");
        wireView();

        loadProgress();
    }

    /**
     * Reflows the header and workspace for the width class. Expanded: actions ride the bar row,
     * the stat ribbon runs 4-across and the chart cards keep their two side-by-side rows. Below
     * expanded: the actions sit under the bar, the stat cards drop into a 2x2 grid (their delta
     * badges pin each min width near 200px) and the 380px-min density/tape cards drop out of
     * their chart rows onto full-width rows of their own, so nothing clips at the window edge.
     */
    private void applyHeaderLayout() {
        boolean stacked = headerWidthClass != WindowSizeClass.EXPANDED;
        if (stacked) {
            GridPane.setConstraints(statCurrentWeight, 0, 0);
            GridPane.setConstraints(statBodyFat, 1, 0);
            GridPane.setConstraints(statLeanMass, 0, 1);
            GridPane.setConstraints(statVbtMax, 1, 1);
            telemetryGrid.getChildren().setAll(statCurrentWeight, statBodyFat,
                    statLeanMass, statVbtMax);
        } else {
            telemetryRibbon.getChildren().setAll(statCurrentWeight, statBodyFat,
                    statLeanMass, statVbtMax);
        }
        if (stacked) {
            appBarRow.getChildren().remove(appActions);
            if (!headerHost.getChildren().contains(appActions)) {
                headerHost.getChildren().add(appActions);
            }
            appActions.setPadding(new Insets(0, 16, 8, 16));
            appActions.setAlignment(Pos.CENTER_LEFT);
            workspace.getChildren().setAll(telemetryGrid, splineCard, densityColumn,
                    vbtCard, tapeCard);
        } else {
            headerHost.getChildren().remove(appActions);
            if (!appBarRow.getChildren().contains(appActions)) {
                appBarRow.getChildren().add(appActions);
            }
            appActions.setPadding(new Insets(0, 16, 0, 0));
            appActions.setAlignment(Pos.CENTER_RIGHT);
            workspace.getChildren().setAll(telemetryRibbon, midRow, lowerRow);
        }
    }

    /**
     * Wires behavior onto the nodes loaded from {@code progress.fxml}: handlers, the horizon
     * segments, the log sheet defaults, the customer picker and the width-class listener.
     */
    private void wireView() {
        btnBack.setOnAction(e -> onNavigateBack());
        btnLogEntry.setOnAction(e -> onOpenLogDialog());
        btnCustomerPicker.setOnAction(e -> showCustomerMenu());
        closeLogBtn.setOnAction(e -> onCloseLogSheet());
        saveEntryBtn.setOnAction(e -> onSaveRecord());
        segTimeHorizon.setSegments(List.of(
                I18n.tr("progress.horizon.month1"), I18n.tr("progress.horizon.month3"),
                I18n.tr("progress.horizon.month6"), I18n.tr("progress.horizon.year1"),
                I18n.tr("progress.horizon.all")));
        segTimeHorizon.setSelectedIndex(4);
        txtEntryDate.setText(LocalDate.now().toString());

        // The stat cards move between the ribbon and this grid in applyHeaderLayout() - a
        // node has exactly one parent, so the grid starts empty and is never in the markup.
        telemetryGrid = new GridPane();
        telemetryGrid.setHgap(16);
        telemetryGrid.setVgap(16);
        ColumnConstraints halfColumn = new ColumnConstraints();
        halfColumn.setPercentWidth(50);
        halfColumn.setHgrow(Priority.ALWAYS);
        ColumnConstraints halfColumnMirror = new ColumnConstraints();
        halfColumnMirror.setPercentWidth(50);
        halfColumnMirror.setHgrow(Priority.ALWAYS);
        telemetryGrid.getColumnConstraints().addAll(halfColumn, halfColumnMirror);

        // The segmented control is an HBox (no onAction property), so the horizon answer is
        // wired through its selection model; the handler stays the single entry point.
        segTimeHorizon.selectedIndexProperty().addListener((obs, oldV, newV) -> onHorizonChanged());
        // Dragging the slider drafts the weight reading in the open sheet.
        sliderWeight.valueProperty().addListener((obs, oldV, newV) ->
                txtWeight.setText(String.format(Locale.ROOT, "%.1f", newV.doubleValue())));
        // Width-class listener (library breakpoints, same pattern as the shell's
        // applyResponsiveChrome and the dashboard hero reflow). Deferred with
        // Platform.runLater so the children lists are never mutated mid-layout.
        rootPane.widthProperty().addListener((obs, oldWidth, width) -> {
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

    /** The customer selector: opens an M3Menu over the loaded members below the picker button. */
    private void showCustomerMenu() {
        M3Menu menu = new M3Menu();
        for (Customer customer : customers) {
            String name = customer.getFullName();
            menu.item(name, () -> selectCustomer(customer));
        }
        if (customers.isEmpty()) {
            menu.item(I18n.tr("progress.picker.empty"), () -> { });
        }
        menu.showBelow(btnCustomerPicker);
    }


    /** Small label with one style class. */
    private static Label styledLabel(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    @Override
    public Parent getRoot() {
        return rootPane;
    }

    // ------------------------------------------------------------------
    // Data loading (CustomerDao + ProgressRecordDao + AttendanceDao)
    // ------------------------------------------------------------------

    /**
     * Loads members, progress records and attendance on a background task; defaults the
     * selection to the member whose latest record is the most recent (the app-ui-foundation
     * §10 contract) and renders the honest empty state when nobody has records yet.
     */
    public void loadProgress() {
        workspaceStateOverlay.getChildren().clear();
        workspaceStateOverlay.setVisible(false);
        Data.loadAsync(workspaceStateHost,
                () -> {
                    Data.ensureReady();
                    List<Customer> loadedCustomers = new CustomerDao().findAll();
                    List<ProgressRecord> allRecords = new ProgressRecordDao().findAll();
                    List<Attendance> allAttendance = new AttendanceDao().findAll();
                    return new ProgressSnapshot(loadedCustomers, allRecords, allAttendance);
                },
                snapshot -> {
                    customers = snapshot.customers();
                    records = snapshot.records();
                    recordsByCustomer = records.stream().collect(Collectors.groupingBy(
                            ProgressRecord::getCustomerId));
                    if (selectedCustomer != null) {
                        // Keep the current selection if the member still exists.
                        Customer kept = customers.stream()
                                .filter(c -> c.getId() == selectedCustomer.getId())
                                .findFirst().orElse(null);
                        selectCustomer(kept);
                        return;
                    }
                    // Default: the member whose latest record is the most recent (C9 contract).
                    Customer defaultCustomer = records.stream()
                            .collect(Collectors.toMap(ProgressRecord::getCustomerId,
                                    ProgressRecord::getDate, (a, b) -> a.compareTo(b) >= 0 ? a : b))
                            .entrySet().stream()
                            .max(Map.Entry.comparingByValue())
                            .map(entry -> customers.stream()
                                    .filter(c -> c.getId() == entry.getKey())
                                    .findFirst().orElse(null))
                            .orElse(null);
                    if (defaultCustomer == null && !customers.isEmpty()) {
                        defaultCustomer = customers.get(0);
                    }
                    if (defaultCustomer == null) {
                        workspaceStateOverlay.getChildren().setAll(UiKit.emptyState(
                                I18n.tr("progress.empty.noMembers"), null, null));
                        workspaceStateOverlay.setVisible(true);
                        return;
                    }
                    selectCustomer(defaultCustomer);
                },
                error -> {
                    workspaceStateOverlay.getChildren().setAll(
                            UiKit.errorState(error.getMessage(), this::loadProgress));
                    workspaceStateOverlay.setVisible(true);
                });
    }

    /** One load's worth of DAO data. */
    private record ProgressSnapshot(List<Customer> customers, List<ProgressRecord> records,
                                    List<Attendance> attendance) {
    }

    /** Selects a member and re-derives every chart, KPI and the heatmap from their records. */
    private void selectCustomer(Customer customer) {
        selectedCustomer = customer;
        btnCustomerPicker.setText(customer == null
                ? I18n.tr("progress.picker.select")
                : I18n.tr("progress.picker.selected", customer.getFullName()));
        selectedRecords = customer == null
                ? List.of()
                : recordsByCustomer.getOrDefault(customer.getId(), List.of()).stream()
                        .sorted(Comparator.comparing(ProgressRecord::getDate))
                        .collect(Collectors.toList());
        refreshAttendanceHeatmap();
        refreshChartsAndKpis();
        refreshCompositionAndTimeline();
    }

    /** The selected customer's real attendance by date drives the density heatmap. */
    private void refreshAttendanceHeatmap() {
        activityHeatmap.clearActivities();
        if (selectedCustomer == null) {
            return;
        }
        final int customerId = selectedCustomer.getId();
        Data.submit(
                () -> new AttendanceDao().findByCustomerId(customerId),
                attendanceRows -> {
                    if (selectedCustomer == null || selectedCustomer.getId() != customerId) {
                        return; // the selection moved on while this read was in flight
                    }
                    Map<String, Integer> perDay = attendanceRows.stream().collect(
                            Collectors.groupingBy(Attendance::getDate,
                                    Collectors.summingInt(row -> 1)));
                    for (Map.Entry<String, Integer> day : perDay.entrySet()) {
                        activityHeatmap.setActivity(LocalDate.parse(day.getKey()),
                                day.getValue());
                    }
                },
                error -> overlay.showStatus(
                        I18n.tr("progress.error.attendance", error.getMessage())));
    }

    // ------------------------------------------------------------------
    // Event handlers (answers for every visible action)
    // ------------------------------------------------------------------

    /** Returns to the member roster via the shell rail; answers with a hint if standalone. */
    public void onNavigateBack() {
        navigateViaShellRail("navCustomers",
                I18n.tr("progress.status.standaloneBack"));
    }

    /** Reslices the trajectory charts to the selected horizon (date-range based). */
    public void onHorizonChanged() {
        int index = segTimeHorizon.getSelectedIndex();
        int days = (index >= 0 && index < HORIZON_DAYS.length)
                ? HORIZON_DAYS[index] : Integer.MAX_VALUE;
        applyHorizon(days);
    }

    /** Opens the log-entry bottom sheet as a true modal (scrim, focus, drag-to-dismiss). */
    public void onOpenLogDialog() {
        txtEntryDate.setText(LocalDate.now().toString());
        // The sheet is one entry, not a form that keeps what was last typed into it: the
        // previous member's weight, body fat and tape measurements used to be still sitting in
        // the fields, one Save away from being stored against the member now on screen.
        sliderWeight.setValue(sliderWeight.getMin());
        txtWeight.setText("");
        txtBodyFat.setText("");
        txtMeasurements.setText("");
        txtWeight.setError(false);
        txtBodyFat.setError(false);
        txtMeasurements.setError(false);
        ProgressRecord latest = selectedRecords.isEmpty()
                ? null : selectedRecords.get(selectedRecords.size() - 1);
        txtTargetWeight.setText(latest != null && latest.getTargetWeightKg() != null
                ? String.format(Locale.ROOT, "%.1f", latest.getTargetWeightKg()) : "");
        sheetLogEntry.setVisible(true);
        overlay.showSheet(sheetLogEntry);
    }

    /** Closes the log-entry bottom sheet (also reachable via Escape, scrim and drag). */
    public void onCloseLogSheet() {
        sheetLogEntry.hide();
    }

    /**
     * Saves the telemetry entry as a real {@link ProgressRecordDao#insert}: field errors name
     * the problem, the DAO's verdict surfaces verbatim, and the new reading re-derives the
     * KPIs, charts and timeline. A PR — the weight strictly below every earlier record —
     * fires the celebration canvas.
     */
    public void onSaveRecord() {
        if (selectedCustomer == null) {
            overlay.showStatus(I18n.tr("progress.error.selectFirst"));
            return;
        }
        Double weight = parseDouble(txtWeight, 30.0, 300.0);
        // body_fat_pct is a measurement, not a default: a blank field used to be saved as 0.0,
        // which then read back as "0% body fat" in the KPI, the composition donut and the
        // confirmation copy. A blank field is refused like any other value the model rejects.
        Double bodyFat = parseDouble(txtBodyFat, 0.0, 70.0);
        Double target = txtTargetWeight.getText().isBlank()
                ? null : parseDouble(txtTargetWeight, 1.0, 300.0);
        boolean targetOk = txtTargetWeight.getText().isBlank() || target != null;
        boolean dateOk = txtEntryDate.getText().trim().matches("\\d{4}-\\d{2}-\\d{2}");
        txtWeight.setError(weight == null);
        txtBodyFat.setError(bodyFat == null);
        txtTargetWeight.setError(!targetOk);
        txtEntryDate.setError(!dateOk);
        if (weight == null || bodyFat == null || !targetOk || !dateOk) {
            overlay.showStatus(I18n.tr("progress.error.fixFields"));
            return;
        }
        // Carry the last recorded goal forward when the field is left blank.
        Double carriedTarget = target != null
                ? target
                : (selectedRecords.isEmpty() ? null
                    : selectedRecords.get(selectedRecords.size() - 1).getTargetWeightKg());
        boolean pr = selectedRecords.stream()
                .noneMatch(record -> record.getWeightKg() < weight);
        ProgressRecordDao dao = new ProgressRecordDao();
        Data.submit(
                () -> dao.insert(new ProgressRecord(0, selectedCustomer.getId(),
                        txtEntryDate.getText().trim(), weight,
                        bodyFat, txtMeasurements.getText().trim(), carriedTarget, "Logged via app")),
                inserted -> {
                    refreshAttendanceHeatmap();
                    loadProgress();
                    if (pr) {
                        celebrationCanvas.setVisible(true);
                        overlay.showStatus(I18n.tr("progress.status.pr",
                                String.format(Locale.ROOT, "%.1f", inserted.getWeightKg())));
                    } else {
                        overlay.showStatus(I18n.tr("progress.status.saved",
                                String.format(Locale.ROOT, "%.1f", inserted.getWeightKg()),
                                String.format(Locale.ROOT, "%.1f", inserted.getBodyFatPct())));
                    }
                    onCloseLogSheet();
                },
                error -> overlay.showStatus(
                        I18n.tr("progress.error.save", error.getMessage())));
    }

    // ------------------------------------------------------------------
    // Chart and KPI derivation from the selected records
    // ------------------------------------------------------------------

    /** Re-derives KPIs, trajectory slices, composition and the timeline from real records. */
    private void refreshChartsAndKpis() {
        weightSeries = new M3DataSeries(I18n.tr("progress.series.weight"));
        bodyFatSeries = new M3DataSeries(I18n.tr("progress.series.bodyFat"));
        for (ProgressRecord record : selectedRecords) {
            String label = shortDate(record.getDate());
            weightSeries.getData().add(new M3DataPoint(label, round1(record.getWeightKg())));
            bodyFatSeries.getData().add(new M3DataPoint(label,
                    round1(record.getBodyFatPct())));
        }
        onHorizonChanged();

        if (selectedRecords.isEmpty()) {
            statCurrentWeight.setValue("—");
            statCurrentWeight.setDeltaText(I18n.tr("progress.stat.noReadings"));
            statBodyFat.setValue("—");
            statBodyFat.setDeltaText(I18n.tr("progress.stat.noReadings"));
            statLeanMass.setValue("—");
            statLeanMass.setDeltaText(I18n.tr("progress.stat.derivedFromLatest"));
            donutComposition.setCenterHeadline("—");
            donutComposition.setCenterSubtitle(I18n.tr("progress.donut.noRecords"));
            timelineAnthropometrics.getItems().clear();
            return;
        }

        ProgressRecord latest = selectedRecords.get(selectedRecords.size() - 1);
        Double target = latest.getTargetWeightKg();
        statCurrentWeight.setValue(I18n.tr("progress.value.kg",
                String.format(Locale.ROOT, "%.1f", latest.getWeightKg())));
        statCurrentWeight.setDeltaText(target == null
                ? I18n.tr("progress.stat.noTarget")
                : I18n.tr("progress.stat.target",
                        String.format(Locale.ROOT, "%.1f", target)));
        statBodyFat.setValue(I18n.tr("progress.value.percent",
                String.format(Locale.ROOT, "%.1f", latest.getBodyFatPct())));
        statBodyFat.setDeltaText(I18n.tr("progress.stat.latestReading"));
        double leanMass = latest.getWeightKg() * (1 - latest.getBodyFatPct() / 100.0);
        statLeanMass.setValue(I18n.tr("progress.value.kg",
                String.format(Locale.ROOT, "%.1f", leanMass)));
        statLeanMass.setDeltaText(I18n.tr("progress.stat.leanPct",
                String.format(Locale.ROOT, "%.1f", 100.0 - latest.getBodyFatPct())));
    }

    /** Rebuilds the composition donut and the tape timeline from the selected records. */
    private void refreshCompositionAndTimeline() {
        donutComposition.getRings().clear();
        compositionLegend.getChildren().removeIf(node ->
                node instanceof Label label && "body-small".equals(
                        label.getStyleClass().size() > 1
                                ? label.getStyleClass().get(1) : ""));
        if (selectedRecords.isEmpty()) {
            donutComposition.setCenterHeadline("—");
            donutComposition.setCenterSubtitle(I18n.tr("progress.donut.noRecords"));
            timelineAnthropometrics.getItems().clear();
            return;
        }
        ProgressRecord latest = selectedRecords.get(selectedRecords.size() - 1);
        double lean = latest.getWeightKg() * (1 - latest.getBodyFatPct() / 100.0);
        double fat = latest.getWeightKg() * latest.getBodyFatPct() / 100.0;
        donutComposition.setCenterHeadline(I18n.tr("progress.value.kg",
                String.format(Locale.ROOT, "%.1f", latest.getWeightKg())));
        donutComposition.setCenterSubtitle(I18n.tr("progress.donut.totalMass"));
        // Semantic role mapping, no hardcoded hex: lean mass = the favorable state → the
        // tertiary accent (green family under this seed), fat mass = the counter-state → the
        // error role.
        donutComposition.addRing(I18n.tr("progress.ring.lean"), lean, latest.getWeightKg(),
                UiKit.themeRole(ColorRole.TERTIARY));
        donutComposition.addRing(I18n.tr("progress.ring.fat"), fat, latest.getWeightKg(),
                UiKit.themeRole(ColorRole.ERROR));
        compositionLegend.getChildren().addAll(
                styledLabel(I18n.tr("progress.legend.lean",
                        String.format(Locale.ROOT, "%.1f", lean)), "body-small"),
                styledLabel(I18n.tr("progress.legend.fat",
                        String.format(Locale.ROOT, "%.1f", fat)), "body-small"));

        timelineAnthropometrics.getItems().clear();
        List<ProgressRecord> latestFirst = new java.util.ArrayList<>(selectedRecords);
        java.util.Collections.reverse(latestFirst);
        for (int i = 0; i < latestFirst.size(); i++) {
            ProgressRecord record = latestFirst.get(i);
            timelineAnthropometrics.addItem(record.getDate(),
                    i == 0 ? I18n.tr("progress.stat.latestReading")
                            : I18n.tr("progress.timeline.checkIn"),
                    I18n.tr("progress.timeline.entry",
                            String.format(Locale.ROOT, "%.1f", record.getWeightKg()),
                            String.format(Locale.ROOT, "%.1f", record.getBodyFatPct()))
                            + (record.getMeasurements() == null
                                    || record.getMeasurements().isBlank()
                                    ? "" : " · " + record.getMeasurements()),
                    i == 0 ? M3Timeline.Status.ACTIVE : M3Timeline.Status.COMPLETED);
        }
    }

    /** Shows only the records inside the selected horizon window (date-range based). */
    private void applyHorizon(int days) {
        LocalDate cutoff = LocalDate.now().minusDays(days);
        List<ProgressRecord> inRange = selectedRecords.stream()
                .filter(record -> !record.getDate().isBlank())
                .filter(record -> LocalDate.parse(record.getDate()).isAfter(cutoff)
                        || LocalDate.parse(record.getDate()).equals(cutoff))
                .collect(Collectors.toList());
        if (inRange.isEmpty() && !selectedRecords.isEmpty()) {
            // Older than the window: keep at least the latest reading visible.
            inRange = List.of(selectedRecords.get(selectedRecords.size() - 1));
        }
        weightSeries = new M3DataSeries(I18n.tr("progress.series.weight"));
        bodyFatSeries = new M3DataSeries(I18n.tr("progress.series.bodyFat"));
        for (ProgressRecord record : inRange) {
            String label = shortDate(record.getDate());
            weightSeries.getData().add(new M3DataPoint(label, round1(record.getWeightKg())));
            bodyFatSeries.getData().add(new M3DataPoint(label,
                    round1(record.getBodyFatPct())));
        }
        splineBiometrics.getSeriesList().setAll(weightSeries, bodyFatSeries);
    }

    /** "2026-11-21" → "11-21" chart labels. */
    private static String shortDate(String isoDate) {
        return isoDate.length() == 10 ? isoDate.substring(5) : isoDate;
    }

    private double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private Double parseDouble(M3TextField field, double min, double max) {
        try {
            double value = Double.parseDouble(field.getText().trim());
            return (value >= min && value <= max) ? Double.valueOf(value) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Navigates by firing the shell's own pinned rail button (same pathway as clicking the
     * rail). Outside the shell — standalone previews and tests — it answers with a
     * status message instead of pretending to navigate.
     */
    private void navigateViaShellRail(String railButtonId, String fallbackText) {
        Node railButton = findInScene(railButtonId);
        if (railButton instanceof ButtonBase button && !button.isDisabled()) {
            button.fire();
            return;
        }
        overlay.showStatus(fallbackText);
    }

    private Node findInScene(String id) {
        if (rootPane.getScene() == null) {
            return null;
        }
        Parent sceneRoot = rootPane.getScene().getRoot();
        return sceneRoot == null ? null : findById(sceneRoot, id);
    }

    /** Id-based tree search (no CSS dependency, unlike Node.lookup). */
    private Node findById(Parent parent, String id) {
        if (id.equals(parent.getId())) {
            return parent;
        }
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (id.equals(child.getId())) {
                return child;
            }
            if (child instanceof Parent childParent) {
                Node found = findById(childParent, id);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
