package com.gym.controller;

import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.data.MembershipSales;
import com.gym.data.MemberStanding;
import com.gym.dao.PaymentDao;
import com.gym.model.Customer;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.PaymentMethod;
import com.gym.model.PlanType;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.Money;
import com.gym.ui.UiKit;
import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.carousel.M3Carousel;
import io.m3fx.controls.chart.M3BarChart;
import io.m3fx.controls.chart.M3DataPoint;
import io.m3fx.controls.chart.M3DataSeries;
import io.m3fx.controls.chip.ChipVariant;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.common.M3Tooltip;
import io.m3fx.controls.data.M3DataTable;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.sheet.M3SideSheet;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.controls.textfield.TextFieldVariant;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Controller for Membership Plans & Subscription Tiers screen (ACT-16-MEMBERSHIP).
 *
 * <p>Data contract (DECISIONS.md 77/78, task C6): the tier carousel, agreement funnel, roster
 * and inspector run on real data through one {@link Data#loadAsync} snapshot (MembershipDao +
 * PaymentDao + CustomerDao). The lifecycle actions enforce rule 7 via
 * {@code MembershipDao.update} mirroring the CLI's arithmetic — freeze stores the day counter
 * (ACTIVE-only), unfreeze shifts the end date and clears the counter, renew extends the plan
 * window and a CANCELLED renewal is refused; cancel is destructive and confirms with rule
 * copy. Sell inserts a real agreement for an ACTIVE customer at the plan's own price, read
 * through {@code PlanCatalogue} (a plan that carries no price is refused by name rather than
 * sold at whatever sold last). The funnel is
 * an honest agreement history (sold -> paid -> active -> yearly) computed from Membership +
 * Payment rows — no invented conversion numbers. Every DAO {@code ValidationException}
 * surfaces verbatim in a status message.
 *
 * <p>The node tree lives in {@code /fxml/membership.fxml} (standard FXML: it loads with a
 * plain {@link javafx.fxml.FXMLLoader}); loading it injects every {@code @FXML} field below,
 * and {@link #wireView()} adds what markup cannot express — handlers, tooltips, smooth
 * scrolling and the parameterized inspector placeholders.
 */
public class MembershipController implements ScreenController {

    // ---- View fields (injected from membership.fxml) ----
    @FXML private StackPane viewRoot;
    @FXML private M3Carousel tierCarousel;
    @FXML private M3BarChart conversionFunnelChart;
    @FXML private M3DataTable<String> membershipDataTable;
    @FXML private M3TextField searchMemberField;
    @FXML private M3Chip chipExpiringFilter;
    @FXML private M3Button btnTopSell;
    @FXML private M3Card cardMonthly;
    @FXML private M3Card cardYearlyVip;
    @FXML private M3Card cardQuarterly;
    @FXML private M3Button btnRenewAction;
    @FXML private M3Button btnFreezeAction;
    @FXML private M3Button btnUnfreezeAction;
    @FXML private M3Button btnCancelAction;
    @FXML private M3SideSheet membershipDetailSheet;
    @FXML private M3IconButton btnCloseInspector;

    private final ObservableList<String> masterLedger = FXCollections.observableArrayList();
    /** Membership id of the row activated in the roster (the lifecycle target), or null. */
    private Integer selectedMembershipId;
    /** Rows of the current snapshot in table order; the id travels in column 5 of each row. */
    private final Map<String, Integer> rowMembershipIds = new HashMap<>();

    /** Content host around the workspace: swaps loading/error states around DAO loads. */
    @FXML private StackPane contentHost;
    /** The workspace's own smooth vertical ScrollPane (loading/error swap keeps it). */
    @FXML private ScrollPane workspaceScroll;
    /** The workspace node, restored after loading/error states. */
    private Node workspaceView;

    // ---- Responsive layout (width-class reflow, shared nodes — see applyMembershipLayout) ----
    /** Desktop split: agreement funnel and roster side by side (38/62 percent columns). */
    @FXML private GridPane splitGrid;
    /** Compact counterpart of the split: the SAME panes stacked full-width. Starts EMPTY. */
    private static final double SPLIT_WITH_SHEET_MIN_WIDTH = 900.0;
    private static final double ROSTER_WITH_RENEWS_MIN_WIDTH = 560.0;

    @FXML private VBox splitStack;
    @FXML private VBox funnelCard;
    private M3DataTable.Column<String> renewsColumn;
    @FXML private VBox rosterCard;
    /** Desktop top row: title, spacer, search and the sell action share one line. */
    @FXML private HBox topRow;
    /** Compact counterpart of the top row: the SAME nodes stacked (title above controls). */
    @FXML private VBox topStack;
    /** The search/sell controls row of the compact top stack. */
    @FXML private HBox controlsRow;
    /** The wrapping title label, shared by both top-bar layouts. */
    @FXML private Label screenTitle;
    /** The desktop top row's grow spacer (moved back in on the expanded swap). */
    @FXML private Region topSpacer;
    /** The top app bar container (the row/stack swap target). */
    @FXML private VBox topBarBox;
    /** The scrollable workspace (the split grid/stack swap target). */
    @FXML private VBox workspace;
    /** Current window width class driving the top-bar and split swaps. */
    private WindowSizeClass membershipWidthClass = WindowSizeClass.EXPANDED;

    /** Hosts M3 status messages and dialogs for this screen (attached to the scene root at runtime). */
    private M3Overlay feedback;

    /** Labels of the inspector sheet, filled from the selected agreement. */
    @FXML private Label lblInspectorCustomer;
    @FXML private Label lblInspectorStatus;
    @FXML private Label lblInspectorFrozen;
    @FXML private Label lblInspectorDates;
    @FXML private Label lblInspectorOutstanding;

    /**
     * Creates the screen: loads the FXML tree (which injects every field), wires behavior and
     * starts the first real load. Same ordering semantics the FXMLLoader used to provide: the
     * node tree exists before the former {@code initialize()} work runs.
     */
    public MembershipController() {
        // The node tree lives in /fxml/membership.fxml; loading it injects every @FXML field.
        viewRoot = FxmlSupport.load(this, "membership");
        // The compact-layout counterparts stay code-created: they start EMPTY and are filled
        // by applyMembershipLayout on the first width-class swap (filling them up front would
        // steal the panes out of the desktop split).
        workspaceView = workspace;
        wireView();
        wireRosterColumns();
        wireFilterListeners();
        feedback = UiKit.installFeedback(viewRoot);
        loadAgreements();

        // Width-class listener (library breakpoints, same pattern as the shell's
        // applyResponsiveChrome and the dashboard's applyDashboardLayout): swaps the top bar
        // and the funnel/roster split between the desktop and compact layouts. Deferred with
        // Platform.runLater so the children lists are never mutated re-entrantly mid-layout.
        membershipDetailSheet.widthProperty().addListener((obs, oldWidth, width) -> {
            if (membershipDetailSheet.isVisible()) {
                applyInspectorLayout();
            }
        });
        viewRoot.widthProperty().addListener((obs, oldWidth, width) -> {
            double w = width.doubleValue();
            if (w <= 0) {
                return;
            }
            WindowSizeClass next = WindowSizeClass.forWidth(w);
            if (next == membershipWidthClass) {
                return;
            }
            membershipWidthClass = next;
            Platform.runLater(this::applyMembershipLayout);
        });
    }

    /**
     * Wires behavior onto the nodes loaded from {@code membership.fxml}: every button handler,
     * the inspector close tooltip, smooth scrolling on the workspace and the parameterized
     * inspector placeholders (FXML {@code %key} resources cannot pass format arguments).
     */
    private void wireView() {
        // The basis belongs in a tooltip in plain words, not as a rule number in the label.
        lblInspectorOutstanding.setTooltip(new Tooltip(
                I18n.tr("membership.inspector.outstandingBasis")));
        AppShellController.enableSmoothScrolling(workspaceScroll);
        btnTopSell.setOnAction(e -> onSell());
        btnRenewAction.setOnAction(e -> onRenew());
        btnFreezeAction.setOnAction(e -> onFreeze());
        btnUnfreezeAction.setOnAction(e -> onUnfreeze());
        btnCancelAction.setOnAction(e -> onCancel());
        // Selling, renewing, freezing, unfreezing and cancelling all write the agreement, so the
        // matrix has the last word on the control as well as in the DAO.
        com.gym.ui.PermissionGate.apply(btnTopSell, com.gym.model.Permission.MEMBERSHIP_SELL);
        com.gym.ui.PermissionGate.apply(btnRenewAction, com.gym.model.Permission.MEMBERSHIP_WRITE);
        com.gym.ui.PermissionGate.apply(btnFreezeAction, com.gym.model.Permission.MEMBERSHIP_WRITE);
        com.gym.ui.PermissionGate.apply(btnUnfreezeAction, com.gym.model.Permission.MEMBERSHIP_WRITE);
        com.gym.ui.PermissionGate.apply(btnCancelAction, com.gym.model.Permission.MEMBERSHIP_WRITE);
        Tooltip.install(btnCloseInspector,
                M3Tooltip.plain(I18n.tr("membership.inspector.closeTooltip")));
        btnCloseInspector.setOnAction(e -> onCloseDetailSheet());
        lblInspectorCustomer.setText(I18n.tr("membership.inspector.customer", "-"));
        lblInspectorStatus.setText(I18n.tr("membership.inspector.status", "-", "-"));
        lblInspectorFrozen.setText(I18n.tr("membership.inspector.frozen", "-"));
        lblInspectorDates.setText(I18n.tr("membership.inspector.dates", "-", "-"));
        lblInspectorOutstanding.setText(I18n.tr("membership.inspector.outstanding", "-"));
    }


    /**
     * Applies the current width class to the top bar and the funnel/roster split by swapping
     * between two layouts that SHARE the same nodes: desktop widths keep the side-by-side
     * split and one-line top bar, compact widths stack the panes full-width and move the
     * title above the controls, because neither the 38/62 split nor the one-line bar can fit
     * a 600dp window without clipping. Idempotent fills, so repeated swaps are safe.
     */
    private void applyMembershipLayout() {
        boolean compact = membershipWidthClass != WindowSizeClass.EXPANDED;
        if (compact) {
            if (topRow.getChildren().contains(screenTitle)) {
                topRow.getChildren().remove(screenTitle);
                controlsRow.getChildren().setAll(searchMemberField, btnTopSell);
                HBox.setHgrow(searchMemberField, Priority.ALWAYS);
                topStack.getChildren().setAll(screenTitle, controlsRow);
                topBarBox.getChildren().set(0, topStack);
            }
            if (splitGrid.getChildren().size() == 2) {
                splitStack.getChildren().setAll(splitGrid.getChildren().get(0),
                        splitGrid.getChildren().get(1));
                workspace.getChildren().set(1, splitStack);
            }
            return;
        }
        if (!topRow.getChildren().contains(screenTitle)) {
            topStack.getChildren().clear();
            controlsRow.getChildren().clear();
            topRow.getChildren().setAll(screenTitle, topSpacer, searchMemberField, btnTopSell);
            HBox.setHgrow(topSpacer, Priority.ALWAYS);
            HBox.setHgrow(searchMemberField, Priority.NEVER);
            topBarBox.getChildren().set(0, topRow);
        }
        if (splitStack.getChildren().size() == 2) {
            splitGrid.getChildren().setAll(splitStack.getChildren().get(0),
                    splitStack.getChildren().get(1));
            workspace.getChildren().set(1, splitGrid);
        }
    }

    private void applyRosterColumns(double room) {
        if (membershipDataTable == null || membershipDataTable.getColumns().size() < 4) {
            return;
        }
        boolean fitsRenews = room >= ROSTER_WITH_RENEWS_MIN_WIDTH;
        javafx.collections.ObservableList<M3DataTable.Column<String>> columns =
                membershipDataTable.getColumns();
        M3DataTable.Column<String> renews = columns.get(3);
        if (fitsRenews && !columns.contains(renewsColumn)) {
            columns.add(renewsColumn);
        } else if (!fitsRenews && columns.contains(renewsColumn)) {
            columns.remove(renewsColumn);
        }
    }

    /**
     * The member cell draws the name over the membership id as two nodes.
     *
     * <p>Both used to sit in one text node as "name (M-0002)". A text node lays out from its first
     * strong character, so a name in Arabic turned the whole cell right to left: the id moved to
     * the left edge and the brackets wrapped the id instead of the name. Direction marks inside
     * the string did not survive that layout. Two nodes cannot be reordered against each other:
     * each draws its own run in its own direction, and the column order is the layout's, so the
     * Arabic rows read like the Latin ones.
     */
    private static Node memberCell(String row) {
        Label name = new Label(rowField(row, 0));
        name.getStyleClass().add("m3-data-table-cell");
        name.setWrapText(true);
        Label code = new Label(rowField(row, 5));
        code.getStyleClass().add("m3-list-supporting");
        VBox cell = new VBox(2, name, code);
        cell.setAlignment(Pos.CENTER_LEFT);
        return cell;
    }

    /** Small label with one style class. */
    private static Label styledLabel(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }


    /** Wires the roster columns once; the fifth (off-width) column carries the membership id. */
    private void wireRosterColumns() {
        // Widths sum to ~480px so the renewal dates render whole at the compact roster
        // card (the old 550px sum cut "2027-11-09" to "2027-11-" mid-value).
        renewsColumn = new M3DataTable.Column<String>(
                I18n.tr("membership.column.renews"), r -> rowField(r, 3), 110);
        membershipDataTable.getColumns().addAll(List.of(
                new M3DataTable.Column<String>(
                        I18n.tr("membership.column.member"),
                        r -> rowField(r, 0) + " (" + rowField(r, 5) + ")", 240)
                        .withCellFactory((row, value) -> memberCell(row)),
                new M3DataTable.Column<String>(
                        I18n.tr("membership.column.plan"), r -> rowField(r, 1), 100),
                new M3DataTable.Column<String>(
                        I18n.tr("membership.column.status"), r -> rowField(r, 2), 100),
                renewsColumn));
    }

    /** One pipe-separated roster field (the hidden 5th field carries the membership id). */
    private static String rowField(String row, int index) {
        String[] parts = row.split("\\|", -1);
        return index < parts.length ? parts[index] : "";
    }

    /**
     * Loads the real agreements on a background task: the bootstrap, Membership/Payment/
     * Customer queries and the snapshot computation run off the FX thread. Shows
     * {@link UiKit#loadingState()} while running and {@link UiKit#errorState()} with retry on
     * failure.
     */
    private void loadAgreements() {
        Data.loadAsync(contentHost,
            () -> {
                Data.ensureReady();
                return buildSnapshot();
            },
            snapshot -> {
                contentHost.getChildren().set(0, workspaceView);
                applySnapshot(snapshot);
            },
            error -> contentHost.getChildren().setAll(UiKit.errorState(
                    error.getMessage() == null ? error.toString() : error.getMessage(),
                    this::loadAgreements)));
    }

    /**
     * Queries the agreements, payments and customers and computes the funnel, tier stats and
     * roster rows. Runs on the background thread — no JavaFX types touched here.
     */
    private MembershipSnapshot buildSnapshot() throws Exception {
        Data.ensureReady();
        LocalDate today = LocalDate.now();
        List<Membership> memberships = new MembershipDao().findAll();
        List<com.gym.model.Payment> payments = new PaymentDao().findAll();
        List<Customer> customers = new CustomerDao().findAll();
        Map<Integer, String> customerNames = new HashMap<>();
        for (Customer customer : customers) {
            customerNames.put(customer.getId(), customer.getFullName());
        }

        // Per-agreement non-voided payment sums (rule 6/19: voided money never counts).
        // Summed in BigDecimal: money is exact end to end (DECISIONS 31), and a KPI that adds
        // payments as double disagrees with the ledger it came from.
        Map<Integer, BigDecimal> paidByMembership = new HashMap<>();
        for (com.gym.model.Payment payment : payments) {
            if (payment.isVoided() || payment.getMembershipId() == null) {
                continue;
            }
            paidByMembership.merge(payment.getMembershipId(),
                    payment.getAmount(), BigDecimal::add);
        }

        Map<Integer, Membership> heldByMember = new HashMap<>();
        Map<Integer, String> stackedEndByMember = new HashMap<>();
        for (Membership membership : memberships) {
            if (membership.getStatus() == MembershipStatus.CANCELLED) {
                continue;
            }
            String end = membership.getEndDate();
            String stacked = stackedEndByMember.get(membership.getCustomerId());
            if (end != null && (stacked == null || end.compareTo(stacked) > 0)) {
                stackedEndByMember.put(membership.getCustomerId(), end);
            }
            Membership held = heldByMember.get(membership.getCustomerId());
            if (held == null || laterEnd(end, held.getEndDate())) {
                heldByMember.put(membership.getCustomerId(), membership);
            }
        }

        List<AgreementRow> rows = new ArrayList<>();
        Map<PlanType, Integer> soldPlans = new HashMap<>();
        Map<PlanType, Integer> activePlans = new HashMap<>();
        Map<PlanType, List<BigDecimal>> pricesByPlan = new HashMap<>();
        int paidCount = 0;
        int activeCount = 0;
        int yearlyActive = 0;
        for (Membership membership : memberships) {
            PlanType plan = membership.getPlan() == null ? PlanType.MONTHLY : membership.getPlan();
            soldPlans.merge(plan, 1, Integer::sum);
            BigDecimal price = membership.getPrice() == null ? BigDecimal.ZERO : membership.getPrice();
            pricesByPlan.computeIfAbsent(plan, k -> new ArrayList<>()).add(price);
            BigDecimal paid = paidByMembership.getOrDefault(membership.getId(), BigDecimal.ZERO);
            if (paid.compareTo(BigDecimal.ZERO) > 0) {
                paidCount++;
            }
            boolean cancelled = membership.getStatus() == MembershipStatus.CANCELLED;
            if (!cancelled && heldByMember.get(membership.getCustomerId()) != membership) {
                continue;
            }
            String heldEnd = cancelled ? membership.getEndDate()
                    : stackedEndByMember.getOrDefault(membership.getCustomerId(),
                            membership.getEndDate());
            rows.add(new AgreementRow(membership.getId(),
                    customerNames.getOrDefault(membership.getCustomerId(),
                            I18n.tr("membership.customerFallback", membership.getCustomerId())),
                    "M-" + String.format("%04d", membership.getCustomerId()),
                    planLabel(plan), statusLabel(membership.getStatus(), heldEnd, today),
                    heldEnd == null ? "-" : heldEnd));
        }

        activePlans.putAll(activePlansByTier(customers, memberships, today));
        for (int count : activePlans.values()) {
            activeCount += count;
        }
        yearlyActive = activePlans.getOrDefault(PlanType.YEARLY, 0);

        Map<PlanType, BigDecimal> avgPriceByPlan = new HashMap<>();
        for (Map.Entry<PlanType, List<BigDecimal>> entry : pricesByPlan.entrySet()) {
            avgPriceByPlan.put(entry.getKey(), Money.average(entry.getValue()));
        }
        return new MembershipSnapshot(rows, soldPlans, activePlans, avgPriceByPlan,
                memberships.size(), paidCount, activeCount, yearlyActive);
    }

    static Map<PlanType, Integer> activePlansByTier(List<Customer> customers,
                                                    List<Membership> memberships,
                                                    LocalDate today) {
        Map<Integer, CustomerStatus> statusByCustomer = new HashMap<>();
        for (Customer customer : customers) {
            statusByCustomer.put(customer.getId(), customer.getStatus());
        }
        Map<Integer, List<Membership>> agreementsByCustomer = new HashMap<>();
        Map<Integer, Membership> held = new HashMap<>();
        for (Membership membership : memberships) {
            agreementsByCustomer.computeIfAbsent(membership.getCustomerId(),
                    id -> new ArrayList<>()).add(membership);
            if (membership.getStatus() == MembershipStatus.CANCELLED) {
                continue;
            }
            Membership current = held.get(membership.getCustomerId());
            if (current == null || laterEnd(membership.getEndDate(), current.getEndDate())) {
                held.put(membership.getCustomerId(), membership);
            }
        }
        Map<PlanType, Integer> active = new HashMap<>();
        for (Map.Entry<Integer, Membership> entry : held.entrySet()) {
            MemberStanding standing = MemberStanding.of(statusByCustomer.get(entry.getKey()),
                    agreementsByCustomer.get(entry.getKey()), today);
            if (standing != MemberStanding.ACTIVE && standing != MemberStanding.EXPIRING) {
                continue;
            }
            PlanType plan = entry.getValue().getPlan() == null
                    ? PlanType.MONTHLY : entry.getValue().getPlan();
            active.merge(plan, 1, Integer::sum);
        }
        return active;
    }

    private static boolean laterEnd(String candidate, String current) {
        if (candidate == null || candidate.isBlank()) {
            return false;
        }
        return current == null || current.isBlank() || candidate.compareTo(current) > 0;
    }

    /** User-facing status copy: the enum plus the derived expiring/expired state. */
    private static String statusLabel(MembershipStatus status, String endDate, LocalDate today) {
        if (status == MembershipStatus.CANCELLED) {
            return I18n.tr("membership.status.cancelled");
        }
        if (status == MembershipStatus.FROZEN) {
            return I18n.tr("membership.status.frozen");
        }
        if (endDate != null && !endDate.isBlank() && LocalDate.parse(endDate).isBefore(today)) {
            return I18n.tr("membership.status.expired");
        }
        if (endDate != null && !endDate.isBlank()
                && !LocalDate.parse(endDate).isAfter(today.plusDays(7))) {
            return I18n.tr("membership.status.expiring");
        }
        return I18n.tr("membership.status.active");
    }

    private static String planLabel(PlanType plan) {
        return switch (plan == null ? PlanType.MONTHLY : plan) {
            case MONTHLY -> I18n.tr("membership.plan.monthly");
            case QUARTERLY -> I18n.tr("membership.plan.quarterly");
            case YEARLY -> I18n.tr("membership.plan.yearly");
        };
    }

    /** Plan window length in days (mirrors the CLI's rule-7 arithmetic). */
    /**
     * Renews one agreement through {@code MembershipDao.update}: the new term runs from the later
     * of today and the current expiry, so a member still in term stacks and a lapsed one starts
     * today. Rule 7 refuses a CANCELLED agreement.
     *
     * @param id the agreement to renew
     */
    private void renewAgreement(int id) {
        Data.submit(
                () -> {
                    Membership current = new MembershipDao().findById(id);
                    if (current == null) {
                        throw new com.gym.exception.ValidationException(
                                I18n.tr("membership.error.gone"));
                    }
                    if (current.getStatus() == MembershipStatus.CANCELLED) {
                        throw new com.gym.exception.ValidationException(
                                I18n.tr("membership.error.renewCancelled"));
                    }
                    LocalDate baseDate = MembershipDao.termBase(
                            expiryOrNull(current.getEndDate()), LocalDate.now());
                    current.setEndDate(baseDate.plusDays(planDays(current.getPlan())).toString());
                    current.setStatus(MembershipStatus.ACTIVE);
                    new MembershipDao().update(current);
                    return current;
                },
                renewed -> {
                    feedback.showStatus(I18n.tr("membership.status.renewed",
                            renewed.getEndDate()));
                    applyActionBarFromMutation(renewed);
                    loadAgreements();
                },
                error -> feedback.showStatus(I18n.tr("membership.status.renewFailed",
                        error.getMessage())));
    }

    /** Capture hook: renews one agreement through the page's own path. */
    public void renewForCapture(int membershipId) {
        renewAgreement(membershipId);
    }

    /** Capture hook: selects one agreement in the inspector, the way its row click does. */
    public void selectAgreementForCapture(int membershipId) {
        selectedMembershipId = membershipId;
        applyDetailSheet();
    }

    /**
     * Capture hook: sets one agreement's standing directly, so a still can start from a state the
     * seed does not contain (a frozen or cancelled agreement) and put it back afterwards. This
     * builds the state to photograph; the transition under test still runs through the page's own
     * action, never through this.
     *
     * @param membershipId the agreement
     * @param status the standing to store
     * @param frozenDays the frozen-day counter that goes with it
     */
    public void setStandingForCapture(int membershipId, String status, int frozenDays) {
        try {
            com.gym.model.Membership current = new MembershipDao().findById(membershipId);
            if (current == null) {
                return;
            }
            current.setStatus(MembershipStatus.valueOf(status));
            current.setFrozenDays(frozenDays);
            new MembershipDao().update(current);
            applyDetailSheet();
        } catch (Exception ex) {
            // A capture setup that cannot run leaves the state as it was; the still shows that.
        }
    }

    /** Capture hook: the standing label the inspector is showing, for a still that must prove it. */
    public String inspectorStatusForCapture() {
        return lblInspectorStatus == null ? "" : lblInspectorStatus.getText();
    }

    /** The day an expiry string names, or null when it is missing or blank. */
    private static LocalDate expiryOrNull(String date) {
        return date == null || date.isBlank() ? null : LocalDate.parse(date);
    }

    private static int planDays(PlanType plan) {
        return switch (plan == null ? PlanType.MONTHLY : plan) {
            case MONTHLY -> 30;
            case QUARTERLY -> 90;
            case YEARLY -> 365;
        };
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    /** The funnel/tier snapshot values, computed off the FX thread. */
    private record AgreementRow(int membershipId, String memberName, String memberCode,
                                String planLabel, String statusLabel, String renewsLabel) {
    }

    private record MembershipSnapshot(List<AgreementRow> rows,
                                      Map<PlanType, Integer> soldPlans,
                                      Map<PlanType, Integer> activePlans,
                                      Map<PlanType, BigDecimal> avgPriceByPlan,
                                      int totalSold, int paidCount,
                                      int activeCount, int yearlyActive) {
    }

    /** Applies a finished snapshot: tier cards, funnel, roster rows and filters. */
    private void applySnapshot(MembershipSnapshot snapshot) {
        applyTierCards(snapshot);
        populateFunnelChart(snapshot);
        rebuildLedgerRows(snapshot);
        membershipDataTable.getItems().setAll(masterLedger);
        applyFilter();
    }

    /**
     * Tier cards from PlanType reality: active-count and average sold price per plan from the
     * loaded agreements (no invented marketing prices).
     */
    private void applyTierCards(MembershipSnapshot snapshot) {
        cardMonthly.setContent(tierCardContent(I18n.tr("membership.tier.monthly.title"), PlanType.MONTHLY, snapshot));
        cardQuarterly.setContent(tierCardContent(I18n.tr("membership.tier.quarterly.title"), PlanType.QUARTERLY, snapshot));
        cardYearlyVip.setContent(tierCardContent(I18n.tr("membership.tier.yearly.title"), PlanType.YEARLY, snapshot));
    }

    /** One tier card body: active count and the plan's average sold price, real. */
    private VBox tierCardContent(String title, PlanType plan, MembershipSnapshot snapshot) {
        int active = snapshot.activePlans().getOrDefault(plan, 0);
        int sold = snapshot.soldPlans().getOrDefault(plan, 0);
        BigDecimal avgPrice = snapshot.avgPriceByPlan().getOrDefault(plan, BigDecimal.ZERO);
        // The metric is a value + caption pair: one long headline-medium string slivered
        // mid-amount on every tier card ("$60.00 average sold …" — the card skin does not
        // honor wrapped-content minimums), so the amount renders alone and the caption
        // carries the unit on its own line.
        Label headline = styledLabel(sold == 0 ? I18n.tr("membership.tier.noSales")
                : Money.format(avgPrice),
                "headline-medium");
        headline.setWrapText(true);
        headline.setMinWidth(0);
        Region bodySpacer = new Region();
        VBox.setVgrow(bodySpacer, Priority.ALWAYS);
        M3Button sell = new M3Button(I18n.tr("membership.action.sellPlan", planLabel(plan)), ButtonVariant.OUTLINED);
        sell.getStyleClass().add("m3-button-outlined");
        sell.setMaxWidth(Double.MAX_VALUE);
        sell.setId("btnSellPlan" + plan.name());
        sell.setOnAction(e -> onSell(plan));
        return new VBox(10,
                styledLabel(title, "title-medium"),
                headline,
                styledLabel(sold == 0 ? I18n.tr("membership.tier.noSalesCaption")
                        : I18n.tr("membership.tier.avgCaption"),
                        "body-small"),
                styledLabel(I18n.tr("membership.tier.stats", active, sold), "body-small"),
                bodySpacer,
                sell);
    }

    /**
     * Honest agreement-history funnel computed from Membership+Payment rows (replaces the
     * invented conversion telemetry): sold -> with a recorded payment -> active today ->
     * yearly commitments. Each stage is a subset of the previous one.
     */
    /**
     * Honest plan-distribution chart from MembershipDao rows (replaces the invented conversion
     * funnel): active agreements per PlanType. A funnel was rejected deliberately - paid and
     * active agreements are overlapping sets, not nested stages, so a funnel shape would
     * misrepresent them.
     */
    private void populateFunnelChart(MembershipSnapshot snapshot) {
        M3DataSeries plans = new M3DataSeries(I18n.tr("membership.series.plans"));
        plans.getData().addAll(List.of(
                new M3DataPoint(I18n.tr("membership.plan.monthly"),
                        snapshot.activePlans().getOrDefault(PlanType.MONTHLY, 0)),
                new M3DataPoint(I18n.tr("membership.plan.quarterly"),
                        snapshot.activePlans().getOrDefault(PlanType.QUARTERLY, 0)),
                new M3DataPoint(I18n.tr("membership.plan.yearly"),
                        snapshot.activePlans().getOrDefault(PlanType.YEARLY, 0))));
        conversionFunnelChart.getSeriesList().setAll(plans);
    }

    /** Rebuilds the ledger rows from the snapshot (member label, plan, status, renews, id). */
    private void rebuildLedgerRows(MembershipSnapshot snapshot) {
        rowMembershipIds.clear();
        masterLedger.clear();
        for (AgreementRow row : snapshot.rows()) {
            String tableRow = row.memberName() + "|" + row.planLabel() + "|"
                    + row.statusLabel() + "|" + row.renewsLabel() + "|"
                    + row.membershipId() + "|" + row.memberCode();
            rowMembershipIds.put(tableRow, row.membershipId());
            masterLedger.add(tableRow);
        }
    }

    private void wireFilterListeners() {
        searchMemberField.textProperty().addListener((obs, oldV, newV) -> applyFilter());
        chipExpiringFilter.selectedProperty().addListener((obs, oldV, newV) -> applyFilter());
        membershipDataTable.setOnRowAction(row -> {
            selectedMembershipId = rowMembershipIds.get(row);
            applyDetailSheet();
            membershipDetailSheet.setVisible(true);
            applyInspectorLayout();
        });
    }

    private void applyFilter() {
        String query = searchMemberField.getText() != null
                ? searchMemberField.getText().trim().toLowerCase(Locale.ROOT) : "";
        boolean onlyExpiring = chipExpiringFilter.isSelected();

        List<String> filtered = new ArrayList<>();
        for (String row : masterLedger) {
            String status = rowField(row, 2);
            if (onlyExpiring && !I18n.tr("membership.status.expiring").equals(status)
                    && !I18n.tr("membership.status.expired").equals(status)) {
                continue;
            }
            if (!query.isEmpty() && !row.toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            filtered.add(row);
        }
        membershipDataTable.getItems().setAll(filtered);
    }

    /** Refreshes the inspector sheet from the selected agreement's real data. */
    private void applyDetailSheet() {
        Integer id = selectedMembershipId;
        if (id == null) {
            applyActionBar(null);
            lblInspectorCustomer.setText(I18n.tr("membership.inspector.customer", "-"));
            lblInspectorStatus.setText(I18n.tr("membership.inspector.status", "-", "-"));
            lblInspectorFrozen.setText(I18n.tr("membership.inspector.frozen", "-"));
            lblInspectorDates.setText(I18n.tr("membership.inspector.dates", "-", "-"));
            lblInspectorOutstanding.setText(I18n.tr("membership.inspector.outstanding", "-"));
            return;
        }
        Data.submit(
                () -> {
                    Data.ensureReady();
                    Membership membership = new MembershipDao().findById(id);
                    // Rule 6 is answered by PaymentDao: the inspector used to add the payments
                    // up a third time, in double, over every payment in the database.
                    BigDecimal outstanding = membership == null ? BigDecimal.ZERO
                            : new PaymentDao().outstandingForMembership(membership.getId());
                    String customerName = null;
                    if (membership != null) {
                        Customer customer = new CustomerDao().findById(membership.getCustomerId());
                        customerName = customer == null ? null : customer.getFullName();
                    }
                    return new Object[] {membership, outstanding, customerName};
                },
                read -> {
                    Membership membership = (Membership) read[0];
                    BigDecimal outstanding = (BigDecimal) read[1];
                    String customerName = (String) read[2];
                    if (membership == null) {
                        applyActionBar(null);
                        lblInspectorCustomer.setText(I18n.tr("membership.inspector.customerGone"));
                        lblInspectorStatus.setText(I18n.tr("membership.inspector.status", "-", "-"));
                        lblInspectorFrozen.setText(I18n.tr("membership.inspector.frozen", "-"));
                        lblInspectorDates.setText(I18n.tr("membership.inspector.dates", "-", "-"));
                        lblInspectorOutstanding.setText(I18n.tr("membership.inspector.outstanding", "-"));
                        return;
                    }
                    lblInspectorCustomer.setText(I18n.tr("membership.inspector.customer",
                            customerName == null
                                    ? I18n.tr("membership.customerFallback", membership.getCustomerId())
                                    : customerName));
                    lblInspectorStatus.setText(I18n.tr("membership.inspector.status",
                            membership.getStatus(), planLabel(membership.getPlan())));
                    lblInspectorFrozen.setText(I18n.tr("membership.inspector.frozen",
                            membership.getFrozenDays()));
                    lblInspectorDates.setText(I18n.tr("membership.inspector.dates",
                            orEmpty(membership.getStartDate()), orEmpty(membership.getEndDate())));
                    lblInspectorOutstanding.setText(I18n.tr("membership.inspector.outstanding",
                            Money.format(outstanding)));
                    applyActionBar(membership);
                },
                error -> lblInspectorCustomer.setText(I18n.tr("membership.error.loadFailed",
                        error.getMessage())));
    }

    /**
     * The four actions on offer, derived from the agreement's own status: an active agreement
     * freezes, a frozen one unfreezes, and a cancelled one is neither renewed nor cancelled
     * again because the DAO refuses both. The permission gate has the last word, so a narrowed
     * operator still sees less than this.
     */
    private void applyActionBar(Membership membership) {
        MembershipStatus status = membership == null ? null : membership.getStatus();
        com.gym.model.MembershipActions actions = com.gym.model.MembershipActions.of(status)
                .narrowedBy(com.gym.security.Permissions.allows(
                        com.gym.model.Permission.MEMBERSHIP_WRITE));
        com.gym.ui.PermissionGate.setDisabled(btnFreezeAction,
                com.gym.model.Permission.MEMBERSHIP_WRITE, !actions.freeze());
        com.gym.ui.PermissionGate.setDisabled(btnUnfreezeAction,
                com.gym.model.Permission.MEMBERSHIP_WRITE, !actions.unfreeze());
        com.gym.ui.PermissionGate.setDisabled(btnRenewAction,
                com.gym.model.Permission.MEMBERSHIP_WRITE, !actions.renew());
        com.gym.ui.PermissionGate.setDisabled(btnCancelAction,
                com.gym.model.Permission.MEMBERSHIP_WRITE, !actions.cancel());
    }

    /**
     * Rebuilds the bar from a mutation's own result, so the bar follows the write it just made
     * rather than whichever roster read finishes last. A result for a row the operator has
     * since moved away from leaves the bar alone.
     */
    private void applyActionBarFromMutation(Membership membership) {
        if (membership != null && selectedMembershipId != null
                && selectedMembershipId == membership.getId()) {
            applyActionBar(membership);
        }
    }

    /**
     * Rule-7 lifecycle target resolution: re-reads the agreement through the DAO so the
     * arithmetic below works on the database state, not a stale copy.
     */
    private Membership currentMembership() throws Exception {
        Integer id = selectedMembershipId;
        if (id == null) {
            throw new com.gym.exception.ValidationException(
                    I18n.tr("membership.error.selectRow"));
        }
        Membership membership = new MembershipDao().findById(id);
        if (membership == null) {
            throw new com.gym.exception.ValidationException(
                    I18n.tr("membership.error.gone"));
        }
        return membership;
    }

    /**
     * Rule 7 renew through {@code MembershipDao.update}: extends the end date by the plan
     * window from today (an expired plan reactivates) and refuses a CANCELLED agreement with
     * the rule copy.
     */
    public void onRenew() {
        try {
            Membership target = currentMembership();
            M3Button cancel = M3Button.text(I18n.tr("membership.dialog.renew.cancel"));
            M3Button renew = M3Button.text(I18n.tr("membership.dialog.renew.confirm",
                    planLabel(target.getPlan())));
            M3Dialog dialog = M3Dialog.basic(I18n.tr("membership.dialog.renew.title",
                            planLabel(target.getPlan()).toLowerCase(Locale.ROOT)),
                    new Label(I18n.tr("membership.dialog.renew.body")),
                    cancel, renew);
            dialog.setDefaultAction(renew::activate);
            cancel.setOnAction(e -> dialog.hide());
            renew.setOnAction(e -> {
                dialog.hide();
                renewAgreement(target.getId());
            });
            feedback.showDialog(dialog);
        } catch (Exception e) {
            // Bootstrap or lookup failures answer the same way as rule refusals: a status message
            // with the DAO's own message.
            feedback.showStatus(e.getMessage());
        }
    }

    /**
     * Rule 7 freeze through {@code MembershipDao.update}: only an ACTIVE agreement freezes and
     * the frozen-day counter is stored. Destructive, so it confirms with a day-count field.
     */
    public void onFreeze() {
        try {
            Membership target = currentMembership();
            M3TextField daysField = new M3TextField(I18n.tr("membership.dialog.freeze.prompt"), TextFieldVariant.OUTLINED);
            daysField.setSupportingText(I18n.tr("membership.dialog.freeze.helper"));
            M3Button cancel = M3Button.text(I18n.tr("membership.dialog.freeze.cancel"));
            M3Button freeze = M3Button.text(I18n.tr("membership.dialog.freeze.confirm"));
            M3Dialog dialog = M3Dialog.basic(I18n.tr("membership.dialog.freeze.title"),
                    new VBox(10,
                            new Label(I18n.tr("membership.dialog.freeze.body")),
                            daysField),
                    cancel, freeze);
            dialog.setDefaultAction(freeze::activate);
            cancel.setOnAction(e -> dialog.hide());
            freeze.setOnAction(e -> {
                Double daysValue = parseDays(daysField);
                if (daysValue == null) {
                    return;
                }
                dialog.hide();
                int id = target.getId();
                int days = daysValue.intValue();
                Data.submit(
                        () -> {
                            Membership current = new MembershipDao().findById(id);
                            if (current == null) {
                                throw new com.gym.exception.ValidationException(
                                        I18n.tr("membership.error.gone"));
                            }
                            if (current.getStatus() != MembershipStatus.ACTIVE) {
                                throw new com.gym.exception.ValidationException(
                                        I18n.tr("membership.error.freezeState", current.getStatus()));
                            }
                            current.setStatus(MembershipStatus.FROZEN);
                            current.setFrozenDays(days);
                            new MembershipDao().update(current);
                            return current;
                        },
                        frozen -> {
                            feedback.showStatus(I18n.tr("membership.status.frozenNotice", days));
                            applyActionBarFromMutation(frozen);
                            loadAgreements();
                        },
                        error -> feedback.showStatus(I18n.tr("membership.status.freezeFailed",
                                error.getMessage())));
            });
            feedback.showDialog(dialog);
        } catch (Exception e) {
            // Bootstrap or lookup failures answer the same way as rule refusals: a status message
            // with the DAO's own message.
            feedback.showStatus(e.getMessage());
        }
    }

    /**
     * Rule 7 unfreeze through {@code MembershipDao.update}: the end date shifts forward by the
     * stored frozen days and the counter clears. Non-destructive, so no confirm.
     */
    public void onUnfreeze() {
        try {
            Membership target = currentMembership();
            int id = target.getId();
            Data.submit(
                    () -> com.gym.data.MemberLifecycle.unfreeze(id),
                    unfrozen -> {
                        feedback.showStatus(I18n.tr("membership.status.unfrozen",
                                unfrozen.getEndDate()));
                        applyActionBarFromMutation(unfrozen);
                        loadAgreements();
                    },
                    error -> feedback.showStatus(I18n.tr("membership.status.unfreezeFailed",
                            error.getMessage())));
        } catch (Exception e) {
            // Bootstrap or lookup failures answer the same way as rule refusals: a status message
            // with the DAO's own message.
            feedback.showStatus(e.getMessage());
        }
    }

    /**
     * Rule 7 cancel: destructive, so it confirms with rule copy first, then sets the agreement
     * CANCELLED through {@code MembershipDao.update} (a later renewal is refused by the DAO).
     */
    public void onCancel() {
        try {
            Membership target = currentMembership();
            M3Button keep = M3Button.text(I18n.tr("membership.dialog.cancel.cancel"));
            M3Button confirm = M3Button.text(I18n.tr("membership.action.cancel"));
            M3Dialog dialog = M3Dialog.basic(I18n.tr("membership.dialog.cancel.title"),
                    new Label(I18n.tr("membership.dialog.cancel.body", target.getId())),
                    keep, confirm);
            dialog.setDefaultAction(confirm::activate);
            keep.setOnAction(e -> dialog.hide());
            confirm.setOnAction(e -> {
                dialog.hide();
                int id = target.getId();
                Data.submit(
                        () -> {
                            Membership current = new MembershipDao().findById(id);
                            if (current == null) {
                                throw new com.gym.exception.ValidationException(
                                        I18n.tr("membership.error.gone"));
                            }
                            current.setStatus(MembershipStatus.CANCELLED);
                            new MembershipDao().update(current);
                            return current;
                        },
                        cancelled -> {
                            feedback.showStatus(I18n.tr("membership.status.cancelledNotice"));
                            applyActionBarFromMutation(cancelled);
                            loadAgreements();
                        },
                        error -> feedback.showStatus(I18n.tr("membership.status.cancelFailed",
                                error.getMessage())));
            });
            feedback.showDialog(dialog);
        } catch (Exception e) {
            // Bootstrap or lookup failures answer the same way as rule refusals: a status message
            // with the DAO's own message.
            feedback.showStatus(e.getMessage());
        }
    }

    /**
     * Sell: inserts a real agreement for an ACTIVE customer (picked from a menu) starting
     * today at the plan price, through {@code MembershipDao.insert}.
     */
    public void onSell() {
        openCustomerPickerMenu(null);
    }

    /** Sells the given plan to an ACTIVE customer picked from a menu. */
    public void onSell(PlanType plan) {
        openCustomerPickerMenu(plan);
    }

    /**
     * Capture seam: opens the sell picker with no plan fixed, the way the page's own Sell button
     * does, so a still can show the member list and the plan step it leads to.
     */
    public void openSellPickerForCapture() {
        openCustomerPickerMenu(null);
    }

    /**
     * The Sell picker: a searchable panel over the members a plan may be sold to. It used to be a
     * flat menu of ACTIVE customers only, so a member whose agreement was cancelled could not be
     * found at all. Eligibility is the same rule the sale itself enforces (never a deleted member,
     * never a suspended one), and the search matches a name, a phone or an id.
     */
    private void openCustomerPickerMenu(PlanType fixedPlan) {
        Data.submit(
                () -> {
                    Data.ensureReady();
                    LocalDate today = LocalDate.now();
                    Map<Integer, List<Membership>> agreements = new HashMap<>();
                    for (Membership membership : new MembershipDao().findAll()) {
                        agreements.computeIfAbsent(membership.getCustomerId(), id -> new ArrayList<>())
                                .add(membership);
                    }
                    List<Customer> sellable = new ArrayList<>();
                    for (Customer customer : new CustomerDao().findAll()) {
                        MemberStanding standing = MemberStanding.of(customer.getStatus(),
                                agreements.get(customer.getId()), today);
                        if (standing != MemberStanding.INACTIVE
                                && standing != MemberStanding.SUSPENDED) {
                            sellable.add(customer);
                        }
                    }
                    return sellable;
                },
                sellable -> showCustomerPicker(sellable, fixedPlan),
                error -> feedback.showStatus(I18n.tr("membership.status.customersFailed", error.getMessage())));
    }

    /** Builds the picker panel in the view, so it is on screen rather than in a popup. */
    private void showCustomerPicker(List<Customer> sellable, PlanType fixedPlan) {
        closeCustomerPicker();
        M3TextField search = new M3TextField();
        search.setId("memberPickerSearch");
        // M3TextField is a VBox with a floating label, not a TextField: the hint is its label text.
        search.setLabelText(I18n.tr("membership.picker.prompt"));
        javafx.scene.control.ListView<Customer> results = new javafx.scene.control.ListView<>();
        results.setId("memberPickerResults");
        results.setPrefHeight(300);
        results.getItems().setAll(sellable);
        javafx.scene.control.Button sell = new javafx.scene.control.Button(
                I18n.tr("membership.picker.choose"));
        sell.setId("btnMemberPickerChoose");
        javafx.scene.control.Button close = new javafx.scene.control.Button(
                I18n.tr("membership.picker.cancel"));
        close.setId("btnMemberPickerClose");
        close.setOnAction(e -> closeCustomerPicker());
        javafx.scene.layout.HBox buttons = new javafx.scene.layout.HBox(12, close, sell);
        javafx.scene.layout.VBox panel = pickerPanel();
        Runnable choose = () -> {
            Customer picked = results.getSelectionModel().getSelectedItem();
            if (picked == null) {
                feedback.showStatus(I18n.tr("membership.picker.none"));
                return;
            }
            if (fixedPlan != null) {
                closeCustomerPicker();
                sellAgreement(picked.getId(), fixedPlan);
                return;
            }
            showPlanChooser(panel, picked);
        };
        results.setCellFactory(view -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(Customer customer, boolean empty) {
                super.updateItem(customer, empty);
                setText(empty || customer == null ? null
                        : customer.getFullName() + "  \u00b7  " + customer.getPhone()
                                + "  \u00b7  M-" + String.format("%04d", customer.getId()));
            }

            {
                // The row answers on the first click. Waiting for a second click or a press on the
                // choose button is what made a row look like it did nothing.
                setOnMouseClicked(clicked -> {
                    if (getItem() != null) {
                        view.getSelectionModel().select(getItem());
                        choose.run();
                    }
                });
            }
        });
        search.textProperty().addListener((obs, old, typed) -> {
            String needle = typed == null ? "" : typed.trim().toLowerCase();
            List<Customer> matches = new ArrayList<>();
            for (Customer customer : sellable) {
                String haystack = (customer.getFullName() + " " + customer.getPhone()
                        + " M-" + String.format("%04d", customer.getId())).toLowerCase();
                if (needle.isEmpty() || haystack.contains(needle)) {
                    matches.add(customer);
                }
            }
            results.getItems().setAll(matches);
        });
        sell.setOnAction(e -> choose.run());
        panel.getChildren().setAll(pickerTitle(I18n.tr("membership.picker.title")), search, results,
                buttons);
        viewRoot.getChildren().add(panel);
    }

    /**
     * The second step of a sale: the plans the picked member can be sold, each with the price it
     * will be charged and the term it buys. A name on its own does not tell the person behind the
     * counter what they are about to take, so the price and the term are the row.
     */
    private void showPlanChooser(javafx.scene.layout.VBox panel, Customer member) {
        javafx.scene.layout.VBox rows = new javafx.scene.layout.VBox(8);
        rows.setId("memberPickerPlans");
        for (PlanType plan : PlanType.values()) {
            rows.getChildren().add(planRow(panel, member, plan));
        }
        javafx.scene.control.Button back = new javafx.scene.control.Button(
                I18n.tr("membership.picker.cancel"));
        back.setId("btnMemberPickerClose");
        back.setOnAction(e -> closeCustomerPicker());
        javafx.scene.layout.HBox buttons = new javafx.scene.layout.HBox(12, back);
        panel.getChildren().setAll(pickerHeading(member.getFullName()), methodChips(), rows,
                buttons);
    }

    /** One plan as the operator reads it: what it is, what it costs, how long it lasts. */
    private javafx.scene.Node planRow(javafx.scene.layout.VBox panel, Customer member,
            PlanType plan) {
        javafx.scene.control.Label name = new javafx.scene.control.Label(planLabel(plan));
        name.getStyleClass().add("title-medium");
        javafx.scene.control.Label terms = new javafx.scene.control.Label(planTerms(plan));
        terms.getStyleClass().add("body-small");
        javafx.scene.layout.VBox row = new javafx.scene.layout.VBox(2, name, terms);
        row.getStyleClass().add("picker-plan-row");
        row.setId("planRow" + plan.name());
        row.setOnMouseClicked(clicked -> {
            closeCustomerPicker();
            sellAgreement(member.getId(), plan);
        });
        return row;
    }

    /** The plan's own price and the term it buys, or the reason it has no price. */
    private String planTerms(PlanType plan) {
        BigDecimal price = com.gym.model.PlanCatalogue.priceOf(plan).orElse(null);
        if (price == null) {
            return I18n.tr("membership.picker.noPrice");
        }
        String term = I18n.tr("membership.picker.planTerm", MembershipSales.planDays(plan));
        return I18n.tr("membership.picker.planRow", I18n.isolate(Money.format(price)),
                I18n.isolate(term));
    }

    /**
     * The plan step's heading: whose plan it is on one line, the question it asks on the next. The
     * member's name is isolated so a Latin run inside the Arabic sentence keeps its own direction
     * instead of running into the word before it.
     */
    private javafx.scene.layout.VBox pickerHeading(String memberName) {
        javafx.scene.control.Label title = pickerTitle(
                I18n.tr("membership.picker.planTitle", I18n.isolate(memberName)));
        javafx.scene.control.Label subtitle = new javafx.scene.control.Label(
                I18n.tr("membership.picker.planSubtitle"));
        subtitle.getStyleClass().add("body-small");
        return new javafx.scene.layout.VBox(2, title, subtitle);
    }

    private PaymentMethod chosenMethod = PaymentMethod.CARD;

    private javafx.scene.control.ToggleGroup methodGroup;
    private M3Chip chipMethodCard;
    private M3Chip chipMethodCash;
    private M3Chip chipMethodTransfer;

    private javafx.scene.layout.HBox methodChips() {
        chipMethodCard = new M3Chip(I18n.tr("payment.method.card"), ChipVariant.FILTER);
        chipMethodCash = new M3Chip(I18n.tr("payment.method.cash"), ChipVariant.FILTER);
        chipMethodTransfer = new M3Chip(I18n.tr("payment.method.transfer"), ChipVariant.FILTER);
        methodGroup = new javafx.scene.control.ToggleGroup();
        methodGroup.getToggles().addAll(chipMethodCard, chipMethodCash, chipMethodTransfer);
        chipMethodCard.setSelected(true);
        chosenMethod = PaymentMethod.CARD;
        methodGroup.selectedToggleProperty().addListener((obs, previous, current) -> {
            if (current == null && previous != null) {
                previous.setSelected(true);
            }
        });
        javafx.scene.layout.HBox row = new javafx.scene.layout.HBox(8,
                chipMethodCard, chipMethodCash, chipMethodTransfer);
        row.setId("planMethodChips");
        row.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        return row;
    }

    private PaymentMethod chosenMethod() {
        javafx.scene.control.Toggle selected =
                methodGroup == null ? null : methodGroup.getSelectedToggle();
        if (selected == chipMethodCash) {
            return PaymentMethod.CASH;
        }
        if (selected == chipMethodTransfer) {
            return PaymentMethod.TRANSFER;
        }
        return PaymentMethod.CARD;
    }

    private javafx.scene.control.Label pickerTitle(String text) {
        javafx.scene.control.Label title = new javafx.scene.control.Label(text);
        title.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");
        return title;
    }

    private javafx.scene.layout.VBox pickerPanel() {
        javafx.scene.layout.VBox panel = new javafx.scene.layout.VBox(12);
        panel.setId("memberPickerPanel");
        panel.setMaxWidth(560);
        panel.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        panel.setStyle("-fx-background-color: white; -fx-padding: 20; -fx-border-color: #c9c9c9;"
                + " -fx-border-radius: 12; -fx-background-radius: 12;");
        javafx.scene.layout.StackPane.setAlignment(panel, javafx.geometry.Pos.CENTER);
        return panel;
    }

    /** Removes the picker panel if it is on screen. */
    private void closeCustomerPicker() {
        viewRoot.getChildren().removeIf(node -> "memberPickerPanel".equals(node.getId()));
    }

    /**
     * Inserts the agreement at the price this plan was last sold at, starting today (rule 7
     * window). There is no plan-catalogue table in the schema: the price lives on each
     * agreement, so the newest agreement on the plan is the only real source for a new one. A
     * plan the gym has never sold has no price on record, and the sale is refused rather than
     * inventing a number.
     */
    private void sellAgreement(int customerId, PlanType plan) {
        PaymentMethod method = chosenMethod();
        Data.submit(
                () -> com.gym.data.MembershipSales.sellForReceipt(customerId, plan, method),
                sale -> {
                    com.gym.model.Membership sold = sale.membership();
                    feedback.showStatus(I18n.tr("membership.status.sold", planLabel(sold.getPlan()),
                            sold.getCustomerId(), sold.getEndDate()));
                    showSaleReceipt(sold, sale.receiptNo());
                    loadAgreements();
                },
                error -> feedback.showStatus(I18n.tr("membership.status.sellFailed",
                        error.getMessage())));
    }

    /**
     * The receipt a sale ends with: the moment the money is taken, the operator gets the number
     * the payment was written under, the member, the plan, the amount and the term, so the
     * customer can be handed proof without hunting for it.
     */
    private void showSaleReceipt(com.gym.model.Membership sold, String receiptNo) {
        VBox paper = new VBox(10,
                new Label(I18n.tr("membership.receipt.number", receiptNo)),
                new Label(I18n.tr("membership.inspector.customer",
                        customerName(sold.getCustomerId()))),
                new Label(I18n.tr("membership.inspector.status", planLabel(sold.getPlan()),
                        I18n.tr("membership.receipt.sold"))),
                new Label(I18n.tr("membership.inspector.dates", orEmpty(sold.getStartDate()),
                        orEmpty(sold.getEndDate()))),
                receiptRule(),
                styledLabel(I18n.tr("membership.receipt.amount", Money.format(sold.getPrice())),
                        "headline-small-emphasized"));
        paper.setId("saleReceiptPaper");
        paper.getStyleClass().add("receipt-paper-surface");
        paper.setPadding(new Insets(20, 24, 20, 24));
        paper.setAlignment(Pos.TOP_LEFT);
        paper.setMaxWidth(Region.USE_PREF_SIZE);
        paper.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane centred = new StackPane(paper);
        centred.setAlignment(Pos.CENTER);
        M3Button done = new M3Button(I18n.tr("membership.receipt.close"), ButtonVariant.FILLED);
        done.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(done, Priority.ALWAYS);
        M3Dialog dialog = M3Dialog.basic(I18n.tr("membership.receipt.title"), centred, done);
        dialog.getActionsBox().setAlignment(Pos.CENTER);
        dialog.setMaxWidth(Region.USE_PREF_SIZE);
        dialog.setDefaultAction(done::activate);
        done.setOnAction(e -> dialog.hide());
        feedback.showDialog(dialog);
    }

    private Region receiptRule() {
        Region rule = new Region();
        rule.getStyleClass().add("receipt-rule");
        VBox.setMargin(rule, new Insets(4, 0, 4, 0));
        return rule;
    }

    private String customerName(int customerId) {
        try {
            com.gym.model.Customer customer = new com.gym.dao.CustomerDao().findById(customerId);
            return customer == null
                    ? I18n.tr("membership.customerFallback", customerId)
                    : customer.getFullName();
        } catch (Exception ex) {
            return I18n.tr("membership.customerFallback", customerId);
        }
    }

    private Double parseDays(M3TextField field) {
        try {
            double value = Double.parseDouble(field.getText() == null ? "" : field.getText().trim());
            if (value >= 1 && value <= 365) {
                field.setError(false);
                return value;
            }
        } catch (NumberFormatException ignored) {
            // falls through to the error state
        }
        field.setError(true);
        feedback.showStatus(I18n.tr("membership.status.freezeRange"));
        return null;
    }

    public void onCloseDetailSheet() {
        membershipDetailSheet.setVisible(false);
        applyInspectorLayout();
    }

    private void applyInspectorLayout() {
        boolean open = membershipDetailSheet.isVisible();
        double sheetWidth = membershipDetailSheet.getWidth() > 0
                ? membershipDetailSheet.getWidth() : membershipDetailSheet.getPrefWidth();
        double inset = open ? sheetWidth + 16 : 0;
        if (workspace != null) {
            workspace.setPadding(I18n.isRtl()
                    ? new Insets(0, 0, 0, inset) : new Insets(0, inset, 0, 0));
        }
        double room = viewRoot.getWidth() - inset;
        boolean narrow = open && room < SPLIT_WITH_SHEET_MIN_WIDTH;
        applyRosterColumns(room);
        if (funnelCard != null) {
            funnelCard.setVisible(!narrow);
            funnelCard.setManaged(!narrow);
        }
        if (splitGrid != null && splitGrid.getColumnConstraints().size() == 2) {
            splitGrid.getColumnConstraints().get(0).setPercentWidth(narrow ? 0 : 38);
            splitGrid.getColumnConstraints().get(1).setPercentWidth(narrow ? 100 : 62);
        }
    }

    /** Shows an anchored menu; without a window (headless preview) it answers via status message. */
    private void showMenuBelow(Node anchor, M3Menu menu, String fallback) {
        if (anchor.getScene() == null || anchor.getScene().getWindow() == null) {
            feedback.showStatus(fallback);
            return;
        }
        menu.showBelow(anchor);
    }

}
