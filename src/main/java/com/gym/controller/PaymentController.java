package com.gym.controller;

import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.dao.PaymentDao;
import com.gym.dao.SessionDao;
import com.gym.dao.TrainerSubscriptionDao;
import com.gym.exception.DatabaseException;
import com.gym.exception.ValidationException;
import com.gym.model.Customer;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.Payment;
import com.gym.model.PaymentMethod;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.TrainerSubscription;
import com.gym.model.SubscriptionStatus;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.UiKit;
import com.gym.util.PhoneUtil;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.button.M3SplitButton;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.data.M3DataTable;
import io.m3fx.controls.data.M3StatCard;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.glass.M3GlassPane;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.list.M3ListItem;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.sheet.M3BottomSheet;
import io.m3fx.controls.textfield.M3TextField;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Controller for Cashless POS Register &amp; Split Billing screen (ACT-17-BILLING).
 *
 * <p>Data contract (DECISIONS.md 77/78, task C6): the ledger, the KPIs and the balance lookup
 * run on real {@code PaymentDao} rows through one {@link Data#loadAsync} snapshot, with the
 * rule-6 outstanding balance computed in one place here ({@link #outstandingTotal}), from the same
 * per-item split the record flow needs, in {@code BigDecimal}. It is not taken from the CLI's
 * {@code GymRulesHelper.computeOutstandingBalance} because DECISIONS.md 100 keeps
 * {@code com.gym.cli} out of the GUI; the two agree because both are price minus non-voided
 * payments per item, and moving rule 6 into the DAO layer (the shape DECISIONS.md 96 uses) would
 * leave one copy for both entry points.
 * Record inserts through {@code PaymentDao} with rule 12 (exactly one
 * linked item; the DAO surfaces any customer-match refusal); the target item is the
 * customer's oldest unpaid item of the selected type, resolved by the balance lookup. Void
 * follows rule 19 — void fields on the row (previous amount, reason, date), no hard delete —
 * and offers a same-item replacement payment so receipts reconcile. The receipt lookup uses
 * {@code PaymentDao.findByReceiptNo} and the receipt sheet renders the real, itemized row.
 *
 * <p>The node tree is declared in {@code payment.fxml} and loaded by {@link FxmlSupport}: register pane (lookup, charge item, tender pads), financial ledger,
 * digital receipt drawer on liquid glass.
 */
public class PaymentController implements ScreenController {

    // ---- View fields (injected from payment.fxml) ----
    @FXML private StackPane viewRoot;
    @FXML private M3TextField txtSearchReceipt;
    @FXML private M3TextField txtCustomerLookup;
    @FXML private Label lblCustomerName;
    @FXML private Label lblCustomerBalance;
    @FXML private RadioButton rbMembership;
    @FXML private RadioButton rbSubscription;
    @FXML private RadioButton rbSession;
    @FXML private M3Chip chipMethodCard;
    @FXML private M3Chip chipMethodCash;
    @FXML private M3Chip chipMethodTransfer;
    @FXML private M3TextField txtPaymentAmount;
    @FXML private M3SplitButton actionSplitButton;
    @FXML private M3DataTable<LedgerRow> paymentDataTable;
    @FXML private M3StatCard statRevenueCard;
    @FXML private M3StatCard statUnpaidCard;
    @FXML private M3Button btnShowReceipt;
    @FXML private M3Button btnVoidPayment;
    @FXML private M3Button balanceBtn;
    @FXML private M3Button tender20;
    @FXML private M3Button tender50;
    @FXML private M3Button tender100;
    @FXML private M3Button tenderExact;
    @FXML private M3Button closeBtn;
    /** The liquid glass chrome around the receipt drawer, placed by the FXML. */
    @FXML private M3GlassPane receiptGlass;
    @FXML private M3BottomSheet receiptBottomSheet;
    @FXML private Label lblReceiptDetails;

    /** Hosts M3 status messages and dialogs for this screen (attached to the scene root at runtime). */
    private final M3Overlay feedback = new M3Overlay();
    /** Most recent ledger row activated by a click — the Void button's only target. */
    private LedgerRow selectedPaymentRow;

    /** Exclusive single-selection group behind the three tender-method chips. */
    private ToggleGroup methodGroup;

    /** Content host around the workspace: swaps loading/error states around DAO loads. */
    @FXML private StackPane contentHost;
    /** The workspace node, restored after loading/error states. */
    @FXML private Node workspaceView;

    // ---- Responsive layout (width-class reflow, shared nodes — see applyBillingLayout) ----
    /** Desktop top row: title, spacer, receipt search and the lookup action share one line. */
    @FXML private HBox topRow;
    /** Compact counterpart of the top row: the SAME nodes stacked (title above controls). */
    @FXML private VBox topStack;
    /** The receipt search/lookup controls row of the compact top stack. */
    @FXML private HBox topControlsRow;
    /** The wrapping screen title, shared by both top-bar layouts. */
    @FXML private Label topTitle;
    /** The desktop top row's grow spacer (moved back in on the expanded swap). */
    @FXML private Region topSpacer;
    /** The top app bar container (the row/stack swap target). */
    @FXML private VBox topBarBox;
    /** The receipt lookup action, shared by both top-bar layouts. */
    @FXML private M3Button lookupReceiptBtn;
    /** The customer name / unpaid balance pair, side by side at desktop widths. */
    @FXML private HBox balanceRow;
    /** Compact counterpart of the balance pair: the SAME labels stacked. Starts EMPTY. */
    @FXML private VBox balanceStack;
    /** The desktop balance pair's grow spacer (moved back in on the expanded swap). */
    @FXML private Region balanceSpacer;
    /** The register pane (left of the desktop split; full-width first at compact). */
    @FXML private VBox registerPane;
    @FXML private VBox settleEmptyState;
    @FXML private M3Button emptyLookupBtn;
    @FXML private javafx.scene.Node balanceCard;
    /** The ledger pane (right of the desktop split; full-width second at compact). */
    @FXML private VBox ledgerPane;
    /** The two financial stat cards, side by side at desktop widths. */
    @FXML private HBox telemetryRow;
    /** Compact counterpart of the telemetry pair: the SAME cards stacked. Starts EMPTY. */
    @FXML private VBox telemetryStack;
    /** Compact counterpart of the workspace: the SAME panes stacked full-width. */
    @FXML private VBox compactWorkspace;
    /** Desktop workspace split: register left (44%), ledger right. */
    private SplitPane workspaceSplit;
    /** Current window width class driving the top-bar, balance and workspace swaps. */
    private WindowSizeClass billingWidthClass = WindowSizeClass.EXPANDED;

    /** Customers of the current snapshot, kept for the lookup flow. */
    private final List<Customer> customerDirectory = new ArrayList<>();
    /** The customer resolved by the last balance lookup, or null. */
    private Customer resolvedCustomer;
    /** The resolved customer's unpaid items by type (rule 6), refreshed with every lookup. */
    private final Map<String, List<UnpaidItem>> unpaidByType = new HashMap<>();

    /** The suggestion list anchored under the lookup field, built on first use. */
    private VBox lookupSuggestions;
    /** True once the customer directory has been asked for, so the typeahead loads it once. */
    private boolean directoryRequested;
    /** Suppresses the suggestion rebuild while a picked row fills the field. */
    private boolean pickingSuggestion;
    /** How many matches the typeahead lists before it stops. */
    private static final int LOOKUP_SUGGESTION_LIMIT = 5;

    /** One unpaid rule-6 item (the record-payment target). */
    private record UnpaidItem(String type, int itemId, BigDecimal outstanding) {
    }

    /**
     * One ledger row, typed. The payment id is a field of the row, never a cell of a joined
     * string: a member name containing a pipe used to shift every value after it.
     */
    private record LedgerRow(String date, Integer customerId, String customerName,
                             PaymentMethod method, BigDecimal amount, boolean voided,
                             int paymentId) {
    }

    /** One customer resolved by the balance lookup: the row, their rule-6 balance, their items. */
    private record LookupResult(Customer customer, BigDecimal outstanding,
                                Map<String, List<UnpaidItem>> unpaid) {
    }

    /** How many times a record retries when another insert takes the receipt number first. */
    private static final int RECEIPT_ATTEMPTS = 3;

    /** Builds one payment once its receipt number is known (the retry loop re-invokes it). */
    private interface ReceiptedPayment {
        Payment withReceipt(String receiptNo);
    }

    /** The immutable result of one background snapshot. */
    private record PaymentSnapshot(List<LedgerRow> ledgerRows, BigDecimal revenueToday,
                                   BigDecimal totalOutstanding) {
    }

    /**
     * Builds the complete Cashless POS &amp; Billing view and initializes all behavior. Loads
     * the FXML (which injects every {@code @FXML} field) before the behavior is wired.
     */
    public PaymentController() {
        viewRoot = FxmlSupport.load(this, "payment");
        wireView();

        keepPaymentMethodsExclusive();
        wireLedgerColumns();
        installFeedbackLayer(paymentDataTable);
        loadPayments();

        paymentDataTable.setOnRowAction(this::selectPaymentRow);
    }

    /**
     * The settle form only means something with an athlete resolved: with none, the screen
     * shows one empty state that says so and offers the lookup, instead of a full form whose
     * only possible outcome is a refusal. The rule itself lives below the UI in
     * PaymentDao.validate(); this is the early refusal for the user's benefit.
     */
    private void applyAthletePresence(boolean present) {
        for (javafx.scene.Node child : registerPane.getChildren()) {
            if (child == settleEmptyState || child == balanceCard) {
                continue;
            }
            child.setVisible(present);
            child.setManaged(present);
        }
        settleEmptyState.setVisible(!present);
        settleEmptyState.setManaged(!present);
        actionSplitButton.setDisable(!present);
        // The who/owes-what line belongs to a resolved athlete: with none it would either
        // claim a zero balance or truncate into "Athlete: No...", so the empty state below
        // says it instead.
        lblCustomerName.setVisible(present);
        lblCustomerName.setManaged(present);
        lblCustomerBalance.setVisible(present);
        lblCustomerBalance.setManaged(present);
    }

    /**
     * Wires behavior onto the nodes loaded from {@code payment.fxml}: action handlers, the
     * glass drawer's visibility, the compact-layout containers (never part of the markup:
     * they start empty and are filled by {@link #applyBillingLayout()}) and the width-class
     * listener that swaps between the desktop and compact arrangements.
     */
    private void wireView() {
        lookupReceiptBtn.setOnAction(e -> onReceiptLookupClick());
        balanceBtn.setOnAction(e -> onCheckBalanceClick());
        tender20.setOnAction(e -> onTender20());
        tender50.setOnAction(e -> onTender50());
        tender100.setOnAction(e -> onTender100());
        tenderExact.setOnAction(e -> onTenderExact());
        actionSplitButton.setOnAction(e -> onRecord());
        emptyLookupBtn.setOnAction(e -> txtCustomerLookup.requestFocus());
        wireLookupTypeahead();
        applyAthletePresence(false);
        btnShowReceipt.setOnAction(e -> onShowReceiptClick());
        btnVoidPayment.setOnAction(e -> onVoidClick());
        closeBtn.setOnAction(e -> onCloseReceiptClick());

        // The glass chrome mirrors the sheet's visibility so every receiptBottomSheet.setVisible
        // toggle keeps working, and keeps the sheet's size cap.
        receiptGlass.visibleProperty().bind(receiptBottomSheet.visibleProperty());
        receiptGlass.setMaxSize(receiptBottomSheet.getMaxWidth(), receiptBottomSheet.getMaxHeight());

        // Compact counterparts: the SAME nodes are re-parented by applyBillingLayout on the
        // class swap, so these containers start empty.
        workspaceSplit = (SplitPane) workspaceView;

        // Width-class listener (library breakpoints, same pattern as the dashboard's
        // applyDashboardLayout): swaps the top bar, the balance pair and the register/ledger
        // split between the desktop and compact layouts. Deferred with Platform.runLater so
        // the children lists are never mutated re-entrantly mid-layout.
        viewRoot.widthProperty().addListener((obs, oldWidth, width) -> {
            double w = width.doubleValue();
            if (w <= 0) {
                return;
            }
            WindowSizeClass next = WindowSizeClass.forWidth(w);
            if (next == billingWidthClass) {
                return;
            }
            billingWidthClass = next;
            javafx.application.Platform.runLater(this::applyBillingLayout);
        });
    }

    /**
     * Applies the current width class to the top bar, the balance pair and the register/
     * ledger workspace by swapping between two layouts that SHARE the same nodes: desktop
     * widths keep the one-line bar, the side-by-side balance pair and the 44/56 split;
     * compact widths stack the title above its controls, the balance lines above each other
     * and the register above the ledger, because none of the desktop arrangements fit a
     * 600dp window without clipping. Idempotent fills, so repeated swaps are safe.
     */
    private void applyBillingLayout() {
        // Compact treatment covers COMPACT and MEDIUM: the 44/56 split gives the register
        // ~250px at 700dp — the athlete/balance pair abutted and slivered each other
        // ("Athlete: Not Sele…Unpaid Balance: $…"), so both widths stack.
        boolean compact = billingWidthClass != WindowSizeClass.EXPANDED;
        if (compact) {
            topControlsRow.getChildren().setAll(txtSearchReceipt, lookupReceiptBtn);
            HBox.setHgrow(txtSearchReceipt, Priority.ALWAYS);
            topStack.getChildren().setAll(topTitle, topControlsRow);
            topBarBox.getChildren().set(0, topStack);
            balanceStack.getChildren().setAll(lblCustomerName, lblCustomerBalance);
            balanceRow.getChildren().setAll(balanceStack);
            telemetryStack.getChildren().setAll(statRevenueCard, statUnpaidCard);
            ledgerPane.getChildren().set(0, telemetryStack);
            compactWorkspace.getChildren().setAll(registerPane, ledgerPane);
            contentHost.getChildren().set(0, compactWorkspace);
            return;
        }
        topRow.getChildren().setAll(topTitle, topSpacer, txtSearchReceipt, lookupReceiptBtn);
        HBox.setHgrow(topSpacer, Priority.ALWAYS);
        HBox.setHgrow(txtSearchReceipt, Priority.NEVER);
        topBarBox.getChildren().set(0, topRow);
        balanceRow.getChildren().setAll(lblCustomerName, balanceSpacer, lblCustomerBalance);
        ledgerPane.getChildren().set(0, telemetryRow);
        if (workspaceSplit.getItems().isEmpty()) {
            workspaceSplit.getItems().setAll(registerPane, ledgerPane);
            workspaceSplit.setDividerPositions(0.44);
        }
        contentHost.getChildren().set(0, workspaceSplit);
    }


    @Override
    public Parent getRoot() {
        return viewRoot;
    }


    /**
     * Wires the ledger columns once. Every cell reads a field of the typed {@link LedgerRow}, so a
     * value can never slide into its neighbour's column, and the tender type and the money go
     * through the same helpers the receipt uses.
     */
    private void wireLedgerColumns() {
        paymentDataTable.getColumns().addAll(List.of(
                new M3DataTable.Column<LedgerRow>(I18n.tr("payment.column.date"),
                        r -> orEmpty(r.date()), 88),
                new M3DataTable.Column<LedgerRow>(I18n.tr("payment.column.member"),
                        this::memberLabel, 150),
                new M3DataTable.Column<LedgerRow>(I18n.tr("payment.column.method"),
                        r -> methodLabel(r.method()), 120),
                new M3DataTable.Column<LedgerRow>(I18n.tr("payment.column.amount"),
                        r -> money(r.amount()), 96),
                new M3DataTable.Column<LedgerRow>(I18n.tr("payment.column.status"),
                        r -> statusLabel(r.voided()), 72)));
    }

    /** The member's name, or the id-based fallback when their row is gone. */
    private String memberLabel(LedgerRow row) {
        return row.customerName() != null
                ? row.customerName()
                : I18n.tr("payment.customer.fallback", row.customerId());
    }

    /** The tender type in the reader's language; "-" only when the row carries none. */
    private static String methodLabel(PaymentMethod method) {
        if (method == null) {
            return "-";
        }
        return switch (method) {
            case CASH -> I18n.tr("payment.method.cash");
            case TRANSFER -> I18n.tr("payment.method.transfer");
            default -> I18n.tr("payment.method.card");
        };
    }

    /** PAID / VOIDED in the reader's language. */
    private static String statusLabel(boolean voided) {
        return I18n.tr(voided ? "payment.status.voided" : "payment.status.paid");
    }

    /** Money as the screen shows it: the one place the symbol and the grouping are decided. */
    private static String money(BigDecimal value) {
        return String.format(Locale.ROOT, "$%,.2f", value == null ? BigDecimal.ZERO : value);
    }

    /** Money without a symbol, for copy whose i18n key already carries one. */
    private static String amountText(BigDecimal value) {
        return String.format(Locale.ROOT, "%.2f", value == null ? BigDecimal.ZERO : value);
    }

    /**
     * Loads the real payments on a background task: the bootstrap, the DAO queries and the
     * snapshot computation run off the FX thread; the ledger and KPIs land on the FX thread.
     * Shows {@link UiKit#loadingState()} while running and {@link UiKit#errorState()} with
     * retry on failure.
     */
    private void loadPayments() {
        Data.loadAsync(contentHost,
            () -> {
                Data.ensureReady();
                return buildSnapshot();
            },
            snapshot -> {
                // Restore whichever workspace layout the width class currently selects (the
                // compact stack replaces the desktop split below the EXPANDED breakpoint —
                // the same rule applyBillingLayout swaps on, so a refresh at 600-840dp
                // cannot resurrect the squeezed desktop split).
                contentHost.getChildren().set(0, billingWidthClass != WindowSizeClass.EXPANDED
                        ? compactWorkspace : workspaceView);
                applySnapshot(snapshot);
            },
            error -> contentHost.getChildren().setAll(UiKit.errorState(
                    error.getMessage() == null ? error.toString() : error.getMessage(),
                    this::loadPayments)));
    }

    /**
     * Queries the payments, customers, memberships, subscriptions and sessions; computes the
     * ledger rows, today's revenue (voided excluded) and the total rule-6 outstanding across
     * every customer (mirroring the CLI's {@code GymRulesHelper.computeOutstandingBalance}).
     * Runs on the background thread — no JavaFX types touched here.
     */
    private PaymentSnapshot buildSnapshot() throws Exception {
        Data.ensureReady();
        LocalDate today = LocalDate.now();
        List<Payment> payments = new PaymentDao().findAll();
        List<Customer> customers = new CustomerDao().findAll();
        List<Membership> memberships = new MembershipDao().findAll();
        List<TrainerSubscription> subscriptions = new TrainerSubscriptionDao().findAll();
        List<Session> sessions = new SessionDao().findAll();

        Map<Integer, String> customerNames = new HashMap<>();
        for (Customer customer : customers) {
            customerNames.put(customer.getId(), customer.getFullName());
        }

        // Ledger rows, newest first, typed: the payment id is a field of the row, not a cell.
        List<LedgerRow> rows = new ArrayList<>();
        BigDecimal revenueToday = BigDecimal.ZERO;
        for (int i = payments.size() - 1; i >= 0; i--) {
            Payment payment = payments.get(i);
            if (!payment.isVoided() && today.toString().equals(payment.getDate())) {
                revenueToday = revenueToday.add(
                        payment.getAmount() == null ? BigDecimal.ZERO : payment.getAmount());
            }
            rows.add(new LedgerRow(payment.getDate(), payment.getCustomerId(),
                    customerNames.get(payment.getCustomerId()), payment.getMethod(),
                    payment.getAmount(), payment.isVoided(), payment.getId()));
        }

        // Rule 6's total is the sum of the same per-item split the record flow uses, so the KPI
        // and the balance on the register cannot disagree about what a member owes.
        BigDecimal totalOutstanding = BigDecimal.ZERO;
        for (Customer customer : customers) {
            totalOutstanding = totalOutstanding.add(outstandingTotal(customer.getId(), payments,
                    memberships, subscriptions, sessions));
        }

        return new PaymentSnapshot(rows, revenueToday, totalOutstanding);
    }

    /** Sums the non-voided payments linked to one item (rule 12 target types), in BigDecimal. */
    private static BigDecimal sumNonVoidedForItem(List<Payment> payments, String type, int itemId) {
        BigDecimal sum = BigDecimal.ZERO;
        for (Payment payment : payments) {
            if (payment.isVoided()) {
                continue;
            }
            Integer target = switch (type) {
                case "membership" -> payment.getMembershipId();
                case "subscription" -> payment.getSubscriptionId();
                default -> payment.getSessionId();
            };
            if (target != null && target == itemId && payment.getAmount() != null) {
                sum = sum.add(payment.getAmount());
            }
        }
        return sum;
    }

    /** The unpaid rule-6 items of one customer, keyed by the charge-item radio type. */
    private Map<String, List<UnpaidItem>> unpaidItemsFor(int customerId, List<Payment> payments,
                                                         List<Membership> memberships,
                                                         List<TrainerSubscription> subscriptions,
                                                         List<Session> sessions) {
        Map<String, List<UnpaidItem>> unpaid = new HashMap<>();
        unpaid.put("membership", new ArrayList<>());
        unpaid.put("subscription", new ArrayList<>());
        unpaid.put("session", new ArrayList<>());
        for (Membership membership : memberships) {
            if (membership.getCustomerId() != customerId
                    || membership.getStatus() == MembershipStatus.CANCELLED
                    || membership.getPrice() == null) {
                continue;
            }
            BigDecimal outstanding = membership.getPrice()
                    .subtract(sumNonVoidedForItem(payments, "membership", membership.getId()));
            if (outstanding.compareTo(BigDecimal.ZERO) > 0) {
                unpaid.get("membership").add(new UnpaidItem("membership",
                        membership.getId(), outstanding));
            }
        }
        for (TrainerSubscription subscription : subscriptions) {
            if (subscription.getCustomerId() != customerId
                    || subscription.getStatus() == SubscriptionStatus.CANCELLED
                    || subscription.getRatePerPeriod() == null) {
                continue;
            }
            BigDecimal outstanding = subscription.getRatePerPeriod()
                    .subtract(sumNonVoidedForItem(payments, "subscription", subscription.getId()));
            if (outstanding.compareTo(BigDecimal.ZERO) > 0) {
                unpaid.get("subscription").add(new UnpaidItem("subscription",
                        subscription.getId(), outstanding));
            }
        }
        for (Session session : sessions) {
            if (session.getCustomerId() != customerId
                    || (session.getSubscriptionId() != null && session.getSubscriptionId() != 0)
                    || session.getStatus() == SessionStatus.CANCELLED
                    // A REQUESTED session is not sold yet: PaymentDao refuses a payment for one
                    // ("confirm it before taking payment"), so counting it as owed showed a
                    // balance the register could never clear.
                    || session.getStatus() == SessionStatus.REQUESTED
                    || session.getPrice() == null
                    || session.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal outstanding = session.getPrice()
                    .subtract(sumNonVoidedForItem(payments, "session", session.getId()));
            if (outstanding.compareTo(BigDecimal.ZERO) > 0) {
                unpaid.get("session").add(new UnpaidItem("session",
                        session.getId(), outstanding));
            }
        }
        return unpaid;
    }

    /**
     * Rule 6's total for one customer: the sum of the unpaid items {@link #unpaidItemsFor} returns.
     * It is the same arithmetic the CLI's {@code GymRulesHelper.computeOutstandingBalance} does
     * (price minus non-voided payments, per item, voided money never counting), kept in one place
     * here instead of a second copy, and the screen may not call the CLI class (DECISIONS.md 100).
     */
    private BigDecimal outstandingTotal(int customerId, List<Payment> payments,
                                        List<Membership> memberships,
                                        List<TrainerSubscription> subscriptions,
                                        List<Session> sessions) {
        BigDecimal total = BigDecimal.ZERO;
        for (List<UnpaidItem> items : unpaidItemsFor(customerId, payments, memberships,
                subscriptions, sessions).values()) {
            for (UnpaidItem item : items) {
                total = total.add(item.outstanding());
            }
        }
        return total;
    }

    /** Applies a finished snapshot: ledger rows and KPI values, formatted here at the label. */
    private void applySnapshot(PaymentSnapshot snapshot) {
        paymentDataTable.getItems().setAll(snapshot.ledgerRows());
        // A reload replaces every row object, so the previous selection is no longer a row of
        // this table: drop it instead of letting Void act on a target nobody can see.
        selectedPaymentRow = null;
        statRevenueCard.setValue(money(snapshot.revenueToday()));
        statUnpaidCard.setValue(money(snapshot.totalOutstanding()));
    }

    /** Puts the three payment-method chips in one ToggleGroup so exactly one tender type is active. */
    private void keepPaymentMethodsExclusive() {
        methodGroup = new ToggleGroup();
        methodGroup.getToggles().addAll(chipMethodCard, chipMethodCash, chipMethodTransfer);
    }

    /**
     * Rule-5-style customer resolution: the query matches a customer id ("6" or "M-0006"), an
     * Egyptian phone (rule: 11 digits starting 010/011/012/015) or a name fragment. On a hit,
     * the customer's real rule-6 outstanding and unpaid items load on a background task.
     */
    public void onCheckBalanceClick() {
        String query = txtCustomerLookup.getText() == null ? "" : txtCustomerLookup.getText().trim();
        if (query.isEmpty()) {
            txtCustomerLookup.setError(true);
            txtCustomerLookup.setSupportingText(I18n.tr("payment.lookup.helperEmpty"));
            feedback.showStatus(I18n.tr("payment.status.enterCustomer"));
            return;
        }
        txtCustomerLookup.setError(false);
        txtCustomerLookup.setSupportingText("");
        String normalized = query;
        Data.submit(
                () -> {
                    Data.ensureReady();
                    List<Customer> customers = new CustomerDao().findAll();
                    Customer hit = null;
                    if (normalized.matches("(?i)M-?\\d{1,6}")) {
                        int id = Integer.parseInt(normalized.replaceAll("(?i)M-?", ""));
                        for (Customer customer : customers) {
                            if (customer.getId() == id) {
                                hit = customer;
                            }
                        }
                    } else if (PhoneUtil.isValid(normalized)) {
                        for (Customer customer : customers) {
                            if (normalized.equals(customer.getPhone())) {
                                hit = customer;
                            }
                        }
                    } else {
                        for (Customer customer : customers) {
                            if (customer.getFullName() != null && customer.getFullName()
                                    .toLowerCase(Locale.ROOT)
                                    .contains(normalized.toLowerCase(Locale.ROOT))) {
                                hit = customer;
                            }
                        }
                    }
                    if (hit == null) {
                        return new LookupResult(null, BigDecimal.ZERO, Map.of());
                    }
                    List<Payment> payments = new PaymentDao().findAll();
                    List<Membership> memberships = new MembershipDao().findAll();
                    List<TrainerSubscription> subscriptions = new TrainerSubscriptionDao().findAll();
                    List<Session> sessions = new SessionDao().findAll();
                    BigDecimal outstanding = outstandingTotal(hit.getId(), payments,
                            memberships, subscriptions, sessions);
                    Map<String, List<UnpaidItem>> unpaid =
                            unpaidItemsFor(hit.getId(), payments, memberships, subscriptions, sessions);
                    return new LookupResult(hit, outstanding, unpaid);
                },
                result -> {
                    Customer hit = result.customer();
                    BigDecimal outstanding = result.outstanding();
                    Map<String, List<UnpaidItem>> unpaid = result.unpaid();
                    if (hit == null) {
                        resolvedCustomer = null;
                        unpaidByType.clear();
                        lblCustomerName.setText(I18n.tr("payment.customer.notFound", query));
                        lblCustomerBalance.setText(I18n.tr("payment.balance.noAthlete"));
                        applyAthletePresence(false);
                        feedback.showStatus(I18n.tr("payment.status.noCustomer", query));
                        return;
                    }
                    resolvedCustomer = hit;
                    unpaidByType.clear();
                    unpaidByType.putAll(unpaid);
                    lblCustomerName.setText(I18n.tr("payment.customer.found", hit.getFullName(),
                            String.format("%04d", hit.getId())));
                    lblCustomerBalance.setText(I18n.tr("payment.balance.rule6",
                            amountText(outstanding)));
                    applyAthletePresence(true);
                    feedback.showStatus(I18n.tr("payment.status.balance", hit.getFullName(),
                            amountText(outstanding)));
                },
                error -> feedback.showStatus(I18n.tr("payment.status.lookupFailed",
                        error.getMessage())));
    }

    /**
     * Makes the lookup field a typeahead: every keystroke filters the customer directory by name,
     * by member id or by phone number, and the matches open as a list anchored under the field.
     * Picking one fills the field with that member's id and runs the same balance lookup the
     * button runs, so nothing downstream changes.
     */
    private void wireLookupTypeahead() {
        txtCustomerLookup.getInput().textProperty().addListener((obs, oldText, newText) -> {
            if (!pickingSuggestion) {
                updateLookupSuggestions(newText);
            }
        });
        // Enter in the field means what the button means, with the list out of the way.
        txtCustomerLookup.getInput().setOnAction(e -> {
            hideLookupSuggestions();
            onCheckBalanceClick();
        });
    }

    /** Rebuilds the suggestion list for the text in the lookup field, and shows or hides it. */
    private void updateLookupSuggestions(String rawQuery) {
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty()) {
            hideLookupSuggestions();
            return;
        }
        ensureDirectoryLoaded();
        List<Customer> matches = matchDirectory(query);
        if (matches.isEmpty()) {
            hideLookupSuggestions();
            return;
        }
        if (lookupSuggestions == null) {
            lookupSuggestions = new VBox();
            lookupSuggestions.getStyleClass().add("m3-search-panel");
        }
        List<Node> rows = new ArrayList<>();
        for (Customer customer : matches) {
            rows.add(lookupSuggestionRow(customer));
        }
        lookupSuggestions.getChildren().setAll(rows);
        showLookupSuggestions();
    }

    /**
     * The three shapes the lookup itself resolves: a member id ("6" or "M-0006"), a phone number,
     * or a name fragment. A query of digits filters the id and the phone at once, so a half-typed
     * number and a half-typed id both narrow as the user types.
     */
    private List<Customer> matchDirectory(String query) {
        String lowered = query.toLowerCase(Locale.ROOT);
        String digits = lowered.replaceAll("[^0-9]", "");
        boolean idOrPhone = !digits.isEmpty() && lowered.matches("(?i)m?-?[0-9][0-9-]*");
        List<Customer> matches = new ArrayList<>();
        for (Customer customer : customerDirectory) {
            String name = customer.getFullName() == null ? "" : customer.getFullName();
            String phone = customer.getPhone() == null ? "" : customer.getPhone();
            boolean hit = idOrPhone
                    ? String.valueOf(customer.getId()).contains(digits) || phone.contains(digits)
                    : name.toLowerCase(Locale.ROOT).contains(lowered);
            if (hit) {
                matches.add(customer);
            }
        }
        matches.sort(Comparator.comparingInt(Customer::getId));
        if (matches.size() > LOOKUP_SUGGESTION_LIMIT) {
            return new ArrayList<>(matches.subList(0, LOOKUP_SUGGESTION_LIMIT));
        }
        return matches;
    }

    /**
     * One suggestion row: the member's name over their id and phone. The name and the id are
     * separate nodes, so an Arabic name keeps its own direction and cannot reorder the id.
     */
    private Node lookupSuggestionRow(Customer customer) {
        String phone = customer.getPhone() == null ? "" : customer.getPhone();
        String supporting = String.format("M-%04d", customer.getId())
                + (phone.isBlank() ? "" : "   " + phone);
        M3ListItem row = new M3ListItem(customer.getFullName(), supporting, M3ListItem.TWO_LINES);
        row.setLeading(M3Icon.symbol("person"));
        row.setOnMouseClicked(e -> pickLookupSuggestion(customer));
        return row;
    }

    /** Fills the field with the picked member's id and resolves them, the way the button does. */
    private void pickLookupSuggestion(Customer customer) {
        hideLookupSuggestions();
        pickingSuggestion = true;
        try {
            txtCustomerLookup.setText(String.format("M-%04d", customer.getId()));
        } finally {
            pickingSuggestion = false;
        }
        onCheckBalanceClick();
    }

    /** Anchors the suggestion list under the field, or leaves the open one to refresh its rows. */
    private void showLookupSuggestions() {
        if (lookupSuggestions == null || lookupSuggestions.getScene() != null) {
            return;
        }
        if (txtCustomerLookup.getScene() == null
                || txtCustomerLookup.getScene().getWindow() == null) {
            return; // nothing to anchor a panel to (headless preview)
        }
        feedback.getLayer().showAnchored(txtCustomerLookup, lookupSuggestions, null);
        // The anchored panel takes the focus; typing has to keep working while it is open.
        txtCustomerLookup.getInput().requestFocus();
    }

    /** Closes the suggestion list. */
    private void hideLookupSuggestions() {
        if (lookupSuggestions != null && lookupSuggestions.getScene() != null) {
            feedback.getLayer().hideAnchored();
        }
    }

    /** Loads the customer directory once, so the typeahead can filter it on every keystroke. */
    private void ensureDirectoryLoaded() {
        if (directoryRequested) {
            return;
        }
        directoryRequested = true;
        Data.submit(
                () -> {
                    Data.ensureReady();
                    return new CustomerDao().findAll();
                },
                loaded -> {
                    customerDirectory.clear();
                    customerDirectory.addAll(loaded);
                    updateLookupSuggestions(txtCustomerLookup.getText());
                },
                error -> {
                    // The lookup button still resolves a query on its own: a directory that will
                    // not load costs the typeahead, not the lookup.
                    directoryRequested = false;
                });
    }

    /**
     * Capture seam: fills the lookup field the way typing does, with the directory already loaded,
     * so a still can show the suggestion list. Not part of the page's behaviour.
     */
    public void showLookupSuggestionsForCapture(String query) {
        try {
            Data.ensureReady();
            customerDirectory.clear();
            customerDirectory.addAll(new CustomerDao().findAll());
            directoryRequested = true;
        } catch (DatabaseException | ValidationException | RuntimeException ex) {
            // A capture still fills the field; without a directory there is simply no list.
        }
        txtCustomerLookup.setText(query == null ? "" : query);
    }

    /**
     * Rule-12 record: the resolved customer's oldest unpaid item of the selected type is the
     * payment's single link (exactly one of membershipId/subscriptionId/sessionId), the amount
     * defaults to that item's outstanding, and the DAO surfaces any rule-12 customer-match
     * refusal verbatim.
     */
    public void onRecord() {
        if (resolvedCustomer == null) {
            feedback.showStatus(I18n.tr("payment.status.needLookup"));
            return;
        }
        BigDecimal amount = parseAmount(txtPaymentAmount.getText());
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            txtPaymentAmount.setError(true);
            txtPaymentAmount.setSupportingText(I18n.tr("payment.amount.helperError"));
            feedback.showStatus(I18n.tr("payment.status.fixAmount"));
            return;
        }
        txtPaymentAmount.setError(false);
        txtPaymentAmount.setSupportingText("");

        String type = selectedChargeItem();
        List<UnpaidItem> candidates = unpaidByType.getOrDefault(type, List.of());
        if (candidates.isEmpty()) {
            feedback.showStatus(I18n.tr("payment.status.noUnpaid", chargeTypeLabel(type),
                    resolvedCustomer.getFullName()));
            return;
        }
        UnpaidItem item = candidates.get(0); // oldest unpaid item of the selected type
        PaymentMethod method = selectedMethod();

        Data.submit(
                () -> recordWithFreshReceipt(receiptNo -> switch (type) {
                    case "membership" -> Payment.forMembership(resolvedCustomer.getId(),
                            item.itemId(), amount, method, LocalDate.now().toString(), receiptNo);
                    case "subscription" -> Payment.forSubscription(resolvedCustomer.getId(),
                            item.itemId(), amount, method, LocalDate.now().toString(), receiptNo);
                    default -> Payment.forSession(resolvedCustomer.getId(),
                            item.itemId(), amount, method, LocalDate.now().toString(), receiptNo);
                }),
                recorded -> {
                    feedback.showStatus(I18n.tr("payment.status.recorded",
                            chargeTypeLabel(type), amountText(amount),
                            method, resolvedCustomer.getFullName(), recorded.getReceiptNo()));
                    txtPaymentAmount.setText("");
                    resolvedCustomer = null;
                    unpaidByType.clear();
                    lblCustomerName.setText(I18n.tr("payment.customer.notSelected"));
                    lblCustomerBalance.setText(I18n.tr("payment.balance.noAthlete"));
                    applyAthletePresence(false);
                    loadPayments();
                },
                error -> feedback.showStatus(I18n.tr("payment.status.recordFailed", error.getMessage())));
    }

    /**
     * Inserts a payment whose receipt number this screen allocates. {@code payments.receipt_no} is
     * {@code TEXT UNIQUE NOT NULL}, so the schema is what actually forbids a duplicate: when a
     * concurrent insert takes the number this loop picked, the DAO reports a duplicate receipt and
     * the loop allocates again instead of failing the cashier's record. Bounded at
     * {@link #RECEIPT_ATTEMPTS} tries, after which the last refusal is the answer.
     */
    private Payment recordWithFreshReceipt(ReceiptedPayment draft)
            throws DatabaseException, ValidationException {
        ValidationException lastDuplicate = null;
        for (int attempt = 1; attempt <= RECEIPT_ATTEMPTS; attempt++) {
            Payment payment = draft.withReceipt(nextReceiptNumber(new PaymentDao().findAll()));
            try {
                return new PaymentDao().insert(payment);
            } catch (ValidationException refusal) {
                if (!isDuplicateReceipt(refusal)) {
                    throw refusal;
                }
                lastDuplicate = refusal;
            }
        }
        throw lastDuplicate == null
                ? new ValidationException("Could not allocate a receipt number")
                : lastDuplicate;
    }

    /** True when the DAO refused the row because its receipt number was already taken. */
    private static boolean isDuplicateReceipt(ValidationException refusal) {
        String message = refusal.getMessage();
        return message != null && message.startsWith("Duplicate receipt number");
    }

    /** Issues the next unique receipt number from the existing rows (REC-####). */
    private static String nextReceiptNumber(List<Payment> payments) {
        int max = 1000;
        for (Payment payment : payments) {
            String receipt = payment.getReceiptNo() == null ? "" : payment.getReceiptNo().trim();
            if (receipt.matches("REC-\\d+")) {
                max = Math.max(max, Integer.parseInt(receipt.substring(4)));
            }
        }
        return "REC-" + (max + 1);
    }

    /**
     * Rule-19 void: two-step confirm with a reason field, then the void fields are written on
     * the row (previous amount, reason, date — no hard delete) and a same-item replacement
     * payment is offered so receipts reconcile.
     */
    public void onVoidClick() {
        LedgerRow row = voidTargetRow();
        if (row == null) {
            feedback.showStatus(I18n.tr("payment.status.selectRow"));
            return;
        }
        int paymentId = row.paymentId();
        TextField reasonField = new TextField();
        reasonField.setPromptText(I18n.tr("payment.void.prompt"));
        M3Button cancel = M3Button.text(I18n.tr("payment.void.cancel"));
        M3Button voidButton = M3Button.text(I18n.tr("payment.action.voidPayment"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("payment.void.title"),
                new VBox(10,
                        new Label(I18n.tr("payment.void.body", memberLabel(row),
                                methodLabel(row.method()), amountText(row.amount()))),
                        reasonField),
                cancel, voidButton);
        dialog.setDefaultAction(voidButton::activate);
        cancel.setOnAction(e -> dialog.hide());
        voidButton.setOnAction(e -> {
            String reason = reasonField.getText() == null ? "" : reasonField.getText().trim();
            if (reason.isEmpty()) {
                reasonField.setStyle("-fx-border-color: -md-sys-color-error;");
                return;
            }
            dialog.hide();
            Data.submit(
                    () -> {
                        Payment current = new PaymentDao().findById(paymentId);
                        if (current == null) {
                            throw new ValidationException(
                                    I18n.tr("payment.error.gone"));
                        }
                        if (current.isVoided()) {
                            throw new ValidationException(
                                    I18n.tr("payment.error.alreadyVoided", paymentId));
                        }
                        current.setPreviousAmount(current.getAmount());
                        current.setVoided(true);
                        current.setVoidReason(reason);
                        current.setVoidedDate(LocalDate.now().toString());
                        new PaymentDao().update(current);
                        return current;
                    },
                    voided -> {
                        feedback.showStatus(I18n.tr("payment.status.voided",
                                voided.getReceiptNo(), amountText(voided.getPreviousAmount())));
                        // A void re-opens whatever the payment covered, so the unpaid items the
                        // register holds for the resolved athlete are stale now. Drop them rather
                        // than letting Record charge against a list that no longer matches the DB.
                        resolvedCustomer = null;
                        unpaidByType.clear();
                        lblCustomerName.setText(I18n.tr("payment.customer.notSelected"));
                        lblCustomerBalance.setText(I18n.tr("payment.balance.noAthlete"));
                        applyAthletePresence(false);
                        offerReplacementPayment(voided);
                        loadPayments();
                    },
                    error -> feedback.showStatus(I18n.tr("payment.status.voidFailed", error.getMessage())));
        });
        feedback.showDialog(dialog);
    }

    /**
     * Rule 19: after a void, offers the same-item replacement payment so receipts reconcile;
     * the replacement links to the very same membership/subscription/session id.
     */
    private void offerReplacementPayment(Payment voided) {
        if (voided.getPreviousAmount() == null
                || voided.getPreviousAmount().signum() <= 0) {
            return;
        }
        M3Button later = M3Button.text(I18n.tr("payment.dialog.notNow"));
        M3Button replace = M3Button.text(I18n.tr("payment.dialog.replace"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("payment.dialog.replaceTitle"),
                new Label(I18n.tr("payment.dialog.replaceBody",
                        amountText(voided.getPreviousAmount()))),
                later, replace);
        dialog.setDefaultAction(replace::activate);
        later.setOnAction(e -> dialog.hide());
        replace.setOnAction(e -> {
            dialog.hide();
            Data.submit(
                    () -> recordWithFreshReceipt(receiptNo -> new Payment(0, voided.getCustomerId(),
                            voided.getMembershipId(), voided.getSubscriptionId(),
                            voided.getSessionId(), voided.getPreviousAmount(),
                            voided.getMethod(), LocalDate.now().toString(), receiptNo, false)),
                    replacement -> {
                        feedback.showStatus(I18n.tr("payment.status.replaced",
                                replacement.getReceiptNo()));
                        loadPayments();
                    },
                    error -> feedback.showStatus(I18n.tr("payment.status.replaceFailed",
                            error.getMessage())));
        });
        feedback.showDialog(dialog);
    }

    /**
     * Receipt lookup through {@code PaymentDao.findByReceiptNo}: opens the receipt sheet with
     * the real, itemized row; unknown numbers say so instead of failing silently.
     */
    public void onReceiptLookupClick() {
        String query = txtSearchReceipt.getText() == null ? "" : txtSearchReceipt.getText().trim();
        if (query.isEmpty()) {
            feedback.showStatus(I18n.tr("payment.status.enterReceipt"));
            return;
        }
        Data.submit(
                () -> {
                    Data.ensureReady();
                    return new PaymentDao().findByReceiptNo(query.toUpperCase(Locale.ROOT));
                },
                payment -> {
                    if (payment == null) {
                        feedback.showStatus(I18n.tr("payment.status.noReceipt", query));
                        return;
                    }
                    showReceipt(payment);
                    feedback.showStatus(I18n.tr("payment.status.receiptOpened", payment.getReceiptNo()));
                },
                error -> feedback.showStatus(I18n.tr("payment.status.receiptFailed",
                        error.getMessage())));
    }

    public void onShowReceiptClick() {
        if (selectedPaymentRow == null) {
            feedback.showStatus(I18n.tr("payment.status.selectRowOrReceipt"));
            return;
        }
        int paymentId = selectedPaymentRow.paymentId();
        Data.submit(
                () -> new PaymentDao().findById(paymentId),
                payment -> {
                    if (payment == null) {
                        notice(I18n.tr("payment.status.paymentGone"));
                        return;
                    }
                    showReceipt(payment);
                },
                error -> notice(I18n.tr("payment.status.receiptLoadFailed", error.getMessage())));
    }

    /** Renders the real, itemized payment row into the receipt sheet. */
    private void showReceipt(Payment payment) {
        lblReceiptDetails.setText(receiptText(payment));
        receiptBottomSheet.setVisible(true);
    }

    public void onCloseReceiptClick() {
        receiptBottomSheet.setVisible(false);
    }

    public void onTender20() {
        txtPaymentAmount.setText("20.00");
    }

    public void onTender50() {
        txtPaymentAmount.setText("50.00");
    }

    public void onTender100() {
        txtPaymentAmount.setText("100.00");
    }

    /** Loads the exact outstanding amount of the currently selected charge item type. */
    public void onTenderExact() {
        if (resolvedCustomer == null) {
            feedback.showStatus(I18n.tr("payment.status.needLookupExact"));
            return;
        }
        String type = selectedChargeItem();
        List<UnpaidItem> candidates = unpaidByType.getOrDefault(type, List.of());
        if (candidates.isEmpty()) {
            // Nothing owed of this type: filling 0.00 and reporting success invited a record
            // the DAO then refused.
            txtPaymentAmount.setError(true);
            feedback.showStatus(I18n.tr("payment.status.noUnpaid", chargeTypeLabel(type),
                    resolvedCustomer.getFullName()));
            return;
        }
        txtPaymentAmount.setText(amountText(candidates.get(0).outstanding()));
        txtPaymentAmount.setError(false);
        feedback.showStatus(I18n.tr("payment.status.exactLoaded", chargeTypeLabel(type)));
    }

    /** Voids the payment with this id (ledger lookup), when it is on the table and still voidable. */
    public void onVoid(int paymentId) {
        for (LedgerRow row : paymentDataTable.getItems()) {
            if (row.paymentId() == paymentId && !row.voided()) {
                selectedPaymentRow = row;
                onVoidClick();
                return;
            }
        }
        feedback.showStatus(I18n.tr("payment.status.noVoidable", paymentId));
    }

    /**
     * Renders the real, itemized payment into the receipt sheet text (a thermal-copy preview:
     * receipt number, date, member, method, linked item, amount, status and void fields).
     */
    private String receiptText(Payment payment) {
        String method = methodLabel(payment.getMethod());
        String status = payment.isVoided()
                ? I18n.tr("payment.receipt.statusVoided") : I18n.tr("payment.receipt.statusPaid");
        String linked = payment.getMembershipId() != null
                ? I18n.tr("payment.link.membership", payment.getMembershipId())
                : payment.getSubscriptionId() != null
                        ? I18n.tr("payment.link.subscription", payment.getSubscriptionId())
                        : payment.getSessionId() != null
                                ? I18n.tr("payment.link.session", payment.getSessionId())
                                : I18n.tr("payment.link.nothing");
        StringBuilder receipt = new StringBuilder()
                .append(I18n.tr("payment.receipt.line1", orEmpty(payment.getReceiptNo()))).append('\n')
                .append(I18n.tr("payment.receipt.date", orEmpty(payment.getDate()))).append('\n')
                .append(I18n.tr("payment.receipt.customer", payment.getCustomerId())).append('\n')
                .append(I18n.tr("payment.receipt.method", method)).append('\n')
                .append(I18n.tr("payment.receipt.amount", amountText(payment.getAmount())))
                .append('\n')
                .append(I18n.tr("payment.receipt.status", status)).append('\n');
        if (payment.getVoidReason() != null) {
            receipt.append(I18n.tr("payment.receipt.voidReason", payment.getVoidReason())).append('\n');
        }
        if (payment.getVoidedDate() != null) {
            receipt.append(I18n.tr("payment.receipt.voidedOn", payment.getVoidedDate())).append('\n');
        }
        return receipt.append(I18n.tr("payment.receipt.linked", linked)).toString();
    }

    /** A headless-safe status message answer (the feedback layer attaches once a scene exists). */
    private void notice(String message) {
        feedback.showStatus(message);
    }

    /**
     * The Void target is the row the cashier activated, and nothing else. The old fallback
     * picked the newest voidable row, so pressing Void without a selection reversed a payment
     * nobody had pointed at.
     */
    private LedgerRow voidTargetRow() {
        if (selectedPaymentRow == null || selectedPaymentRow.voided()) {
            return null;
        }
        return paymentDataTable.getItems().contains(selectedPaymentRow) ? selectedPaymentRow : null;
    }

    private void selectPaymentRow(LedgerRow row) {
        selectedPaymentRow = row;
    }

    /** Tender chip selection mapped to the PaymentMethod vocabulary; Card is the default. */
    private PaymentMethod selectedMethod() {
        if (methodGroup != null) {
            Toggle selected = methodGroup.getSelectedToggle();
            if (selected == chipMethodCash) {
                return PaymentMethod.CASH;
            }
            if (selected == chipMethodTransfer) {
                return PaymentMethod.TRANSFER;
            }
        }
        return PaymentMethod.CARD;
    }

    /** Charge radio selection mapped to the rule-12 item type key. */
    private String selectedChargeItem() {
        if (rbSubscription.isSelected()) {
            return "subscription";
        }
        if (rbSession.isSelected()) {
            return "session";
        }
        return "membership";
    }

    /** User-facing label of a rule-12 charge item type (feedback copy). */
    private static String chargeTypeLabel(String type) {
        return switch (type) {
            case "subscription" -> I18n.tr("payment.type.subscription");
            case "session" -> I18n.tr("payment.type.session");
            default -> I18n.tr("payment.type.membership");
        };
    }

    /** A null-safe display string. */
    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    /** Tolerant amount parsing ("45.00" -> 45.00; anything else -> -1, which no check accepts). */
    private static BigDecimal parseAmount(String raw) {
        try {
            return new BigDecimal(raw == null ? "" : raw.trim());
        } catch (NumberFormatException e) {
            return BigDecimal.valueOf(-1);
        }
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
                // Deferred so a screen swap that is mid-mutation of the pane hosting this screen
                // never re-enters a JavaFX children list from inside this listener.
                Platform.runLater(() -> oldRoot.getChildren().remove(feedback));
            }
        });
    }
}
