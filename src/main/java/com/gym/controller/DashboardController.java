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

/**
 * Controller for Executive Operations Dashboard.
 * Conforms to docs/ui/dashboard/DASHBOARD_UI.md Section 7 contract.
 *
 * <p>Data contract (DECISIONS.md 77/78, task C3): every KPI, chart and table queries the real
 * SQLite database through the DAOs on a background task ({@link Data#loadAsync}) — no demo
 * numbers, no jitter. The quick check-in enforces rule 5 through {@code AttendanceDao} (ACTIVE
 * customer + unexpired membership; a same-day re-check-in updates the existing row), the
 * session agenda confirms through {@code SessionDao} under rule 18, and slot capacity follows
 * rule 17 (CONFIRMED-only occupancy). Refresh re-queries the database — no simulated telemetry.
 *
 * <p>Every visible action answers: telemetry refresh re-queries, quick check-in and the speed
 * dial route into the rule-5 check-in, and the destructive END SHIFT action confirms through
 * an {@link M3Dialog} first.
 *
 * <p>The node tree is {@code /fxml/dashboard.fxml}: the constructor loads it through
 * {@link FxmlSupport#load(Object, String)}, which injects the {@code @FXML} fields below, and
 * {@link #wireView()} adds what markup cannot express. The markup holds the hero banner, the KPI
 * bento, the traffic/agenda split, facility diagnostics, the floating speed dial and the toast
 * host.
 */
public class DashboardController implements ScreenController {

    // ---- View fields, injected from dashboard.fxml by FxmlSupport.load ----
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

    /** The revenue figure the drawn snapshot carries, for a capture that has to watch it move. */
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

    // ---- Responsive layout (width-class reflow, shared nodes — see applyDashboardLayout) ----
    @FXML private VBox bentoGrid;
    @FXML private HBox heroRow;
    @FXML private VBox heroColumn;
    @FXML private Region heroSpacer;
    /** Greeting sub-row (beacon + occupancy + clock); its pref height reserves wrap lines. */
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
    /** Current window width class driving the hero/bento layout swaps. */
    private WindowSizeClass dashboardWidthClass = WindowSizeClass.EXPANDED;
    /** Last laid-out width; the hero/bento compact rule is width-based below HERO_MIN_WIDTH. */
    private double lastRootWidth;
    /** Compact state the listener last applied, so sub-class width changes still reflow. */
    private boolean layoutCompact = false;

    /**
     * Compact treatment covers the MEDIUM class AND the low end of EXPANDED: the
     * side-by-side hero needs ~950px (full occupancy line + three action buttons), so
     * everything below {@value #HERO_MIN_WIDTH}px stacks — the M3 class breakpoints alone
     * left 840-999px windows with a squeezed, truncating hero row.
     */
    private static final double HERO_MIN_WIDTH = 1100;

    /** True when the stacked hero/bento layouts must run for the current width. */
    private boolean isCompactWidth() {
        return dashboardWidthClass != WindowSizeClass.EXPANDED
                || (lastRootWidth > 0 && lastRootWidth < HERO_MIN_WIDTH);
    }

    /**
     * Content host around the bento grid: {@link Data#loadAsync} swaps it to a loading state
     * while the DAO snapshot is built and to an error state with retry when a load fails.
     */
    @FXML private StackPane contentHost;
    /** Customers eligible for a rule-5 check-in at the last successful load. */
    private List<Customer> checkableCustomers = new ArrayList<>();
    /** Maintenance unit count of the last snapshot, re-applied on width-class swaps. */
    private int lastMaintenanceUnits;
    /** Roster/payment/pending counts of the last snapshot, re-applied on width-class swaps. */
    private int totalMembersForCopy;
    private int paymentsTodayForCopy;
    private int pendingSessionsForCopy;

    /** Overlay host for status messages and dialogs, added to the screen root in code (no fx:id). */
    @FXML private M3Overlay overlay;

    /**
     * Builds the complete Executive Operations Dashboard and initializes all behavior. Same
     * ordering semantics the FXMLLoader used to provide: the node tree exists and every field
     * is assigned before the former {@code initialize()} work runs.
     */
    public DashboardController() {
        dashboardRoot = FxmlSupport.load(this, "dashboard");
        wireView();

        // Width-class listener (library breakpoints, same pattern as the shell's
        // applyResponsiveChrome): swaps the hero and bento rows between the desktop and compact
        // layouts. Deferred with Platform.runLater so the children lists are never mutated
        // re-entrantly while bentoGrid is mid-layout.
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

    // fx:id parity: every node the markup used to tag with fx:id keeps its JavaFX id, so
    // CSS #id selectors, Node.lookup("#..."), the cross-screen rail navigation
    // (findById("navCustomers") and friends) and the interaction tests keep working unchanged.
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
        // The phrase, the number and the unit are separate nodes: in one string the bidi pass
        // pushed the number to the wrong end of the Arabic phrase. An HBox keeps their order in
        // both reading directions (its first child is the leading one).
        trafficVelocityValue.setId("trafficVelocityValue");
        trafficVelocityValue.getStyleClass().add("label-medium");
        trafficVelocityUnit.setId("trafficVelocityUnit");
        trafficVelocityUnit.getStyleClass().add("label-small");
        agendaTable.setId("agendaTable");
        agendaTable.setEmptyText(I18n.tr("dashboard.agenda.empty"));
        equipmentDonutChart.setId("equipmentDonutChart");
        planBarChart.setId("planBarChart");
        quickActionSpeedDial.setId("quickActionSpeedDial");
        // The status strip and the speed dial are one line along the bottom edge: the overlay
        // takes the dial's own bottom inset and height, so the two stay level if the dial moves.
        overlay.setStatusAnchor(quickActionSpeedDial);
        dashboardSnackbar.setId("dashboardSnackbar");
        wireSpeedDial();
    }

    /**
     * Wires behavior onto the nodes loaded from {@code dashboard.fxml}: action handlers, the
     * compact-layout containers (never part of the markup: they start empty and are filled by
     * {@link #applyDashboardLayout()}), and the KPI sparklines mounted after each load.
     */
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
        // Card captions wrap to continuation lines next to header chips instead of
        // slivering mid-sentence ("...plotted against 14-day r…").
        label.setWrapText(true);
        return label;
    }

    @Override
    public Parent getRoot() {
        return dashboardRoot;
    }

    /**
     * Answers the REFRESH TELEMETRY action: re-queries the database (fresh snapshot) and
     * confirms via status message — no simulated telemetry anywhere.
     */
    public void refreshData() {
        refreshGreetingAndClock();
        loadDashboard();
        overlay.showStatus(I18n.tr("dashboard.status.refreshed", clockText()));
    }

    /**
     * Ends the shift through a two-step confirm (destructive action), then signs out through
     * the owning shell: the shell routes into the Apple-style login gate
     * ({@code LaunchGateController#showLoginGate}) in real runs. Standalone previews and tests
     * without the shell keep the previous visible answer (button disables + status message).
     */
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
        overlay.showDialog(dialog);
    }

    /**
     * Signs out via the shell controller, published in the scene-root properties by
     * {@link AppShellController} ({@code AppShellController.SHELL_CONTROLLER_KEY}): calling its
     * public {@code onLogout} routes into the launch gate exactly like the shell's own logout
     * button. Returns false when no shell is reachable (standalone preview / test).
     */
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

    // ------------------------------------------------------------------
    // Real telemetry: DAO snapshot on a background task (task C3)
    // ------------------------------------------------------------------

    /**
     * The immutable result of one background snapshot: every number, row and series the
     * dashboard renders, computed off the FX thread from the DAOs. Building it as a value
     * keeps all FX access inside {@link #applySnapshot}.
     */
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

    /**
     * Loads the dashboard from the database on a background task: the bootstrap, the DAO
     * queries and the snapshot computation run off the FX thread; the result lands on the
     * cards, charts and agenda on the FX thread. Shows {@link UiKit#loadingState()} while
     * running and {@link UiKit#errorState()} with retry on failure.
     */
    /**
     * One pass of money over the payments: today revenue, the same figure for each of the last
     * {@code days} days, and how many payments made up today figure. Voided rows never count
     * (rules 6/19), and every total is added in BigDecimal so the card, the sparkline and the
     * ledger cannot disagree about a piastre.
     *
     * @param payments every payment row
     * @param today the day today means for this snapshot
     * @param days how many days of trend to produce, ending with today
     * @return the totals and today payment count
     */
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

    /** The money a dashboard snapshot reports, and how many payments made up today figure. */
    record Revenue(BigDecimal today, BigDecimal[] trend, int paymentsToday) {
    }

    /** A money series as chart points: a chart plots doubles, the money stays exact until here. */
    private static double[] chartPoints(BigDecimal[] amounts) {
        double[] values = new double[amounts == null ? 0 : amounts.length];
        for (int i = 0; i < values.length; i++) {
            values[i] = amounts[i] == null ? 0 : amounts[i].doubleValue();
        }
        return values;
    }

    /** The revenue figure the last applied snapshot drew, in the snapshot's own units. */
    public double revenueForCapture() {
        return drawnRevenueToday;
    }

    /**
     * Capture hook: sells a plan to the first ACTIVE customer through the same path the plans
     * screen uses, so a still can show the dashboard figure move because of a real write.
     *
     * @param plan the plan to sell
     * @throws Exception when the sale is refused
     */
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

    /**
     * Queries the DAOs and computes every dashboard figure. Runs on the background thread —
     * no JavaFX types are touched here.
     */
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
        List<Attendance> attendance = new AttendanceDao().findSince(today.minusDays(14));
        List<com.gym.model.Equipment> equipment = new EquipmentDao().findAll();
        List<TrainerAvailability> slots = new TrainerAvailabilityDao().findAll();

        Map<Integer, String> customerNames = new HashMap<>();
        for (Customer customer : customers) {
            customerNames.put(customer.getId(), customer.getFullName());
        }

        // Revenue today (voided payments never count, rules 6/19) and the 14-day revenue trend,
        // summed in BigDecimal so the card reports the ledger total rather than a double idea of it.
        Revenue revenue = revenue(payments, today, 14);
        BigDecimal revenueToday = revenue.today();
        int paymentsToday = revenue.paymentsToday();
        BigDecimal[] revenueTrend = revenue.trend();

        // Attendance: today's hourly load, the trailing-14-day hourly baseline and the live
        // occupancy figures. The member trend is its own series (memberships), not check-ins.
        double[] todayHourly = new double[CHART_HOURS];
        double[] baselineHourly = new double[CHART_HOURS];
        double[] memberTrend = activeMembersTrend(customers, memberships, today);
        AttendanceDao attendanceDao = new AttendanceDao();
        int checkedInToday = attendanceDao.countOn(today);
        int insideNow = AttendanceLedger.insideNow(attendance);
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

        // Sessions today: rule 17 capacity counts CONFIRMED occupancy per published slot only.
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

        // Equipment health and active plan distribution (active = unexpired ACTIVE).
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

        // Rule-5 check-in candidates: ACTIVE customer with an unexpired ACTIVE membership.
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

    /**
     * First hour on the traffic chart's X axis. 06:00 is the gym's opening hour everywhere else
     * in the app (availability slots and both density heatmaps start there), so the traffic
     * chart covers the same window instead of starting at 07:00 and clamping 06:00 check-ins
     * into the 07:00 bucket.
     */
    static final int CHART_FIRST_HOUR = 6;

    /** Hours the traffic chart plots: 06:00 through 21:00 inclusive, one bucket each. */
    static final int CHART_HOURS = 16;

    /** Buckets a check-in time (HH:mm) into the 06:00-21:00 chart hour (clamped). */
    static int hourBucket(String checkIn) {
        int hour;
        try {
            hour = Integer.parseInt(checkIn.trim().substring(0, 2));
        } catch (RuntimeException e) {
            return 0;
        }
        return Math.max(0, Math.min(CHART_HOURS - 1, hour - CHART_FIRST_HOUR));
    }

    /** The traffic chart's X labels, one per hour: "06:00" through "21:00". */
    static String[] hourLabels() {
        String[] labels = new String[CHART_HOURS];
        for (int i = 0; i < CHART_HOURS; i++) {
            labels[i] = String.format(Locale.ROOT, "%02d:00", CHART_FIRST_HOUR + i);
        }
        return labels;
    }

    /**
     * One hourly series whose points carry the chart's hour labels. {@link M3DataSeries#of}
     * labels its points "1", "2", ... which is what the traffic chart used to print under an
     * "Hourly Attendance" title: the X axis must read the hours the buckets stand for.
     */
    static M3DataSeries hourlySeries(String name, double[] values) {
        M3DataSeries series = new M3DataSeries(name);
        String[] labels = hourLabels();
        int count = Math.min(values == null ? 0 : values.length, labels.length);
        for (int i = 0; i < count; i++) {
            series.getData().add(new M3DataPoint(labels[i], values[i]));
        }
        return series;
    }

    /**
     * Members on a live plan on each of the last 14 days, oldest first: one point per day, the
     * count of distinct ACTIVE customers whose recorded membership period covers that day and
     * that were not cancelled. This is the series under the ACTIVE MEMBERS card; it used to be
     * the day's check-in count, a different metric under the same label.
     */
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

    /** A stored ISO date, or null when the column is blank or not a date. */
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

    /** User-facing agenda copy for a session status (sentence case, no enum shout). */
    private static String sessionStatusLabel(SessionStatus status) {
        return switch (status) {
            case REQUESTED -> I18n.tr("dashboard.status.pending");
            case CONFIRMED -> I18n.tr("dashboard.status.confirmed");
            case COMPLETED -> I18n.tr("dashboard.status.completed");
            case NO_SHOW -> I18n.tr("dashboard.status.noShow");
            case CANCELLED -> I18n.tr("dashboard.status.cancelled");
        };
    }

    /** Applies a finished snapshot to the cards, charts, agenda and telemetry label. */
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
        // The copy fields are read by applyKpiCopy, so they are assigned first: applying the
        // copy before them rendered the PREVIOUS snapshot's numbers in every delta badge
        // ("of 0 total", "from 0 payments" beside a headline of 21 and $200.00), and a later
        // width-class pass then re-applied them with the right values, which is why two
        // captures of the same screen disagreed.
        totalMembersForCopy = snapshot.totalMembers();
        paymentsTodayForCopy = snapshot.paymentsToday();
        pendingSessionsForCopy = snapshot.pendingSessions();
        applyKpiCopy(isCompactWidth());

        refreshGreetingAndClock();
        capacityStatusLabel.setText(I18n.tr("dashboard.hero.occupancy", snapshot.insideNow(),
                snapshot.activeMembers(), snapshot.checkedInToday()));

        mountSparkline(statActiveMembers, memberSparkline, snapshot.memberTrend());
        mountSparkline(statDailyRevenue, revenueSparkline, chartPoints(snapshot.revenueTrend()));

        // The chip used to carry a hardcoded "+8/MIN". Show the real figure instead: the
        // check-ins recorded in the hour we are in (the chart's 06:00-21:00 buckets).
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

    /**
     * The hero clock. English keeps the 12-hour form with its {@code AM}/{@code PM} marker;
     * Arabic reads 24-hour ({@code 15:10}), because a Latin {@code PM} inside an otherwise
     * Arabic line is the one Latin word the locale cannot localize. Numerals stay Latin in
     * both, which is the app's money and figure policy (every controller formats with
     * {@code Locale.ROOT}).
     */
    private String clockText() {
        LocalTime now = LocalTime.now();
        return now.format(DateTimeFormatter.ofPattern(I18n.isRtl() ? "HH:mm" : "h:mm a",
                Locale.ROOT));
    }

    /** Mounts one sparkline inside its KPI card with the given real history. */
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

    /** Wires the agenda columns and the confirm row action; rows come from the snapshot. */
    private void wireAgendaColumns() {
        // Column widths sized to the agenda card at the bento split (~452-544px content):
        // the old 612px sum pushed Coach cells to "Coach Sara Manso…" and Status past the
        // pane edge. A sliver of h-scroll remains at the narrowest split; every visible
        // column renders whole.
        agendaTable.getColumns().add(new M3DataTable.Column<>(I18n.tr("dashboard.column.time"), row -> (String) row[0], 56.0));
        agendaTable.getColumns().add(new M3DataTable.Column<>(I18n.tr("dashboard.column.session"), row -> (String) row[1], 124.0));
        agendaTable.getColumns().add(new M3DataTable.Column<>(I18n.tr("dashboard.column.coach"), row -> (String) row[2], 140.0));
        agendaTable.getColumns().add(new M3DataTable.Column<>(I18n.tr("dashboard.column.capacity"), row -> (String) row[3], 64.0));
        agendaTable.getColumns().add(new M3DataTable.Column<>(I18n.tr("dashboard.column.status"), row -> (String) row[4], 84.0));
        agendaTable.setOnRowAction(this::confirmPendingSession);
    }

    /**
     * Confirms a pending (REQUESTED) session through {@code SessionDao} under rule 18 — the
     * DAO owns the transition check, the UI renders its answer and re-queries so the row, the
     * capacity and the KPI delta all reflect the database.
     */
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

    /** Singular/plural maintenance delta copy ("1 Unit in Maintenance"). */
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

    /**
     * Applies every KPI card's title and delta copy for the current width class: on the
     * compact 2x2 grid the long deltas ("of 20 members on roster") squeezed the titles to
     * "ACTIVE ME…" slivers, so compact cards carry short deltas — the full copy stays
     * reachable through the stat card's own tooltips ("title — delta").
     */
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

    /**
     * Applies the current width class to the hero and bento rows by swapping between two
     * layouts that SHARE the same nodes (the M3AdaptiveScaffold swap pattern): desktop widths
     * keep the side-by-side hero and stretching card rows, compact widths stack the hero and
     * the cards full-width, because a card row cannot fit a 600dp window and a clipped card
     * reads as broken. Idempotent fills, so repeated swaps are safe.
     */
    private void applyDashboardLayout() {
        // Compact treatment covers COMPACT, MEDIUM and the low end of EXPANDED: the
        // side-by-side hero needs ~950px (full occupancy line + three action buttons), so
        // everything below HERO_MIN_WIDTH stacks — see isCompactWidth().
        boolean compact = isCompactWidth();
        applyKpiCopy(compact);
        if (compact) {
            statusRow.setPrefHeight(20); // full-width hero: the occupancy line never wraps
            heroColumn.setManaged(true);
            heroColumn.getChildren().setAll(greetingBlock, actionsBar);
            heroBannerCard.setContent(heroColumn);
            heroBannerCard.setPrefHeight(124);
        } else {
            statusRow.setPrefHeight(-1); // side-by-side hero: computed height so a wrapped line is never clipped
            heroRow.getChildren().setAll(greetingBlock, heroSpacer, actionsBar);
            heroBannerCard.setContent(heroRow);
            heroBannerCard.setPrefHeight(96);
            // Out of the layout now: unmanaged, so it can never be laid out over the page again.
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

    /**
     * Puts one compact container into the bento grid and manages it.
     *
     * <p>The compact containers are declared UNMANAGED in {@code dashboard.fxml}: they are layout
     * variants of the page, not page content, and an empty VBox or GridPane left as a sibling of
     * the content host still gets stretched to the whole page by the root StackPane and takes
     * every click meant for the page. Management is therefore handed over exactly when a
     * container is part of the layout, and taken back when the desktop rows replace it.
     */
    private void mountCompact(int index, javafx.scene.Node container) {
        container.setManaged(true);
        bentoGrid.getChildren().set(index, container);
    }

    /** Takes a compact container back out of the layout: unmanaged, so it never covers the page. */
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
        // Semantic role mapping, no hardcoded hex: available = the success state → the tertiary
        // accent (green family under this seed), in-maintenance = the problem state → the error
        // role. Retired units close the ring in the neutral secondary accent.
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

    /** Quick check-in: the split button's leading action opens the eligible-member menu. */
    private void wireQuickCheckIn() {
        quickActionSplitBtn.setOnAction(e -> openCheckInMenu(quickActionSplitBtn));
        quickActionSplitBtn.setMenu(null);
    }

    /**
     * The check-in menu lists the rule-5 eligible members at the last load (ACTIVE customer
     * with an unexpired ACTIVE membership). Choosing one runs the real check-in through
     * {@code AttendanceDao}; without eligible members the answer says exactly that.
     */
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

    /**
     * Rule-5 check-in through {@code AttendanceDao}: an ACTIVE customer with an unexpired
     * membership checks in; a same-day re-check-in updates the existing row instead of
     * inserting a duplicate. Success re-queries the dashboard so occupancy and trends follow.
     */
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

    /** The floating speed dial mirrors the two real dashboard answers. */
    private void wireSpeedDial() {
        quickActionSpeedDial.addAction(I18n.tr("dashboard.dial.checkIn"), M3Icon.symbol("person"),
                () -> openCheckInMenu(quickActionSpeedDial));
        quickActionSpeedDial.addAction(I18n.tr("dashboard.dial.refresh"), M3Icon.symbol("refresh"), this::refreshData);
    }
}
