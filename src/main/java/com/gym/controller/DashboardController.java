package com.gym.controller;

import com.gym.dao.AttendanceDao;
import com.gym.dao.CustomerDao;
import com.gym.dao.EquipmentDao;
import com.gym.dao.MembershipDao;
import com.gym.dao.PaymentDao;
import com.gym.dao.SessionDao;
import com.gym.dao.TrainerAvailabilityDao;
import com.gym.dao.TrainerDao;
import com.gym.data.AttendanceLedger;
import com.gym.model.Attendance;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.Payment;
import com.gym.model.PlanType;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.Trainer;
import com.gym.model.TrainerAvailability;
import com.gym.ui.Data;
import com.gym.ui.Dialogs;
import com.gym.ui.I18n;
import com.gym.ui.Money;
import com.gym.ui.UiKit;
import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.button.M3SplitButton;
import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chart.M3BarChart;
import io.m3fx.controls.chart.M3DataPoint;
import io.m3fx.controls.chart.M3DataSeries;
import io.m3fx.controls.chart.M3DonutChart;
import io.m3fx.controls.chart.M3Sparkline;
import io.m3fx.controls.chart.M3SplineChart;
import io.m3fx.controls.chip.ChipVariant;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.data.M3DataTable;
import io.m3fx.controls.data.M3SpeedDial;
import io.m3fx.controls.data.M3StatCard;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.effect.M3PulseBeacon;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.progress.M3LinearProgress;
import io.m3fx.controls.scene3d.M3TiltCard3D;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DashboardController implements ScreenController {

    @FXML private StackPane dashboardRoot;
    @FXML private M3Card heroBannerCard;
    @FXML private Label welcomeGreetingLabel;
    @FXML private M3PulseBeacon occupancyBeacon;
    @FXML private Label capacityStatusLabel;
    @FXML private Label liveTimeLabel;
    @FXML private M3Button refreshButton;
    @FXML private M3Icon refreshIcon;
    @FXML private M3SplitButton quickActionSplitBtn;
    @FXML private M3Button logoutButton;
    @FXML private M3StatCard statActiveMembers;
    private M3Sparkline memberSparkline;
    @FXML private M3StatCard statDailyRevenue;

    private double drawnRevenueToday = Double.NaN;
    private M3Sparkline revenueSparkline;
    @FXML private M3StatCard statTodaySessions;
    @FXML private M3StatCard statEquipmentHealth;
    @FXML private M3SplineChart trafficSplineChart;
    @FXML private M3Chip trafficVelocityChip;
    @FXML private Label trafficVelocityValue;
    @FXML private Label trafficVelocityUnit;
    @FXML private M3DataTable<Object[]> agendaTable;
    @FXML private M3DonutChart equipmentDonutChart;
    @FXML private M3BarChart planBarChart;
    @FXML private M3SpeedDial quickActionSpeedDial;
    @FXML private StackPane dashboardSnackbar;

    @FXML private VBox bentoGrid;
    @FXML private HBox heroRow;
    @FXML private VBox heroColumn;
    @FXML private Region heroSpacer;
    @FXML private HBox statusRow;
    @FXML private VBox greetingBlock;
    @FXML private HBox actionsBar;
    @FXML private M3Card trafficCard;
    @FXML private M3Card agendaCard;
    @FXML private M3Card donutCard;
    @FXML private M3Card barCard;
    @FXML private HBox kpiRow;
    @FXML private GridPane kpiGrid;
    @FXML private HBox vizRow;
    @FXML private VBox vizStack;
    @FXML private HBox diagnosticsRow;
    @FXML private VBox diagnosticsStack;
    private WindowSizeClass dashboardWidthClass = WindowSizeClass.EXPANDED;
    private double lastRootWidth;
    private boolean layoutCompact = false;

    private static final double HERO_MIN_WIDTH = 1100;

    private boolean isCompactWidth() {
        return dashboardWidthClass != WindowSizeClass.EXPANDED
                || (lastRootWidth > 0 && lastRootWidth < HERO_MIN_WIDTH);
    }

    @FXML private StackPane contentHost;
    private List<Customer> checkableCustomers = new ArrayList<>();
    private int lastMaintenanceUnits;
    private int totalMembersForCopy;
    private int paymentsTodayForCopy;
    private int pendingSessionsForCopy;

    @FXML private M3Overlay overlay;

    public DashboardController() {
        dashboardRoot = FxmlSupport.load(this, "dashboard");
        wireView();

        dashboardRoot.widthProperty().addListener((obs, oldWidth, width) -> {
            double w = width.doubleValue();
            if (w <= 0) {
                return;
            }
            lastRootWidth = w;
            WindowSizeClass next = WindowSizeClass.forWidth(w);
            boolean nextCompact = isCompactWidth();
            if (next == dashboardWidthClass && nextCompact == layoutCompact) {
                return;
            }
            dashboardWidthClass = next;
            layoutCompact = nextCompact;
            javafx.application.Platform.runLater(this::applyDashboardLayout);
        });

        refreshGreetingAndClock();
        wireAgendaColumns();
        wireQuickCheckIn();
        loadDashboard();

        dashboardRoot.setId("dashboardRoot");
        heroBannerCard.setId("heroBannerCard");
        welcomeGreetingLabel.setId("welcomeGreetingLabel");
        occupancyBeacon.setId("occupancyBeacon");
        capacityStatusLabel.setId("capacityStatusLabel");
        liveTimeLabel.setId("liveTimeLabel");
        refreshButton.setId("refreshButton");
        refreshIcon.setId("refreshIcon");
        quickActionSplitBtn.setId("quickActionSplitBtn");
        logoutButton.setId("logoutButton");
        statActiveMembers.setId("statActiveMembers");
        memberSparkline.setId("memberSparkline");
        statDailyRevenue.setId("statDailyRevenue");
        revenueSparkline.setId("revenueSparkline");
        statTodaySessions.setId("statTodaySessions");
        statEquipmentHealth.setId("statEquipmentHealth");
        trafficSplineChart.setId("trafficSplineChart");
        trafficVelocityChip.setId("trafficVelocityChip");
        trafficVelocityValue.setId("trafficVelocityValue");
        trafficVelocityValue.getStyleClass().add("label-medium");
        trafficVelocityUnit.setId("trafficVelocityUnit");
        trafficVelocityUnit.getStyleClass().add("label-small");
        agendaTable.setId("agendaTable");
        agendaTable.setEmptyText(I18n.tr("dashboard.agenda.empty"));
        equipmentDonutChart.setId("equipmentDonutChart");
        planBarChart.setId("planBarChart");
        quickActionSpeedDial.setId("quickActionSpeedDial");
        overlay.setStatusAnchor(quickActionSpeedDial);
        dashboardSnackbar.setId("dashboardSnackbar");
        wireSpeedDial();
    }

    private void wireView() {
        refreshButton.setOnAction(e -> refreshData());
        logoutButton.setOnAction(e -> onLogout());
        GridPane.setConstraints(statActiveMembers, 0, 0);
        GridPane.setConstraints(statDailyRevenue, 1, 0);
        GridPane.setConstraints(statTodaySessions, 0, 1);
        GridPane.setConstraints(statEquipmentHealth, 1, 1);
        memberSparkline = new M3Sparkline();
        revenueSparkline = new M3Sparkline();
    }

    private static Label sectionTitle(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("card-section-title");
        return label;
    }

    private static Label sectionSubtitle(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("card-section-subtitle");
        label.setWrapText(true);
        return label;
    }

    @Override
    public Parent getRoot() {
        return dashboardRoot;
    }

    public void refreshData() {
        refreshGreetingAndClock();
        loadDashboard();
        overlay.showStatus(I18n.tr("dashboard.status.refreshed", clockText()));
    }

    public void onLogout() {
        M3Button cancel = M3Button.text(I18n.tr("dashboard.dialog.stay"));
        M3Button confirm = M3Button.text(I18n.tr("dashboard.dialog.confirm"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("dashboard.dialog.title"),
                new Label(I18n.tr("dashboard.dialog.body")),
                cancel, confirm);
        dialog.setDefaultAction(confirm::activate);
        confirm.setOnAction(e -> {
            dialog.hide();
            if (signOutViaShell()) {
                return;
            }
            logoutButton.setDisable(true);
            overlay.showStatus(I18n.tr("dashboard.status.shiftEnded", clockText()));
        });
        cancel.setOnAction(e -> dialog.hide());
        Dialogs.show(overlay, dialog);
    }

    private boolean signOutViaShell() {
        if (dashboardRoot.getScene() == null
                || !(dashboardRoot.getScene().getRoot() instanceof javafx.scene.Parent sceneRoot)) {
            return false;
        }
        Object shell = sceneRoot.getProperties().get(AppShellController.SHELL_CONTROLLER_KEY);
        if (shell instanceof AppShellController controller) {
            controller.onLogout();
            return true;
        }
        return false;
    }


    private record DashboardSnapshot(int totalMembers, int activeMembers,
                                     BigDecimal revenueToday, int paymentsToday,
                                     List<Object[]> agendaRows, int pendingSessions,
                                     double[] todayHourlyLoad, double[] baselineHourlyLoad,
                                     double[] memberTrend, BigDecimal[] revenueTrend,
                                     int equipmentAvailable, int equipmentInMaintenance,
                                     int equipmentRetired, int equipmentTotal,
                                     Map<PlanType, Integer> activePlans,
                                     int insideNow, int checkedInToday,
                                     List<Customer> checkableCustomers) {
    }

    static Revenue revenue(List<Payment> payments, LocalDate today, int days) {
        BigDecimal todayTotal = BigDecimal.ZERO;
        int paymentsToday = 0;
        BigDecimal[] trend = new BigDecimal[days];
        java.util.Arrays.fill(trend, BigDecimal.ZERO);
        if (payments != null) {
            for (Payment payment : payments) {
                if (payment.isVoided() || payment.getDate() == null || payment.getAmount() == null) {
                    continue;
                }
                LocalDate day = PaymentDao.dayOf(payment);
                if (day == null) {
                    continue;
                }
                long daysAgo = ChronoUnit.DAYS.between(day, today);
                if (daysAgo == 0) {
                    todayTotal = todayTotal.add(payment.getAmount());
                    paymentsToday++;
                }
                if (daysAgo >= 0 && daysAgo < days) {
                    int index = days - 1 - (int) daysAgo;
                    trend[index] = trend[index].add(payment.getAmount());
                }
            }
        }
        return new Revenue(todayTotal, trend, paymentsToday);
    }

    record Revenue(BigDecimal today, BigDecimal[] trend, int paymentsToday) {
    }

    private static double[] chartPoints(BigDecimal[] amounts) {
        double[] values = new double[amounts == null ? 0 : amounts.length];
        for (int i = 0; i < values.length; i++) {
            values[i] = amounts[i] == null ? 0 : amounts[i].doubleValue();
        }
        return values;
    }

    public double revenueForCapture() {
        return drawnRevenueToday;
    }

    public void sellPlanForCapture(com.gym.model.PlanType plan) throws Exception {
        for (Customer customer : new CustomerDao().findAll()) {
            if (customer.getStatus() == CustomerStatus.ACTIVE) {
                com.gym.data.MembershipSales.sell(customer.getId(), plan);
                return;
            }
        }
        throw new IllegalStateException("no ACTIVE customer to sell a plan to");
    }

    private void loadDashboard() {
        Data.loadAsync(contentHost,
            () -> {
                Data.ensureReady();
                return buildSnapshot();
            },
            snapshot -> {
                contentHost.getChildren().set(0, bentoGrid);
                applySnapshot(snapshot);
            },
            error -> contentHost.getChildren().setAll(UiKit.errorState(
                    error.getMessage() == null ? error.toString() : error.getMessage(),
                    this::loadDashboard)));
    }

    private DashboardSnapshot buildSnapshot() throws Exception {
        Data.ensureReady();
        LocalDate today = LocalDate.now();

        CustomerDao customerDao = new CustomerDao();
        int totalMembers = customerDao.countAll();
        List<Customer> customers = customerDao.findAll();
        List<Membership> memberships = new MembershipDao().findAll();
        int activeMembers = com.gym.data.MemberLifecycle
                .standingCounts(customers, memberships, today).active();
        List<Payment> payments = new PaymentDao().findSince(today.minusDays(14));
        SessionDao sessionDao = new SessionDao();
        List<Session> todaysSessions = sessionDao.findOn(today);
        Map<Integer, Integer> confirmedBySlot = sessionDao.confirmedCountBySlot();
        List<Trainer> trainers = new TrainerDao().findAll();
        List<Attendance> attendance = new AttendanceDao().findAll();
        List<com.gym.model.Equipment> equipment = new EquipmentDao().findAll();
        List<TrainerAvailability> slots = new TrainerAvailabilityDao().findAll();

        Map<Integer, String> customerNames = new HashMap<>();
        for (Customer customer : customers) {
            customerNames.put(customer.getId(), customer.getFullName());
        }

        Revenue revenue = revenue(payments, today, 14);
        BigDecimal revenueToday = revenue.today();
        int paymentsToday = revenue.paymentsToday();
        BigDecimal[] revenueTrend = revenue.trend();

        double[] todayHourly = new double[CHART_HOURS];
        double[] baselineHourly = new double[CHART_HOURS];
        double[] memberTrend = activeMembersTrend(customers, memberships, today);
        AttendanceDao attendanceDao = new AttendanceDao();
        int checkedInToday = attendanceDao.countOn(today);
        int insideNow = AttendanceLedger.insideNow(attendanceDao.findOpenVisits());
        for (Attendance record : attendance) {
            if (record.getDate() == null || record.getCheckIn() == null) {
                continue;
            }
            LocalDate date = LocalDate.parse(record.getDate());
            long daysAgo = ChronoUnit.DAYS.between(date, today);
            int hourBucket = hourBucket(record.getCheckIn());
            if (daysAgo == 0) {
                todayHourly[hourBucket] += 1;
            }
            if (daysAgo >= 1 && daysAgo < 15) {
                baselineHourly[hourBucket] += 1;
            }
        }
        for (int i = 0; i < baselineHourly.length; i++) {
            baselineHourly[i] = Math.round(baselineHourly[i] / 14.0 * 10.0) / 10.0;
        }

        Map<Integer, String> trainerNames = new HashMap<>();
        for (Trainer trainer : trainers) {
            trainerNames.put(trainer.getId(), trainer.getFullName());
        }
        Map<Integer, Integer> slotCaps = new HashMap<>();
        for (TrainerAvailability slot : slots) {
            slotCaps.put(slot.getId(), slot.getMaxCustomers());
        }

        List<Object[]> agendaRows = new ArrayList<>();
        int pendingSessions = 0;
        for (Session session : todaysSessions) {
            String status = sessionStatusLabel(session.getStatus());
            if (session.getStatus() == SessionStatus.REQUESTED) {
                pendingSessions++;
            }
            String capacity = "—";
            if (session.getAvailabilityId() != null
                    && slotCaps.containsKey(session.getAvailabilityId())) {
                int occupied = confirmedBySlot.getOrDefault(session.getAvailabilityId(), 0);
                capacity = occupied + " / " + slotCaps.get(session.getAvailabilityId());
            }
            agendaRows.add(new Object[] {
                    session.getStartTime(),
                    customerNames.getOrDefault(session.getCustomerId(),
                            I18n.tr("dashboard.agenda.memberFallback", session.getCustomerId())),
                    trainerNames.getOrDefault(session.getTrainerId(),
                            I18n.tr("dashboard.agenda.coachFallback", session.getTrainerId())),
                    capacity,
                    status,
                    session.getId()});
        }

        int equipmentTotal = equipment.size();
        int equipmentAvailable = 0;
        int equipmentInMaintenance = 0;
        int equipmentRetired = 0;
        for (com.gym.model.Equipment item : equipment) {
            switch (item.getStatus()) {
                case AVAILABLE -> equipmentAvailable++;
                case IN_MAINTENANCE -> equipmentInMaintenance++;
                case RETIRED -> equipmentRetired++;
            }
        }
        Map<PlanType, Integer> activePlans = new HashMap<>();
        for (Membership membership : memberships) {
            if (membership.getStatus() == MembershipStatus.ACTIVE
                    && membership.getEndDate() != null
                    && !LocalDate.parse(membership.getEndDate()).isBefore(today)) {
                activePlans.merge(membership.getPlan(), 1, Integer::sum);
            }
        }

        List<Customer> checkable = new ArrayList<>();
        for (Customer customer : customers) {
            if (customer.getStatus() != CustomerStatus.ACTIVE) {
                continue;
            }
            for (Membership membership : memberships) {
                if (membership.getCustomerId() == customer.getId()
                        && membership.getStatus() == MembershipStatus.ACTIVE
                        && membership.getEndDate() != null
                        && !LocalDate.parse(membership.getEndDate()).isBefore(today)) {
                    checkable.add(customer);
                    break;
                }
            }
        }

        return new DashboardSnapshot(totalMembers, activeMembers, revenueToday,
                paymentsToday, agendaRows, pendingSessions, todayHourly, baselineHourly,
                memberTrend, revenueTrend, equipmentAvailable, equipmentInMaintenance,
                equipmentRetired, equipmentTotal, activePlans, insideNow, checkedInToday,
                checkable);
    }

    static final int CHART_FIRST_HOUR = 6;

    static final int CHART_HOURS = 16;

    static int hourBucket(String checkIn) {
        int hour;
        try {
            hour = Integer.parseInt(checkIn.trim().substring(0, 2));
        } catch (RuntimeException e) {
            return 0;
        }
        return Math.max(0, Math.min(CHART_HOURS - 1, hour - CHART_FIRST_HOUR));
    }

    static String[] hourLabels() {
        String[] labels = new String[CHART_HOURS];
        for (int i = 0; i < CHART_HOURS; i++) {
            labels[i] = String.format(Locale.ROOT, "%02d:00", CHART_FIRST_HOUR + i);
        }
        return labels;
    }

    static M3DataSeries hourlySeries(String name, double[] values) {
        M3DataSeries series = new M3DataSeries(name);
        String[] labels = hourLabels();
        int count = Math.min(values == null ? 0 : values.length, labels.length);
        for (int i = 0; i < count; i++) {
            series.getData().add(new M3DataPoint(labels[i], values[i]));
        }
        return series;
    }

    static double[] activeMembersTrend(List<Customer> customers, List<Membership> memberships,
            LocalDate today) {
        java.util.Set<Integer> activeIds = new java.util.HashSet<>();
        if (customers != null) {
            for (Customer customer : customers) {
                if (customer.getStatus() == CustomerStatus.ACTIVE) {
                    activeIds.add(customer.getId());
                }
            }
        }
        double[] trend = new double[14];
        for (int i = 0; i < trend.length; i++) {
            LocalDate day = today.minusDays(trend.length - 1 - i);
            java.util.Set<Integer> covered = new java.util.HashSet<>();
            if (memberships != null) {
                for (Membership membership : memberships) {
                    if (membership.getStatus() == MembershipStatus.CANCELLED
                            || !activeIds.contains(membership.getCustomerId())) {
                        continue;
                    }
                    LocalDate start = parseDay(membership.getStartDate());
                    if (start == null || start.isAfter(day)) {
                        continue;
                    }
                    LocalDate end = parseDay(membership.getEndDate());
                    if (end != null && end.isBefore(day)) {
                        continue;
                    }
                    covered.add(membership.getCustomerId());
                }
            }
            trend[i] = covered.size();
        }
        return trend;
    }

    private static LocalDate parseDay(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (java.time.format.DateTimeParseException malformed) {
            return null;
        }
    }

    private static String sessionStatusLabel(SessionStatus status) {
        return switch (status) {
            case REQUESTED -> I18n.tr("dashboard.status.pending");
            case CONFIRMED -> I18n.tr("dashboard.status.confirmed");
            case COMPLETED -> I18n.tr("dashboard.status.completed");
            case NO_SHOW -> I18n.tr("dashboard.status.noShow");
            case CANCELLED -> I18n.tr("dashboard.status.cancelled");
        };
    }

    private void applySnapshot(DashboardSnapshot snapshot) {
        checkableCustomers = snapshot.checkableCustomers();

        statActiveMembers.setValue(String.valueOf(snapshot.activeMembers()));
        statDailyRevenue.setValue(Money.format(snapshot.revenueToday()));
        drawnRevenueToday = snapshot.revenueToday().doubleValue();
        statTodaySessions.setValue(I18n.tr("dashboard.kpi.sessions.value", snapshot.agendaRows().size()));
        double operational = snapshot.equipmentTotal() == 0 ? 0
                : snapshot.equipmentAvailable() * 100.0 / snapshot.equipmentTotal();
        statEquipmentHealth.setValue(String.format("%.1f%%", operational));
        lastMaintenanceUnits = snapshot.equipmentInMaintenance();
        totalMembersForCopy = snapshot.totalMembers();
        paymentsTodayForCopy = snapshot.paymentsToday();
        pendingSessionsForCopy = snapshot.pendingSessions();
        applyKpiCopy(isCompactWidth());

        refreshGreetingAndClock();
        capacityStatusLabel.setText(I18n.tr("dashboard.hero.occupancy", snapshot.insideNow(),
                snapshot.activeMembers(), snapshot.checkedInToday()));

        mountSparkline(statActiveMembers, memberSparkline, snapshot.memberTrend());
        mountSparkline(statDailyRevenue, revenueSparkline, chartPoints(snapshot.revenueTrend()));

        int velocityBucket = Math.max(0,
                Math.min(CHART_HOURS - 1, LocalTime.now().getHour() - CHART_FIRST_HOUR));
        String velocity = String.valueOf(Math.round(snapshot.todayHourlyLoad()[velocityBucket]));
        trafficVelocityValue.setText(velocity);
        trafficVelocityChip.setAccessibleText(
                I18n.tr("dashboard.chart.traffic.chip") + " " + velocity + " "
                        + I18n.tr("dashboard.chart.traffic.unit"));

        trafficSplineChart.getSeriesList().setAll(
                hourlySeries(I18n.tr("dashboard.series.today"), snapshot.todayHourlyLoad()),
                hourlySeries(I18n.tr("dashboard.series.average"), snapshot.baselineHourlyLoad()));

        agendaTable.getItems().setAll(snapshot.agendaRows());

        populateEquipmentDonut(snapshot);
        populatePlanBarChart(snapshot);
    }

    private void refreshGreetingAndClock() {
        int hour = LocalTime.now().getHour();
        String dayPart = hour < 12 ? I18n.tr("dashboard.hero.daypart.morning")
                : hour < 18 ? I18n.tr("dashboard.hero.daypart.afternoon")
                : I18n.tr("dashboard.hero.daypart.evening");
        welcomeGreetingLabel.setText(I18n.tr("dashboard.hero.greeting", dayPart));
        liveTimeLabel.setText(clockText());
    }

    private String clockText() {
        LocalTime now = LocalTime.now();
        return now.format(DateTimeFormatter.ofPattern(I18n.isRtl() ? "HH:mm" : "h:mm a",
                Locale.ROOT));
    }

    private void mountSparkline(M3StatCard card, M3Sparkline sparkline, double... values) {
        sparkline.getData().clear();
        for (double value : values) {
            sparkline.getData().add(value);
        }
        sparkline.setPrefSize(110, 26);
        sparkline.setMaxWidth(110);
        if (card.getContent() instanceof VBox layoutBox
                && !layoutBox.getChildren().contains(sparkline)) {
            layoutBox.getChildren().add(sparkline);
        }
    }

    private void wireAgendaColumns() {
        agendaTable.getColumns().add(new M3DataTable.Column<>(I18n.tr("dashboard.column.time"), row -> (String) row[0], 56.0));
        agendaTable.getColumns().add(new M3DataTable.Column<>(I18n.tr("dashboard.column.session"), row -> (String) row[1], 124.0));
        agendaTable.getColumns().add(new M3DataTable.Column<>(I18n.tr("dashboard.column.coach"), row -> (String) row[2], 140.0));
        agendaTable.getColumns().add(new M3DataTable.Column<>(I18n.tr("dashboard.column.capacity"), row -> (String) row[3], 64.0));
        agendaTable.getColumns().add(new M3DataTable.Column<>(I18n.tr("dashboard.column.status"), row -> (String) row[4], 84.0));
        agendaTable.setOnRowAction(this::confirmPendingSession);
    }

    private void confirmPendingSession(Object[] row) {
        if (!I18n.tr("dashboard.status.pending").equals(row[4])) {
            overlay.showStatus(I18n.tr("dashboard.status.already", row[1], row[0], row[4]));
            return;
        }
        int sessionId = (Integer) row[5];
        String description = I18n.tr("dashboard.agenda.description", row[1], row[0], row[2]);
        Data.submit(
                () -> {
                    Session session = new SessionDao().findById(sessionId);
                    if (session == null) {
                        throw new com.gym.exception.ValidationException(
                                I18n.tr("dashboard.error.sessionGone"));
                    }
                    session.setStatus(SessionStatus.CONFIRMED);
                    new SessionDao().update(session);
                    return session;
                },
                confirmed -> {
                    overlay.showStatus(I18n.tr("dashboard.status.confirmedNotice", description));
                    loadDashboard();
                },
                error -> overlay.showStatus(I18n.tr("dashboard.status.confirmFailed", error.getMessage())));
    }

    private static String maintenanceUnitsLabel(int units) {
        return I18n.countCopy("dashboard.kpi.unitsMaintenance.one",
                "dashboard.kpi.unitsMaintenance.few",
                "dashboard.kpi.unitsMaintenance.many", units);
    }

    static String revenueDeltaCopy(boolean compact, int payments) {
        String base = compact
                ? "dashboard.kpi.revenue.deltaCompact" : "dashboard.kpi.revenue.deltaFull";
        return I18n.countCopy(base + ".one", base + ".few", base, payments);
    }

    static String activeMembersDeltaCopy(boolean compact, int members) {
        if (compact) {
            return I18n.tr("dashboard.kpi.activeMembers.deltaCompact", members);
        }
        return I18n.countCopy("dashboard.kpi.activeMembers.deltaFull.one",
                "dashboard.kpi.activeMembers.deltaFull.few",
                "dashboard.kpi.activeMembers.deltaFull", members);
    }

    private void applyKpiCopy(boolean compact) {
        statEquipmentHealth.setTitle(compact ? I18n.tr("dashboard.kpi.equipment.titleCompact")
                : I18n.tr("dashboard.kpi.equipment.title"));
        int units = lastMaintenanceUnits;
        statEquipmentHealth.setDeltaText(compact
                ? I18n.countCopy("dashboard.kpi.units.one", "dashboard.kpi.units.few",
                        "dashboard.kpi.units.many", units)
                : maintenanceUnitsLabel(units));
        statActiveMembers.setDeltaText(activeMembersDeltaCopy(compact, totalMembersForCopy));
        statDailyRevenue.setDeltaText(revenueDeltaCopy(compact, paymentsTodayForCopy));
        statTodaySessions.setDeltaText(compact
                ? I18n.tr("dashboard.kpi.sessions.deltaCompact", pendingSessionsForCopy)
                : I18n.tr("dashboard.kpi.sessions.deltaFull", pendingSessionsForCopy));
    }

    private void applyDashboardLayout() {
        boolean compact = isCompactWidth();
        applyKpiCopy(compact);
        if (compact) {
            statusRow.setPrefHeight(20);
            heroColumn.setManaged(true);
            heroColumn.getChildren().setAll(greetingBlock, actionsBar);
            heroBannerCard.setContent(heroColumn);
            heroBannerCard.setPrefHeight(124);
        } else {
            statusRow.setPrefHeight(-1);
            heroRow.getChildren().setAll(greetingBlock, heroSpacer, actionsBar);
            heroBannerCard.setContent(heroRow);
            heroBannerCard.setPrefHeight(96);
            heroColumn.setManaged(false);
        }
        if (compact) {
            kpiGrid.getChildren().setAll(statActiveMembers, statDailyRevenue,
                    statTodaySessions, statEquipmentHealth);
            vizStack.getChildren().setAll(trafficCard, agendaCard);
            diagnosticsStack.getChildren().setAll(donutCard, barCard);
            mountCompact(1, kpiGrid);
            mountCompact(2, vizStack);
            mountCompact(3, diagnosticsStack);
            return;
        }
        kpiRow.getChildren().setAll(statActiveMembers, statDailyRevenue,
                statTodaySessions, statEquipmentHealth);
        vizRow.getChildren().setAll(trafficCard, agendaCard);
        diagnosticsRow.getChildren().setAll(donutCard, barCard);
        bentoGrid.getChildren().set(1, kpiRow);
        bentoGrid.getChildren().set(2, vizRow);
        bentoGrid.getChildren().set(3, diagnosticsRow);
        unmountCompact(kpiGrid);
        unmountCompact(vizStack);
        unmountCompact(diagnosticsStack);
    }

    private void mountCompact(int index, javafx.scene.Node container) {
        container.setManaged(true);
        bentoGrid.getChildren().set(index, container);
    }

    private void unmountCompact(javafx.scene.Node container) {
        container.setManaged(false);
    }

    private void populateEquipmentDonut(DashboardSnapshot snapshot) {
        if (snapshot.equipmentTotal() == 0) {
            equipmentDonutChart.setCenterHeadline("—");
            equipmentDonutChart.setCenterSubtitle(I18n.tr("dashboard.donut.empty"));
            equipmentDonutChart.getRings().clear();
            return;
        }
        equipmentDonutChart.setCenterHeadline(String.format("%.1f%%",
                snapshot.equipmentAvailable() * 100.0 / snapshot.equipmentTotal()));
        equipmentDonutChart.setCenterSubtitle(I18n.tr("dashboard.donut.operational"));
        equipmentDonutChart.getRings().clear();
        equipmentDonutChart.addRing(I18n.tr("dashboard.ring.operational"), snapshot.equipmentAvailable(),
                snapshot.equipmentTotal(), UiKit.themeRole(ColorRole.TERTIARY));
        equipmentDonutChart.addRing(I18n.tr("dashboard.ring.inMaintenance"), snapshot.equipmentInMaintenance(),
                snapshot.equipmentTotal(), UiKit.themeRole(ColorRole.ERROR));
        if (snapshot.equipmentRetired() > 0) {
            equipmentDonutChart.addRing(I18n.tr("dashboard.ring.retired"), snapshot.equipmentRetired(),
                    snapshot.equipmentTotal(), UiKit.themeRole(ColorRole.SECONDARY));
        }
    }

    private void populatePlanBarChart(DashboardSnapshot snapshot) {
        M3DataSeries plans = new M3DataSeries(I18n.tr("dashboard.series.plans"));
        plans.getData().addAll(List.of(
                new M3DataPoint(I18n.tr("dashboard.plan.monthly"),
                        snapshot.activePlans().getOrDefault(PlanType.MONTHLY, 0)),
                new M3DataPoint(I18n.tr("dashboard.plan.quarterly"),
                        snapshot.activePlans().getOrDefault(PlanType.QUARTERLY, 0)),
                new M3DataPoint(I18n.tr("dashboard.plan.annual"),
                        snapshot.activePlans().getOrDefault(PlanType.YEARLY, 0))));
        planBarChart.getSeriesList().setAll(plans);
    }

    private void wireQuickCheckIn() {
        quickActionSplitBtn.setOnAction(e -> openCheckInMenu(quickActionSplitBtn));
        quickActionSplitBtn.setMenu(null);
    }

    private void openCheckInMenu(Node anchor) {
        M3Menu menu = new M3Menu();
        if (checkableCustomers.isEmpty()) {
            menu.item(I18n.tr("dashboard.menu.noEligible"), () -> { });
        } else {
            for (Customer customer : checkableCustomers) {
                menu.item(customer.getFullName() + " · " + customer.getPhone(),
                        () -> checkInCustomer(customer));
            }
        }
        if (anchor.getScene() != null && anchor.getScene().getWindow() != null) {
            menu.showBelow(anchor);
        } else {
            overlay.showStatus(I18n.tr("dashboard.status.checkinWindow"));
        }
    }

    private void checkInCustomer(Customer customer) {
        Data.submit(
                () -> {
                    String now = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
                    String today = LocalDate.now().toString();
                    AttendanceDao attendanceDao = new AttendanceDao();
                    for (Attendance existing : attendanceDao.findByCustomerId(customer.getId())) {
                        if (today.equals(existing.getDate())) {
                            existing.setCheckIn(now);
                            attendanceDao.update(existing);
                            return "updated";
                        }
                    }
                    attendanceDao.insert(new Attendance(0, customer.getId(), today, now, null));
                    return "checked in";
                },
                outcome -> {
                    overlay.showStatus(outcome.equals("updated")
                            ? I18n.tr("dashboard.status.rechecked", customer.getFullName())
                            : I18n.tr("dashboard.status.checkedIn", customer.getFullName(), clockText()));
                    loadDashboard();
                },
                error -> overlay.showStatus(I18n.tr("dashboard.status.checkinFailed",
                        customer.getFullName(), error.getMessage())));
    }

    private void wireSpeedDial() {
        quickActionSpeedDial.addAction(I18n.tr("dashboard.dial.checkIn"), M3Icon.symbol("person"),
                () -> openCheckInMenu(quickActionSpeedDial));
        quickActionSpeedDial.addAction(I18n.tr("dashboard.dial.refresh"), M3Icon.symbol("refresh"), this::refreshData);
    }
}
