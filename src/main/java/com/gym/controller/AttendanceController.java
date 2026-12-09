package com.gym.controller;

import com.gym.dao.AttendanceDao;
import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.dao.TrainerDao;
import com.gym.data.AttendanceLedger;
import com.gym.exception.ValidationException;
import com.gym.model.Attendance;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.Trainer;
import com.gym.ui.CustomerTypeahead;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.UiKit;
import com.gym.util.PhoneUtil;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chart.M3GaugeChart;
import io.m3fx.controls.chart.M3Heatmap;
import io.m3fx.controls.data.M3DataTable;
import io.m3fx.controls.data.M3StatCard;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.effect.M3Scanline;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.controls.textfield.TextFieldVariant;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Controller for Fast-Lane Attendance &amp; Turnstile Gateway screen, running on
 * {@link AttendanceDao} (rules 5 and 19): the check-in stream is today's real attendance rows,
 * the occupancy KPI is the real currently-inside count against the documented safety cap, the
 * manual lookup resolves members by id or phone through {@link CustomerDao} (+ {@link PhoneUtil}
 * shaped input), and every check-in/out goes through {@link Data#submit} with the DAO owning
 * rule 5 (ACTIVE customer + unexpired ACTIVE membership; a same-day re-check-in updates the
 * existing row instead of inserting a duplicate). Corrections (rule 19) rewrite a row's times
 * in place — records are never deleted.
 *
 * <p>The node tree is loaded from {@code attendance.fxml} (Scene Builder compatible, controller
 * {@code @FXML} fields) and wired in {@link #wireView()}: top bar, bento command grid (gauge HUD, peak-hours heatmap, scanner
 * viewport, member dossier, live check-in stream).
 */
public class AttendanceController implements ScreenController {

    /** The facility's documented occupancy cap (single source for the gauge and the KPI copy). */
    static final int SAFETY_CAP = 200;

    /**
     * Peak-hours heatmap grid: seven weekday rows against the gym's 06:00-21:00 opening window,
     * the same window the availability and coach screens plot.
     */
    static final int DENSITY_FIRST_HOUR = 6;
    static final int DENSITY_HOURS = 16;

    /** Matches the time format the stream rows use ("07:02"), so corrections stay uniform. */
    private static final String TIME_PATTERN = "^([01]\\d|2[0-3]):[0-5]\\d$";

    // ---- View fields (injected from the screen FXML) ----
    @FXML private StackPane viewRoot;
    @FXML private Label lblCurrentDate;
    @FXML private M3StatCard cardInsideCount;
    @FXML private M3GaugeChart occupancyGauge;
    @FXML private M3Heatmap peakHoursHeatmap;
    @FXML private M3Card memberDossierCard;
    @FXML private Label lblScanResult;
    @FXML private Label lblScanTimestamp;
    @FXML private Label lblScannedMemberName;
    @FXML private Label lblScannedPlanInfo;
    @FXML private Label lblAssignedTrainer;
    @FXML private M3TextField txtMemberLookup;
    @FXML private M3DataTable<AttendanceRow> attendanceDataTable;
    @FXML private M3Button emptyStreamAction;
    @FXML private M3Button btnDailyReportAction;
    @FXML private M3Scanline turnstileScanline;
    @FXML private M3Button btnManualCheckIn;
    @FXML private M3Button btnManualCheckOut;
    /** Content host around the bento grid for the Data.loadAsync loading/error states. */
    @FXML private StackPane contentHost;

    // ---- Responsive layout (width-class reflow, shared nodes — see applyAttendanceLayout) ----
    /** Desktop top row: title, spacer, date and the report action share one line. */
    @FXML private HBox topRow;
    /** Compact counterpart of the top row: the SAME nodes stacked (title above controls). */
    @FXML private VBox topStack;
    /** The date/report controls row of the compact top stack. */
    @FXML private HBox topInfoRow;
    /** The wrapping screen title, shared by both top-bar layouts. */
    @FXML private Label topTitle;
    /** The desktop top row's grow spacer (moved back in on the expanded swap). */
    @FXML private Region topSpacer;
    /** The top bar container (the row/stack swap target). */
    @FXML private VBox topBarBox;
    /** Desktop bento grid: the four sections in the 42/58 command grid. */
    @FXML private GridPane bentoGrid;
    /** Compact counterpart of the bento grid: the SAME sections stacked full-width. */
    @FXML private VBox compactStack;
    /** The bento's shared sections, moved between the grid and the compact stack. */
    @FXML private HBox occupancyHud;
    @FXML private VBox heatmapCard;
    @FXML private VBox scannerColumn;
    @FXML private VBox streamCard;
    /** Shown inside the stream card when today has no check-in rows yet. */
    @FXML private VBox emptyStreamState;
    /** Current window width class driving the top-bar and bento swaps. */
    private WindowSizeClass attendanceWidthClass = WindowSizeClass.EXPANDED;

    /** Hosts M3 status messages and dialogs for this screen (attached to the scene root at runtime). */
    private M3Overlay feedback;
    /** The gateway lookup field's typeahead: name, member id or phone, shared with finance. */
    private CustomerTypeahead customerTypeahead;

    /** Every row of the last snapshot, unfiltered: the search box filters a copy of this list. */
    private final List<AttendanceRow> loadedRows = new ArrayList<>();

    /** One visible stream row: a real attendance row joined with its member display strings. */
    record AttendanceRow(int id, int customerId, String time, String member, String plan,
                         String status) {
    }

    /** The result of one turnstile action, rendered into the dossier and the status message. */
    private record GateOutcome(Kind kind, Customer customer, String message,
                               String planLine, String coachName) {
        enum Kind { CHECKED_IN, RE_CHECKED_IN, CHECKED_OUT, NO_OPEN_VISIT, NOT_FOUND, BLOCKED }

        /** An outcome that carries no member dossier (nothing resolved, or the gate refused). */
        GateOutcome(Kind kind, Customer customer, String message) {
            this(kind, customer, message, null, null);
        }
    }

    /**
     * Builds the complete Fast-Lane Attendance view and initializes all behavior. Same ordering
     * semantics the FXMLLoader used to provide: the node tree exists and every field is assigned
     * before the former {@code initialize()} work runs.
     */
    public AttendanceController() {
        viewRoot = FxmlSupport.load(this, "attendance");
        wireView();

        lblCurrentDate.setText(LocalDate.now().toString());
        feedback = UiKit.installFeedback(viewRoot);
        loadSnapshot();

    }

    /**
     * Wires behavior onto the nodes loaded from {@code attendance.fxml}: node ids, handlers,
     * table columns and the width-class reflow that swaps the top bar and bento grid.
     */
    private void wireView() {
        lblCurrentDate.setId("lblCurrentDate");
        cardInsideCount.setId("cardInsideCount");
        occupancyGauge.setId("occupancyGauge");
        peakHoursHeatmap.setId("peakHoursHeatmap");
        peakHoursHeatmap.setDimensions(7, DENSITY_HOURS);
        // The gauge plots a headcount against the safety cap, so its unit is that cap: the
        // control's default "%" printed "42%" while the needle sat at 42/200 (21%).
        occupancyGauge.setUnit(occupancyGaugeUnit());
        peakHoursHeatmap.setRowLabels(java.util.List.of(I18n.tr("trainers.day.mon"),
                I18n.tr("trainers.day.tue"), I18n.tr("trainers.day.wed"), I18n.tr("trainers.day.thu"),
                I18n.tr("trainers.day.fri"), I18n.tr("trainers.day.sat"), I18n.tr("trainers.day.sun")));
        memberDossierCard.setId("memberDossierCard");
        lblScanResult.setId("lblScanResult");
        lblScanTimestamp.setId("lblScanTimestamp");
        lblScannedMemberName.setId("lblScannedMemberName");
        lblScannedPlanInfo.setId("lblScannedPlanInfo");
        lblAssignedTrainer.setId("lblAssignedTrainer");
        txtMemberLookup.setId("txtMemberLookup");
        attendanceDataTable.setId("attendanceDataTable");
        btnDailyReportAction.setId("btnDailyReportAction");
        turnstileScanline.setId("turnstileScanline");
        btnManualCheckIn.setId("btnManualCheckIn");
        btnManualCheckOut.setId("btnManualCheckOut");

        // Runtime values the markup cannot carry.
        cardInsideCount.setDeltaText(I18n.tr("attendance.kpi.inside.delta", SAFETY_CAP));
        cardInsideCount.setValue("—");
        lblScanTimestamp.setText(clockText());
        btnDailyReportAction.setOnAction(e -> onDailyReportClick());
        btnManualCheckIn.setOnAction(e -> onManualCheckInClick());
        btnManualCheckOut.setOnAction(e -> onManualCheckOutClick());
        emptyStreamAction.setOnAction(e -> txtMemberLookup.requestFocus());
        // Typing in the gateway field filters the member directory by name, member id or phone and
        // opens the matches under the field. Picking one fills the field with the member id this
        // page's own resolveMember() reads, so Check-In and Check-Out work off it unchanged.
        customerTypeahead = CustomerTypeahead.install(txtMemberLookup,
                customer -> String.valueOf(customer.getId()),
                picked -> {
                    txtMemberLookup.setError(false);
                    txtMemberLookup.setSupportingText(I18n.tr("attendance.lookup.helper"));
                });

        // Plan carries "ACTIVE · valid until 2027-09-08" (~230px): 240 renders the whole
        // validity date at the desktop stream width instead of "valid until 2027-…".
        attendanceDataTable.getColumns().addAll(List.of(
                new M3DataTable.Column<>(I18n.tr("attendance.column.time"), AttendanceRow::time, 110),
                new M3DataTable.Column<>(I18n.tr("attendance.column.member"), AttendanceRow::member, 180),
                new M3DataTable.Column<>(I18n.tr("attendance.column.plan"), AttendanceRow::plan, 240),
                new M3DataTable.Column<>(I18n.tr("attendance.column.status"), AttendanceRow::status, 110)));

        // Compact counterparts of the desktop row and grid: the SAME nodes stacked. The stack
        // starts empty; applyAttendanceLayout moves the nodes on the first class swap.

        // Width-class listener (library breakpoints, same pattern as the dashboard's
        // applyDashboardLayout). Deferred with Platform.runLater so the children lists are
        // never mutated re-entrantly mid-layout.
        viewRoot.widthProperty().addListener((obs, oldWidth, width) -> {
            double w = width.doubleValue();
            if (w <= 0) {
                return;
            }
            WindowSizeClass next = WindowSizeClass.forWidth(w);
            if (next == attendanceWidthClass) {
                return;
            }
            attendanceWidthClass = next;
            javafx.application.Platform.runLater(this::applyAttendanceLayout);
        });
    }

    /**
     * Applies the current width class to the top bar and the bento command grid by swapping
     * between two layouts that SHARE the same nodes: desktop widths keep the side-by-side
     * title row and the 42/58 command grid, compact widths stack the title above its controls
     * and the four sections full-width. Compact covers COMPACT and MEDIUM: the manual-row
     * field + two buttons and the stream's four columns never fit the 42% column at
     * 600-840dp without slivering. Idempotent fills, so repeated swaps are safe.
     */
    private void applyAttendanceLayout() {
        boolean compact = attendanceWidthClass != WindowSizeClass.EXPANDED;
        if (compact) {
            topInfoRow.getChildren().setAll(lblCurrentDate, btnDailyReportAction);
            topStack.getChildren().setAll(topTitle, topInfoRow);
            topBarBox.getChildren().set(0, topStack);
            if (compactStack.getChildren().isEmpty()) {
                compactStack.getChildren().setAll(
                        occupancyHud, heatmapCard, scannerColumn, streamCard);
            }
            contentHost.getChildren().set(0, compactStack);
            return;
        }
        topRow.getChildren().setAll(topTitle, topSpacer, lblCurrentDate, btnDailyReportAction);
        HBox.setHgrow(topSpacer, Priority.ALWAYS);
        topBarBox.getChildren().set(0, topRow);
        if (bentoGrid.getChildren().isEmpty()) {
            bentoGrid.add(occupancyHud, 0, 0);
            bentoGrid.add(heatmapCard, 1, 0);
            bentoGrid.add(scannerColumn, 0, 1);
            bentoGrid.add(streamCard, 1, 1);
        }
        contentHost.getChildren().set(0, bentoGrid);
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }

    // ------------------------------------------------------------------
    // Snapshot (the single FX-touching step is applySnapshot)
    // ------------------------------------------------------------------

    /** Re-queries today's attendance and the member/plan joins, then applies the result. */
    private void loadSnapshot() {
        Data.loadAsync(contentHost,
                () -> {
                    Data.ensureReady();
                    return buildSnapshot();
                },
                snapshot -> {
                    // Restore whichever workspace layout the width class currently selects
                    // (the compact stack replaces the desktop grid below the EXPANDED
                    // breakpoint — the same rule applyAttendanceLayout swaps on).
                    contentHost.getChildren().set(0, attendanceWidthClass
                            != WindowSizeClass.EXPANDED ? compactStack : bentoGrid);
                    applySnapshot(snapshot);
                },
                error -> contentHost.getChildren().setAll(com.gym.ui.UiKit.errorState(
                        error.getMessage() == null ? error.toString() : error.getMessage(),
                        this::loadSnapshot)));
    }

    /**
     * Off-FX snapshot: today's real attendance rows joined with member names and plan lines,
     * the real currently-inside count, and the week's check-in density for the peak-hours
     * heatmap.
     */
    private AttendanceSnapshot buildSnapshot() throws Exception {
        Data.ensureReady();
        String today = LocalDate.now().toString();
        AttendanceDao attendanceDao = new AttendanceDao();
        CustomerDao customerDao = new CustomerDao();
        MembershipDao membershipDao = new MembershipDao();
        List<AttendanceRow> rows = new ArrayList<>();
        List<Attendance> allAttendance = attendanceDao.findAll();
        int inside = AttendanceLedger.insideNow(allAttendance);
        for (Attendance attendance : allAttendance) {
            if (!today.equals(attendance.getDate())) {
                continue;
            }
            Customer customer = customerDao.findById(attendance.getCustomerId());
            String name = customer != null ? customer.getFullName()
                    : I18n.tr("attendance.row.memberFallback", attendance.getCustomerId());
            String plan = planLine(membershipDao.findByCustomerId(attendance.getCustomerId()));
            String in = attendance.getCheckIn() == null ? "" : attendance.getCheckIn();
            String out = attendance.getCheckOut() == null || attendance.getCheckOut().isBlank()
                    ? "" : attendance.getCheckOut();
            String time = out.isEmpty() ? in : in + " → " + out;
            rows.add(new AttendanceRow(attendance.getId(), attendance.getCustomerId(),
                    time, name, plan,
                    out.isEmpty() ? I18n.tr("attendance.status.checkedIn")
                            : I18n.tr("attendance.status.checkedOut")));
        }
        rows.sort(AttendanceController::newestFirst);
        return new AttendanceSnapshot(rows, inside,
                weekHourlyDensity(allAttendance, LocalDate.now()));
    }

    static int newestFirst(AttendanceRow a, AttendanceRow b) {
        int byTime = b.time().compareTo(a.time());
        return byTime != 0 ? byTime : Integer.compare(b.id(), a.id());
    }

    /** The member's plan line, preferring an ACTIVE unexpired membership over older ones. */
    private static String planLine(List<Membership> memberships) {
        if (memberships == null || memberships.isEmpty()) {
            return I18n.tr("attendance.plan.none");
        }
        Membership best = null;
        for (Membership membership : memberships) {
            if (membership.getStatus() == MembershipStatus.ACTIVE) {
                best = membership;
                break;
            }
            if (best == null) {
                best = membership;
            }
        }
        return best == null ? I18n.tr("attendance.plan.none")
                : I18n.tr("attendance.plan.valid", membershipStatusName(best), best.getEndDate());
    }

    private static String membershipStatusName(Membership membership) {
        return membership.getStatus() == null ? "—" : I18n.tr("membership.status.name." + membership.getStatus().name());
    }

    /** The immutable snapshot applied on the FX thread. */
    private record AttendanceSnapshot(List<AttendanceRow> rows, int inside, double[][] weekDensity) {
    }

    /** The gauge's unit: the cap the headcount is measured against, not a percentage. */
    static String occupancyGaugeUnit() {
        return "/" + SAFETY_CAP;
    }

    /**
     * Check-ins per weekday and hour for the week containing {@code today}, normalized to the
     * busiest cell so the heatmap's 0..1 ramp has a meaning. The rows are Mon..Sun and the
     * columns 06:00..21:00, matching the grid {@link #wireView()} gives the control. A row
     * outside that week, or a check-in outside the opening window, has no cell in this grid and
     * is not plotted.
     */
    static double[][] weekHourlyDensity(List<Attendance> records, LocalDate today) {
        int[][] counts = new int[7][DENSITY_HOURS];
        if (records != null) {
            LocalDate monday = today.with(java.time.DayOfWeek.MONDAY);
            int peak = 0;
            for (Attendance record : records) {
                if (record == null || record.getDate() == null || record.getCheckIn() == null) {
                    continue;
                }
                LocalDate date;
                try {
                    date = LocalDate.parse(record.getDate().trim());
                } catch (RuntimeException malformedDate) {
                    continue;
                }
                long day = java.time.temporal.ChronoUnit.DAYS.between(monday, date);
                if (day < 0 || day > 6) {
                    continue;
                }
                int hour;
                try {
                    hour = Integer.parseInt(record.getCheckIn().trim().substring(0, 2));
                } catch (RuntimeException malformedTime) {
                    continue;
                }
                int column = hour - DENSITY_FIRST_HOUR;
                if (column < 0 || column >= DENSITY_HOURS) {
                    continue;
                }
                counts[(int) day][column]++;
                peak = Math.max(peak, counts[(int) day][column]);
            }
            if (peak == 0) {
                return new double[7][DENSITY_HOURS];
            }
            double[][] density = new double[7][DENSITY_HOURS];
            for (int day = 0; day < 7; day++) {
                for (int column = 0; column < DENSITY_HOURS; column++) {
                    density[day][column] = counts[day][column] * 1.0 / peak;
                }
            }
            return density;
        }
        return new double[7][DENSITY_HOURS];
    }

    /** The only FX-touching step of a load: fills the stream, KPIs, gauge and heatmap. */
    private void applySnapshot(AttendanceSnapshot snapshot) {
        loadedRows.clear();
        loadedRows.addAll(snapshot.rows());
        attendanceDataTable.getItems().setAll(snapshot.rows());
        // "No check-ins yet today" answers the empty SNAPSHOT; a filter that removes every
        // row keeps the table's own "No matching items" answer instead.
        showStreamEmptyState(snapshot.rows().isEmpty());
        cardInsideCount.setValue(String.valueOf(snapshot.inside()));
        occupancyGauge.setValue(snapshot.inside());
        // The card is titled "HOURLY ATTENDANCE DENSITY (PEAK HOURS)" and used to be handed no
        // values at all: the snapshot computed the hourly load and threw it away.
        double[][] density = snapshot.weekDensity();
        for (int day = 0; day < 7; day++) {
            for (int column = 0; column < DENSITY_HOURS; column++) {
                peakHoursHeatmap.setValue(day, column, density[day][column]);
            }
        }
    }

    /** Shows/hides the stream's designed empty state (managed, so it claims layout space). */
    private void showStreamEmptyState(boolean visible) {
        emptyStreamState.setVisible(visible);
        emptyStreamState.setManaged(visible);
    }

    // ------------------------------------------------------------------
    // Event handlers
    // ------------------------------------------------------------------

    /** Opens the daily report dialog computed from the real today rows. */
    public void onDailyReportClick() {
        showDailyReport();
    }

    /** Manual check-in through the member lookup field (validation inline + status message). */
    public void onManualCheckInClick() {
        performCheckIn(lookupQuery());
    }

    /** Manual check-out through the member lookup field (validation inline + status message). */
    public void onManualCheckOutClick() {
        performCheckOut(lookupQuery());
    }

    /** Programmatic check-in using the member lookup field (same core as the manual button). */
    public void onCheckIn() {
        performCheckIn(lookupQuery());
    }

    /** Programmatic check-in for a member id (rule 5 enforced by the DAO). */
    public void onCheckIn(int customerId) {
        txtMemberLookup.setText(String.valueOf(customerId));
        performCheckIn(lookupQuery());
    }

    /** Programmatic check-out using the member lookup field (same core as the manual button). */
    public void onCheckOut() {
        performCheckOut(lookupQuery());
    }

    /** Programmatic check-out for a member id. */
    public void onCheckOut(int customerId) {
        txtMemberLookup.setText(String.valueOf(customerId));
        performCheckOut(lookupQuery());
    }

    /**
     * Capture seam: fills the lookup field the way typing does, with the suggestion list open, so a
     * still can show the typeahead. Not part of the page's behaviour.
     *
     * @param query the partial text to put in the field
     */
    /** Capture probe: the lookup list's text, contents and place. */
    public void showLookupSuggestionsForCapture(String query) {
        customerTypeahead.showSuggestionsForCapture(query);
    }

    /** Opens the daily report dialog for today. */
    public void showDailyReport() {
        showDailyReport(LocalDate.now().toString());
    }

    /** Opens the daily report dialog for the given ISO date, counted from that day's own rows. */
    public void showDailyReport(String date) {
        String day = reportDate(date);
        Data.submit(
                () -> {
                    Data.ensureReady();
                    return new AttendanceDao().findAll();
                },
                rows -> showDailyReportDialog(day,
                        dailyReportCounts(rows, LocalDate.parse(day), LocalDate.now())),
                error -> feedback.showStatus(error.getMessage() == null
                        ? error.toString() : error.getMessage()));
    }

    private static String reportDate(String date) {
        if (date != null) {
            try {
                return LocalDate.parse(date.trim()).toString();
            } catch (RuntimeException notADate) {
                return LocalDate.now().toString();
            }
        }
        return LocalDate.now().toString();
    }

    private void showDailyReportDialog(String day, DailyReportCounts counts) {
        Label intro = new Label(I18n.tr("attendance.report.intro", day));
        intro.setWrapText(true);
        VBox content = new VBox(8, intro,
                reportLine(I18n.tr("attendance.report.uniqueMembers"),
                        I18n.tr("attendance.report.distinct", counts.distinctMembers())),
                reportLine(I18n.tr("attendance.report.checkIns"),
                        String.valueOf(counts.checkIns())),
                reportLine(I18n.tr("attendance.report.checkOuts"),
                        String.valueOf(counts.checkOuts())),
                reportLine(I18n.tr("attendance.report.currentlyInside"),
                        I18n.tr("attendance.report.capValue", counts.inside(), SAFETY_CAP)));
        content.setPrefWidth(380);
        M3Button close = M3Button.text(I18n.tr("attendance.dialog.close"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("attendance.report.title"), content, close);
        dialog.setDefaultAction(close::activate);
        close.setOnAction(e -> dialog.hide());
        feedback.showDialog(dialog);
    }

    record DailyReportCounts(int checkIns, int checkOuts, int distinctMembers, int inside) {
    }

    static DailyReportCounts dailyReportCounts(List<Attendance> rows, LocalDate day,
                                               LocalDate today) {
        if (rows == null || day == null) {
            return new DailyReportCounts(0, 0, 0, 0);
        }
        String wanted = day.toString();
        String previous = day.minusDays(1).toString();
        boolean reportIsToday = today != null && day.equals(today);
        int checkIns = 0;
        int checkOuts = 0;
        int inside = 0;
        java.util.Set<Integer> members = new java.util.HashSet<>();
        for (Attendance row : rows) {
            if (row == null || row.getDate() == null) {
                continue;
            }
            String date = row.getDate().trim();
            String checkIn = row.getCheckIn() == null ? "" : row.getCheckIn().trim();
            String checkOut = row.getCheckOut() == null ? "" : row.getCheckOut().trim();
            boolean open = checkOut.isEmpty();
            if (wanted.equals(date)) {
                checkIns++;
                members.add(row.getCustomerId());
                if (!open && (checkIn.isEmpty() || checkOut.compareTo(checkIn) >= 0)) {
                    checkOuts++;
                }
            } else if (previous.equals(date) && !open && !checkIn.isEmpty()
                    && checkOut.compareTo(checkIn) < 0) {
                checkOuts++;
            }
            if (open && (reportIsToday || wanted.equals(date))) {
                inside++;
            }
        }
        return new DailyReportCounts(checkIns, checkOuts, members.size(), inside);
    }

    /** Opens the correction dialog for the stream row the member activated (rule 19). */
    public void onCorrectRecord(AttendanceRow row) {
        correctRow(row);
    }

    /** Opens the correction dialog for a row carrying the given attendance id. */
    public void onCorrectRecord(int attendanceId) {
        attendanceDataTable.getItems().stream()
                .filter(row -> row.id() == attendanceId)
                .findFirst()
                .ifPresent(this::correctRow);
    }

    // ------------------------------------------------------------------
    // Turnstile cores (rule 5 gate; every mutation through Data.submit)
    // ------------------------------------------------------------------

    /** Check-in core: resolves the member, applies the rule-5 gate, persists the visit. */
    private void performCheckIn(String query) {
        if (requireLookup(query)) {
            return;
        }
        Data.submit(
                () -> {
                    Customer customer = resolveMember(query);
                    if (customer == null) {
                        return new GateOutcome(GateOutcome.Kind.NOT_FOUND, null,
                                I18n.tr("attendance.gate.notFound", query));
                    }
                    String reason = rule5Reason(customer);
                    if (reason != null) {
                        return new GateOutcome(GateOutcome.Kind.BLOCKED, customer, reason);
                    }
                    String now = clockText();
                    String today = LocalDate.now().toString();
                    AttendanceDao dao = new AttendanceDao();
                    boolean reEntry = false;
                    for (Attendance existing : dao.findByCustomerId(customer.getId())) {
                        if (today.equals(existing.getDate())) {
                            reEntry = true;
                            break;
                        }
                    }
                    // Rule 5's write belongs to the DAO: recordCheckIn reuses the same-day row,
                    // keeps the first arrival time and clears the check-out. The screen used to
                    // write that itself, and its copy overwrote the arrival time on every re-entry.
                    dao.recordCheckIn(customer.getId(), today, now);
                    String[] dossier = dossierLines(customer);
                    return new GateOutcome(reEntry ? GateOutcome.Kind.RE_CHECKED_IN
                            : GateOutcome.Kind.CHECKED_IN, customer, now, dossier[0], dossier[1]);
                },
                outcome -> {
                    applyOutcome(outcome);
                    loadSnapshot();
                },
                error -> feedback.showStatus(I18n.tr("attendance.status.checkInFailed", error.getMessage())));
    }

    /** Check-out core: closes today's open visit for the resolved member. */
    private void performCheckOut(String query) {
        if (requireLookup(query)) {
            return;
        }
        Data.submit(
                () -> {
                    Customer customer = resolveMember(query);
                    if (customer == null) {
                        return new GateOutcome(GateOutcome.Kind.NOT_FOUND, null,
                                I18n.tr("attendance.gate.notFound", query));
                    }
                    String now = clockText();
                    String today = LocalDate.now().toString();
                    AttendanceDao dao = new AttendanceDao();
                    Attendance open = null;
                    for (Attendance existing : dao.findByCustomerId(customer.getId())) {
                        if (existing.getCheckOut() == null || existing.getCheckOut().isBlank()) {
                            if (open == null || existing.getDate().compareTo(open.getDate()) > 0) {
                                open = existing;
                            }
                        }
                    }
                    if (open != null) {
                        String visitDate = open.getDate() == null ? "" : open.getDate().trim();
                        String visitIn = open.getCheckIn() == null ? "" : open.getCheckIn().trim();
                        open.setCheckOut(now);
                        dao.update(open);
                        String[] dossier = dossierLines(customer);
                        String stamp = visitDate.isEmpty() || visitDate.equals(today)
                                ? now
                                : visitDate + " " + visitIn + " \u2192 " + now;
                        return new GateOutcome(GateOutcome.Kind.CHECKED_OUT, customer, stamp,
                                dossier[0], dossier[1]);
                    }
                    return new GateOutcome(GateOutcome.Kind.NO_OPEN_VISIT, customer,
                            I18n.tr("attendance.gate.noOpenVisit", customer.getFullName()));
                },
                outcome -> {
                    applyOutcome(outcome);
                    loadSnapshot();
                },
                error -> feedback.showStatus(I18n.tr("attendance.status.checkOutFailed", error.getMessage())));
    }

    /**
     * Renders one turnstile outcome: the dossier headline reflects the gate state (ACCESS
     * GRANTED / CHECKED OUT / ACCESS DENIED / NOT FOUND) with the real member, plan, validity
     * and assigned coach.
     */
    private void applyOutcome(GateOutcome outcome) {
        lblScanTimestamp.setText(clockText());
        if (outcome.message() != null && (outcome.kind() == GateOutcome.Kind.NOT_FOUND
                || outcome.kind() == GateOutcome.Kind.BLOCKED
                || outcome.kind() == GateOutcome.Kind.NO_OPEN_VISIT)) {
            feedback.showStatus(outcome.message());
        }
        switch (outcome.kind()) {
            case CHECKED_IN -> lblScanResult.setText(I18n.tr("attendance.gate.granted"));
            case RE_CHECKED_IN -> lblScanResult.setText(I18n.tr("attendance.gate.grantedRecheck"));
            case CHECKED_OUT -> lblScanResult.setText(I18n.tr("attendance.gate.checkedOut"));
            case NO_OPEN_VISIT -> lblScanResult.setText(I18n.tr("attendance.gate.noOpenVisitTitle"));
            case NOT_FOUND -> lblScanResult.setText(I18n.tr("attendance.gate.notFoundTitle"));
            case BLOCKED -> lblScanResult.setText(I18n.tr("attendance.gate.denied"));
        }
        Customer customer = outcome.customer();
        if (customer == null) {
            lblScannedMemberName.setText(outcome.message());
            lblScannedPlanInfo.setText(I18n.tr("attendance.dossier.retry"));
            lblAssignedTrainer.setText(I18n.tr("attendance.dossier.coachNone"));
            return;
        }
        lblScannedMemberName.setText(I18n.tr("attendance.dossier.memberId", customer.getFullName(),
                customer.getId()));
        lblScannedPlanInfo.setText(outcome.planLine() == null
                ? I18n.tr("attendance.plan.dash") : outcome.planLine());
        lblAssignedTrainer.setText(I18n.tr("attendance.dossier.coach",
                outcome.coachName() == null ? "—" : outcome.coachName()));
        if (outcome.message() != null && !outcome.message().isBlank()
                && outcome.kind() != GateOutcome.Kind.NO_OPEN_VISIT) {
            lblScanTimestamp.setText(outcome.message());
        }
    }

    /**
     * The member's plan line and assigned coach, resolved on the calling (background) thread.
     * These used to be read from the DAO inside the FX callback, which put two JDBC round trips
     * on the JavaFX thread for every turnstile action. A failed read still degrades to a dash, so
     * a completed check-in is never reported as an error because its label could not be built.
     *
     * @return {plan line, coach name}; the coach is "—" when the member has none
     */
    private String[] dossierLines(Customer customer) {
        String plan;
        try {
            plan = planLine(new MembershipDao().findByCustomerId(customer.getId()));
        } catch (Exception e) {
            plan = null;
        }
        String coach = "—";
        if (customer.getTrainerId() != null) {
            try {
                Trainer trainer = new TrainerDao().findById(customer.getTrainerId());
                if (trainer != null) {
                    coach = trainer.getFullName();
                }
            } catch (Exception e) {
                coach = "—";
            }
        }
        return new String[] {plan == null ? I18n.tr("attendance.plan.dash") : plan, coach};
    }

    /**
     * The rule-5 gate with per-condition copy, mirroring the DAO's own validation messages:
     * the customer must be ACTIVE and hold an unexpired ACTIVE membership for today.
     *
     * @return the blocking reason, or null when the member may check in
     */
    private String rule5Reason(Customer customer) {
        // Null status reads as ACTIVE, matching the roster's own normalization.
        CustomerStatus status = customer.getStatus() == null
                ? CustomerStatus.ACTIVE : customer.getStatus();
        if (status != CustomerStatus.ACTIVE) {
            return I18n.tr("attendance.gate.blockedStatus",
                    I18n.tr("customer.status.name." + status.name()));
        }
        String today = LocalDate.now().toString();
        boolean hasActive = false;
        try {
            for (Membership membership : new MembershipDao().findByCustomerId(customer.getId())) {
                if (membership.getStatus() == MembershipStatus.ACTIVE
                        && membership.getEndDate() != null
                        && membership.getEndDate().compareTo(today) >= 0) {
                    hasActive = true;
                    break;
                }
            }
        } catch (Exception e) {
            return I18n.tr("attendance.gate.blockedVerify");
        }
        if (!hasActive) {
            return I18n.tr("attendance.gate.blockedMembership", today);
        }
        return null;
    }

    /**
     * Resolves a lookup query to a member: a plain number is the member id, an
     * Egyptian-mobile-shaped string matches the registered phone, anything else is rejected.
     */
    private Customer resolveMember(String query) throws Exception {
        CustomerDao dao = new CustomerDao();
        String trimmed = query.trim();
        if (trimmed.matches("\\d+")) {
            return dao.findById(Integer.parseInt(trimmed));
        }
        if (PhoneUtil.isValid(trimmed)) {
            for (Customer customer : dao.findAll()) {
                if (trimmed.equals(customer.getPhone() == null ? "" : customer.getPhone().trim())) {
                    return customer;
                }
            }
            return null;
        }
        // Neither an id nor a phone: let the caller know via the not-found path.
        return null;
    }

    /**
     * Rule-19 correction dialog: rewrites the row's check-in/check-out times in place via
     * {@code AttendanceDao.update}. Records are never deleted (rule 19).
     */
    private void correctRow(AttendanceRow row) {
        if (row == null) {
            feedback.showStatus(I18n.tr("attendance.status.activateRow"));
            return;
        }
        M3TextField inField = new M3TextField(I18n.tr("attendance.correct.inField"),
                TextFieldVariant.OUTLINED);
        inField.setText(row.time().split(" → ")[0]);
        M3TextField outField = new M3TextField(I18n.tr("attendance.correct.outField"),
                TextFieldVariant.OUTLINED);
        outField.setText(row.time().contains(" → ") ? row.time().split(" → ")[1] : "");
        Label note = new Label(I18n.tr("attendance.correct.note"));
        note.setWrapText(true);
        note.getStyleClass().add("body-small");
        M3Button cancel = M3Button.text(I18n.tr("attendance.correct.cancel"));
        M3Button correct = M3Button.text(I18n.tr("attendance.correct.confirm"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("attendance.correct.title", row.id()),
                new VBox(10, new Label(I18n.tr("attendance.correct.member", row.member())),
                        inField, outField, note),
                cancel, correct);
        dialog.setDefaultAction(correct::activate);
        cancel.setOnAction(e -> dialog.hide());
        correct.setOnAction(e -> {
            String in = inField.getText() == null ? "" : inField.getText().trim();
            String out = outField.getText() == null ? "" : outField.getText().trim();
            if (!in.matches(TIME_PATTERN) || (!out.isEmpty() && !out.matches(TIME_PATTERN))) {
                inField.setError(true);
                inField.setSupportingText(I18n.tr("attendance.correct.formatError"));
                return;
            }
            dialog.hide();
            Data.submit(
                    () -> {
                        AttendanceDao dao = new AttendanceDao();
                        Attendance record = dao.findById(row.id());
                        if (record == null) {
                            throw new ValidationException(
                                    I18n.tr("attendance.error.gone", row.id()));
                        }
                        record.setCheckIn(in);
                        record.setCheckOut(out.isEmpty() ? null : out);
                        dao.update(record);
                        return record;
                    },
                    record -> {
                        loadSnapshot();
                        feedback.showStatus(out.isEmpty()
                                ? I18n.tr("attendance.status.correctedIn", row.id(), row.member(), in)
                                : I18n.tr("attendance.status.correctedFull", row.id(),
                                        row.member(), in, out));
                    },
                    error -> {
                        loadSnapshot();
                        feedback.showStatus(I18n.tr("attendance.status.correctFailed", error.getMessage()));
                    });
        });
        feedback.showDialog(dialog);
    }

    // ------------------------------------------------------------------
    // Stream helpers
    // ------------------------------------------------------------------

    /** Validates the lookup query inline and reports it; true when the input was rejected. */
    private boolean requireLookup(String query) {
        boolean ok = query != null && !query.isBlank();
        txtMemberLookup.setError(!ok);
        txtMemberLookup.setSupportingText(ok
                ? I18n.tr("attendance.lookup.helperActive")
                : I18n.tr("attendance.lookup.enterId"));
        if (ok) {
            return false;
        }
        feedback.showStatus(I18n.tr("attendance.lookup.enterId"));
        return true;
    }

    /** The lookup field's current query (never null). */
    private String lookupQuery() {
        return txtMemberLookup.getText() == null ? "" : txtMemberLookup.getText().trim();
    }

    /**
     * Puts the rows of the last snapshot on the table. Narrowing the stream is the table's own
     * search, which filters what it holds and brings the rest back when it is cleared; the page
     * keeps no filter box of its own, so there is one place to type in.
     */
    private void refreshStream() {
        attendanceDataTable.getItems().setAll(loadedRows);
        showStreamEmptyState(loadedRows.isEmpty());
    }

    private static String clockText() {
        return LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
    }

    /** One headline/supporting line of the report dialog. */
    private Label reportLine(String headline, String value) {
        Label line = new Label(I18n.tr("attendance.report.line", headline, value));
        line.setWrapText(true);
        return line;
    }

}
