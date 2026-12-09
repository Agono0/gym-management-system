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
import com.gym.ui.Dialogs;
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

public class AttendanceController implements ScreenController {

    static final int SAFETY_CAP = 200;

    static final int DENSITY_FIRST_HOUR = 6;
    static final int DENSITY_HOURS = 16;

    private static final String TIME_PATTERN = "^([01]\\d|2[0-3]):[0-5]\\d$";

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
    @FXML private StackPane contentHost;

    @FXML private HBox topRow;
    @FXML private VBox topStack;
    @FXML private HBox topInfoRow;
    @FXML private Label topTitle;
    @FXML private Region topSpacer;
    @FXML private VBox topBarBox;
    @FXML private GridPane bentoGrid;
    @FXML private VBox compactStack;
    @FXML private HBox occupancyHud;
    @FXML private VBox heatmapCard;
    @FXML private VBox scannerColumn;
    @FXML private VBox streamCard;
    @FXML private VBox emptyStreamState;
    private WindowSizeClass attendanceWidthClass = WindowSizeClass.EXPANDED;

    private M3Overlay feedback;
    private CustomerTypeahead customerTypeahead;

    private final List<AttendanceRow> loadedRows = new ArrayList<>();

    record AttendanceRow(int id, int customerId, String time, String member, String plan,
                         String status) {
    }

    private record GateOutcome(Kind kind, Customer customer, String message,
                               String planLine, String coachName) {
        enum Kind { CHECKED_IN, RE_CHECKED_IN, CHECKED_OUT, NO_OPEN_VISIT, NOT_FOUND, BLOCKED }

        GateOutcome(Kind kind, Customer customer, String message) {
            this(kind, customer, message, null, null);
        }
    }

    public AttendanceController() {
        viewRoot = FxmlSupport.load(this, "attendance");
        wireView();

        lblCurrentDate.setText(LocalDate.now().toString());
        feedback = UiKit.installFeedback(viewRoot);
        loadSnapshot();

    }

    private void wireView() {
        lblCurrentDate.setId("lblCurrentDate");
        cardInsideCount.setId("cardInsideCount");
        occupancyGauge.setId("occupancyGauge");
        peakHoursHeatmap.setId("peakHoursHeatmap");
        peakHoursHeatmap.setDimensions(7, DENSITY_HOURS);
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

        cardInsideCount.setDeltaText(I18n.tr("attendance.kpi.inside.delta", SAFETY_CAP));
        cardInsideCount.setValue("—");
        lblScanTimestamp.setText(clockText());
        btnDailyReportAction.setOnAction(e -> onDailyReportClick());
        btnManualCheckIn.setOnAction(e -> onManualCheckInClick());
        btnManualCheckOut.setOnAction(e -> onManualCheckOutClick());
        emptyStreamAction.setOnAction(e -> txtMemberLookup.requestFocus());
        customerTypeahead = CustomerTypeahead.install(txtMemberLookup,
                customer -> String.valueOf(customer.getId()),
                picked -> {
                    txtMemberLookup.setError(false);
                    txtMemberLookup.setSupportingText(I18n.tr("attendance.lookup.helper"));
                });

        attendanceDataTable.getColumns().addAll(List.of(
                new M3DataTable.Column<>(I18n.tr("attendance.column.time"), AttendanceRow::time, 110),
                new M3DataTable.Column<>(I18n.tr("attendance.column.member"), AttendanceRow::member, 180),
                new M3DataTable.Column<>(I18n.tr("attendance.column.plan"), AttendanceRow::plan, 240),
                new M3DataTable.Column<>(I18n.tr("attendance.column.status"), AttendanceRow::status, 110)));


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


    private void loadSnapshot() {
        Data.loadAsync(contentHost,
                () -> {
                    Data.ensureReady();
                    return buildSnapshot();
                },
                snapshot -> {
                    contentHost.getChildren().set(0, attendanceWidthClass
                            != WindowSizeClass.EXPANDED ? compactStack : bentoGrid);
                    applySnapshot(snapshot);
                },
                error -> contentHost.getChildren().setAll(com.gym.ui.UiKit.errorState(
                        error.getMessage() == null ? error.toString() : error.getMessage(),
                        this::loadSnapshot)));
    }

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

    private record AttendanceSnapshot(List<AttendanceRow> rows, int inside, double[][] weekDensity) {
    }

    static String occupancyGaugeUnit() {
        return "/" + SAFETY_CAP;
    }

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

    private void applySnapshot(AttendanceSnapshot snapshot) {
        loadedRows.clear();
        loadedRows.addAll(snapshot.rows());
        attendanceDataTable.getItems().setAll(snapshot.rows());
        showStreamEmptyState(snapshot.rows().isEmpty());
        cardInsideCount.setValue(String.valueOf(snapshot.inside()));
        occupancyGauge.setValue(snapshot.inside());
        double[][] density = snapshot.weekDensity();
        for (int day = 0; day < 7; day++) {
            for (int column = 0; column < DENSITY_HOURS; column++) {
                peakHoursHeatmap.setValue(day, column, density[day][column]);
            }
        }
    }

    private void showStreamEmptyState(boolean visible) {
        emptyStreamState.setVisible(visible);
        emptyStreamState.setManaged(visible);
    }


    public void onDailyReportClick() {
        showDailyReport();
    }

    public void onManualCheckInClick() {
        performCheckIn(lookupQuery());
    }

    public void onManualCheckOutClick() {
        performCheckOut(lookupQuery());
    }

    public void onCheckIn() {
        performCheckIn(lookupQuery());
    }

    public void onCheckIn(int customerId) {
        txtMemberLookup.setText(String.valueOf(customerId));
        performCheckIn(lookupQuery());
    }

    public void onCheckOut() {
        performCheckOut(lookupQuery());
    }

    public void onCheckOut(int customerId) {
        txtMemberLookup.setText(String.valueOf(customerId));
        performCheckOut(lookupQuery());
    }

    public void showLookupSuggestionsForCapture(String query) {
        customerTypeahead.showSuggestionsForCapture(query);
    }

    public void showDailyReport() {
        showDailyReport(LocalDate.now().toString());
    }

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
        Dialogs.show(feedback, dialog);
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

    public void onCorrectRecord(AttendanceRow row) {
        correctRow(row);
    }

    public void onCorrectRecord(int attendanceId) {
        attendanceDataTable.getItems().stream()
                .filter(row -> row.id() == attendanceId)
                .findFirst()
                .ifPresent(this::correctRow);
    }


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

    private String rule5Reason(Customer customer) {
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
        return null;
    }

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
        Dialogs.show(feedback, dialog);
    }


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

    private String lookupQuery() {
        return txtMemberLookup.getText() == null ? "" : txtMemberLookup.getText().trim();
    }

    private void refreshStream() {
        attendanceDataTable.getItems().setAll(loadedRows);
        showStreamEmptyState(loadedRows.isEmpty());
    }

    private static String clockText() {
        return LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
    }

    private Label reportLine(String headline, String value) {
        Label line = new Label(I18n.tr("attendance.report.line", headline, value));
        line.setWrapText(true);
        return line;
    }

}
