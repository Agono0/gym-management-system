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
import com.gym.ui.CustomerTypeahead;
import com.gym.ui.Data;
import com.gym.settings.SettingsService;
import com.gym.ui.I18n;
import com.gym.ui.Money;
import com.gym.ui.UiKit;
import com.gym.util.PhoneUtil;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.button.M3SplitButton;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.data.M3DataTable;
import io.m3fx.controls.data.M3StatCard;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.glass.M3GlassPane;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.sheet.M3BottomSheet;
import io.m3fx.controls.textfield.M3TextField;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.beans.value.ObservableValue;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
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
    @FXML private Label lblCustomerMeta;
    @FXML private Label lblCustomerName;
    @FXML private Label lblCustomerBalance;
    @FXML private M3Chip chgMembership;
    @FXML private M3Chip chgSubscription;
    @FXML private M3Chip chgSession;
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
    /** Exclusive single-selection group behind the three charge-item chips. */
    private ToggleGroup chargeGroup;

    /** Content host around the workspace: swaps loading/error states around DAO loads. */
    @FXML private StackPane contentHost;
    /** The page's scroll area: its viewport height is the budget the form card may use. */
    @FXML private ScrollPane workspaceScroll;
    /** The form card's scrolling body; the money row and Record action sit below it. */
    @FXML private ScrollPane registerBodyScroll;
    /** The pinned money row (amount, quick tender) and Record action: always on screen. */
    @FXML private VBox actionDock;

    // ---- Responsive layout (width-class reflow, shared nodes — see applyBillingLayout) ----
    /** Desktop top row: title, spacer, receipt search and the lookup action share one line. */
    @FXML private HBox topRow;
    /** Compact counterpart of the top row: the SAME nodes stacked (title above controls). */
    @FXML private VBox topStack;
    /** The receipt search/lookup controls row of the compact top stack. */
    @FXML private HBox topControlsRow;
    /** The wrapping screen title, shared by both top-bar layouts. */
    @FXML private Label topTitle;
    /** The gym's own name above the title, from the admin's settings. */
    @FXML private Label lblGymName;
    /** The desktop top row's grow spacer (moved back in on the expanded swap). */
    @FXML private Region topSpacer;
    /** The header band whose first child is the desktop row or the compact stack. */
    @FXML private VBox headerBand;
    /** The receipt lookup action, shared by both top-bar layouts. */
    @FXML private M3Button lookupReceiptBtn;
    /** The settle form's card: left of the ledger at desktop widths, first when stacked. */
    @FXML private M3Card registerCard;
    /** The settle sections (item, method, amount): shown only with an athlete resolved. */
    @FXML private VBox formSections;
    /** The athlete card: the name above the balance, on screen in both states. */
    @FXML private VBox balanceCard;
    @FXML private VBox settleEmptyState;
    @FXML private M3Button emptyLookupBtn;
    /** The ledger card: KPIs, table and the receipt/void actions, right of the register. */
    @FXML private M3Card ledgerCard;
    /** The two cards side by side at desktop widths. */
    @FXML private HBox workspaceRow;
    /** The scrolling column that holds the row, or the stacked cards at compact widths. */
    @FXML private VBox workspaceColumn;
    /** Compact counterpart of the workspace: the SAME cards stacked full-width. Starts EMPTY. */
    @FXML private VBox compactWorkspace;
    /** Current window width class driving the top-bar and telemetry swaps. */
    private WindowSizeClass billingWidthClass = WindowSizeClass.EXPANDED;
    /** Whether the page is currently too narrow for the two cards to sit side by side. */
    private boolean twoCardRowTooNarrow;

    /** The customer resolved by the last balance lookup, or null. */
    private Customer resolvedCustomer;
    /** The resolved customer's unpaid items by type (rule 6), refreshed with every lookup. */
    private final Map<String, List<UnpaidItem>> unpaidByType = new HashMap<>();

    /** The lookup field's typeahead: name, member id or phone, shared with the other pages. */
    private CustomerTypeahead customerTypeahead;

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
                                Map<String, List<UnpaidItem>> unpaid, boolean ambiguous) {
    }

    /** How many times a record retries when another insert takes the receipt number first. */
    private static final int RECEIPT_ATTEMPTS = 3;

    /** The settle form's card width at desktop widths; the ledger card takes the rest. */
    private static final double REGISTER_CARD_WIDTH = 500;
    /** Never squeeze the form card below its pinned action plus one field row. */
    private static final double REGISTER_CARD_MIN_HEIGHT = 260;

    /** Below this page width the two cards stack instead of squeezing the ledger's columns. */
    private static final double TWO_CARD_MIN_WIDTH = 1230;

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
        keepChargeItemsExclusive();
        lblGymName.setText(SettingsService.get().gymName());

        wireLedgerColumns();
        installFeedbackLayer(viewRoot);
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
        formSections.setVisible(present);
        formSections.setManaged(present);
        actionDock.setVisible(present);
        actionDock.setManaged(present);
        // With no athlete there is no form to scroll: the empty state stands on its own, so the
        // body is out of the layout entirely instead of leaving a scroll edge to cut its button.
        registerBodyScroll.setVisible(present);
        registerBodyScroll.setManaged(present);
        settleEmptyState.setVisible(!present);
        settleEmptyState.setManaged(!present);
        actionSplitButton.setDisable(!present
                || !com.gym.security.Permissions.allows(com.gym.model.Permission.PAYMENT_WRITE));
    }

    /**
     * Shows the resolved athlete in the athlete card: their name and member id on one wrapping
     * line, their rule-6 balance under it. With nobody resolved the card says so and the balance
     * is a dash, so the two lines never abut or truncate into each other.
     *
     * @param customer    the resolved athlete, or null
     * @param outstanding their rule-6 balance, or null
     */
    private void showAthlete(Customer customer, BigDecimal outstanding) {
        if (customer == null) {
            // The empty state below already says nobody is selected: the card only keeps its
            // balance caption instead of repeating the same sentence twice on one screen.
            lblCustomerMeta.setText("");
            lblCustomerName.setText("");
            lblCustomerName.setVisible(false);
            lblCustomerName.setManaged(false);
            lblCustomerBalance.setText("-");
            return;
        }
        lblCustomerName.setVisible(true);
        lblCustomerName.setManaged(true);
        // The member id is its own caption: inside one line with an Arabic name, the Latin id and
        // its parentheses land on the wrong side of the sentence.
        lblCustomerMeta.setText(I18n.tr("register.athlete.meta", String.format("%04d", customer.getId())));
        lblCustomerName.setText(customer.getFullName());
        lblCustomerBalance.setText(money(outstanding));
    }

    /**
     * Wires behavior onto the nodes loaded from {@code payment.fxml}: action handlers, the
     * glass drawer's visibility, the compact-layout containers (never part of the markup:
     * they start empty and are filled by {@link #applyBillingLayout()}) and the width-class
     * listener that swaps between the desktop and compact arrangements.
     */
    private void wireView() {
        lookupReceiptBtn.setOnAction(e -> onReceiptLookupClick());
        // Enter in the receipt box means what the button means; without it the keystroke fell
        // through to whatever field held focus.
        txtSearchReceipt.getInput().setOnAction(e -> onReceiptLookupClick());
        // A corrected number clears the refusal: the sentence names the value that was refused, and
        // M3TextField keeps its error state across edits, so without this the operator who fixes the
        // typo keeps a red field and "no receipt matches" for a number that is no longer typed.
        txtSearchReceipt.textProperty().addListener((obs, oldText, newText) -> {
            if (txtSearchReceipt.isError()) {
                txtSearchReceipt.setError(false);
                txtSearchReceipt.setSupportingText("");
            }
        });
        balanceBtn.setOnAction(e -> onCheckBalanceClick());
        // The tender pad's labels carry the currency, which lives in Money: the bundle holds the
        // amount and the marker comes from the one place it is decided.
        tender20.setText(I18n.tr("payment.tender.20", Money.currency()));
        tender50.setText(I18n.tr("payment.tender.50", Money.currency()));
        tender100.setText(I18n.tr("payment.tender.100", Money.currency()));
        tender20.setOnAction(e -> onTender20());
        tender50.setOnAction(e -> onTender50());
        tender100.setOnAction(e -> onTender100());
        tenderExact.setOnAction(e -> onTenderExact());
        actionSplitButton.setOnAction(e -> onRecord());
        // Recording a payment is a staff write; the DAO refuses it anyway, this is the courtesy.
        com.gym.ui.PermissionGate.apply(txtPaymentAmount, com.gym.model.Permission.PAYMENT_WRITE);
        emptyLookupBtn.setOnAction(e -> {
            txtCustomerLookup.requestFocus();
            customerTypeahead.openDirectory();
        });
        // The same typeahead the attendance gateway uses: typing filters the directory by name,
        // member id or phone and the matches open under the field. Picking one fills the field with
        // the member id and runs the balance lookup the button runs, so nothing downstream changes.
        customerTypeahead = CustomerTypeahead.install(txtCustomerLookup,
                customer -> String.format("M-%04d", customer.getId()),
                picked -> onCheckBalanceClick());
        // Enter in the field means what the button means, with the list out of the way.
        txtCustomerLookup.getInput().setOnAction(e -> {
            customerTypeahead.hide();
            onCheckBalanceClick();
        });
        // A second attempt replaces the first instead of typing into it: the field kept its text
        // between attempts, so the member id and the phone number concatenated into one query.
        txtCustomerLookup.getInput().focusedProperty().addListener((obs, was, focused) -> {
            if (focused) {
                txtCustomerLookup.getInput().selectAll();
            }
        });
        showAthlete(null, null);
        applyAthletePresence(false);
        btnShowReceipt.setOnAction(e -> onShowReceiptClick());
        btnVoidPayment.setOnAction(e -> onVoidClick());
        // Rule 19 keeps a voided payment as history; voiding one is a manager's call.
        com.gym.ui.PermissionGate.apply(btnVoidPayment, com.gym.model.Permission.PAYMENT_VOID);
        closeBtn.setOnAction(e -> onCloseReceiptClick());

        // The glass chrome mirrors the sheet's visibility so every receiptBottomSheet.setVisible
        // toggle keeps working, and keeps the sheet's size cap.
        // A message must never sit on the pinned dock: the fallback strip keeps the dock's own
        // height plus its gap under it, so RECORD PAYMENT and its dropdown stay reachable while a
        // status is up. With no athlete the dock is gone and the strip goes back to the edge.
        Runnable keepStatusClearOfDock = () -> feedback.setStatusBottomMargin(
                actionDock.isVisible() && actionDock.getHeight() > 0
                        ? actionDock.getHeight() + 32
                        : 32);
        actionDock.heightProperty().addListener((obs, oldHeight, height) -> keepStatusClearOfDock.run());
        actionDock.visibleProperty().addListener((obs, was, now) -> keepStatusClearOfDock.run());
        keepStatusClearOfDock.run();

        receiptGlass.visibleProperty().bind(receiptBottomSheet.visibleProperty());
        receiptGlass.setMaxSize(receiptBottomSheet.getMaxWidth(), receiptBottomSheet.getMaxHeight());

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
            boolean classChanged = next != billingWidthClass;
            boolean cardRowChanged = (w < TWO_CARD_MIN_WIDTH) != twoCardRowTooNarrow;
            if (!classChanged && !cardRowChanged) {
                return;
            }
            billingWidthClass = next;
            twoCardRowTooNarrow = w < TWO_CARD_MIN_WIDTH;
            javafx.application.Platform.runLater(this::applyBillingLayout);
        });

        // The form card is capped by the viewport, so its pinned Record Payment row is on screen
        // at every window height: on a short window the fields scroll inside the card instead of
        // pushing the one control the page exists for below the fold.
        workspaceScroll.viewportBoundsProperty().addListener((obs, oldBounds, bounds) -> {
            double viewportHeight = bounds.getHeight();
            registerCard.setMaxHeight(viewportHeight > 0
                    ? Math.max(REGISTER_CARD_MIN_HEIGHT, viewportHeight - 8)
                    : Double.MAX_VALUE);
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
        // Compact treatment covers COMPACT and MEDIUM: two cards side by side below 840dp leaves
        // the settle form narrower than its own chip rows, so both widths stack the cards.
        // Two cards side by side need ~1040dp before the ledger's amount column starts wrapping
        // and the settle form loses its chip rows, so this page stacks earlier than the library's
        // 840dp EXPANDED breakpoint. The class still decides the top bar and the telemetry pair.
        boolean compact = billingWidthClass != WindowSizeClass.EXPANDED
                || viewRoot.getWidth() < TWO_CARD_MIN_WIDTH;
        if (compact) {
            topControlsRow.getChildren().setAll(txtSearchReceipt, lookupReceiptBtn);
            HBox.setHgrow(txtSearchReceipt, Priority.ALWAYS);
            topStack.getChildren().setAll(topTitle, topControlsRow);
            showHeader(topStack);
            registerCard.setPrefWidth(Region.USE_COMPUTED_SIZE);
            compactWorkspace.getChildren().setAll(registerCard, ledgerCard);
            showFirst(workspaceColumn, compactWorkspace);
            return;
        }
        topRow.getChildren().setAll(topTitle, topSpacer, txtSearchReceipt, lookupReceiptBtn);
        HBox.setHgrow(topSpacer, Priority.ALWAYS);
        HBox.setHgrow(txtSearchReceipt, Priority.NEVER);
        showHeader(topRow);
        registerCard.setPrefWidth(REGISTER_CARD_WIDTH);
        workspaceRow.getChildren().setAll(registerCard, ledgerCard);
        showFirst(workspaceColumn, workspaceRow);
    }


    /**
     * Puts {@code target} at the head of {@code host}, unless it is already there. The width
     * listener fires on every class or card-row change, and re-setting a child that already sits
     * at that index throws "duplicate children added".
     */
    private static void showFirst(javafx.scene.layout.Pane host, Node target) {
        if (host.getChildren().size() == 1 && host.getChildren().get(0) == target) {
            return;
        }
        // setAll, not set(0, ...): the FXML declares both arrangements, so the target can already
        // be a child at another index, and set(0, ...) refuses a node the list already holds.
        host.getChildren().setAll(target);
    }

    /**
     * Puts a top-bar arrangement under the gym's name. The header band carries the name plus
     * whichever row is in force, so a width change swaps the row and leaves the caption alone.
     */
    private void showHeader(Node arrangement) {
        java.util.List<Node> wanted = java.util.List.of(lblGymName, arrangement);
        if (headerBand.getChildren().equals(wanted)) {
            return;
        }
        headerBand.getChildren().setAll(wanted);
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
                        r -> orEmpty(r.date()), 96),
                new M3DataTable.Column<LedgerRow>(I18n.tr("payment.column.member"),
                        this::memberLabel, 170),
                new M3DataTable.Column<LedgerRow>(I18n.tr("payment.column.method"),
                        r -> methodLabel(r.method()), 130),
                new M3DataTable.Column<LedgerRow>(I18n.tr("payment.column.amount"),
                        r -> money(r.amount()), 120),
                new M3DataTable.Column<LedgerRow>(I18n.tr("payment.column.status"),
                        r -> statusLabel(r.voided()), 84)));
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

    /**
     * The day's takings: every live payment dated today, added in {@link BigDecimal}.
     *
     * <p>It reads the day through {@link PaymentDao#dayOf(Payment)}, the same rule the dashboard
     * uses. This card used to compare the stored text to today with {@code equals} while the
     * dashboard parsed the same column - two rules for one figure, agreeing only while every
     * writer normalises the date. One rule now.
     *
     * @param payments every payment row
     * @param day the day being totalled
     * @return the takings for that day, voided rows excluded
     */
    static BigDecimal revenueOn(List<Payment> payments, LocalDate day) {
        BigDecimal revenue = BigDecimal.ZERO;
        if (payments == null || day == null) {
            return revenue;
        }
        for (Payment payment : payments) {
            if (payment.isVoided() || !day.equals(PaymentDao.dayOf(payment))) {
                continue;
            }
            revenue = revenue.add(payment.getAmount() == null ? BigDecimal.ZERO : payment.getAmount());
        }
        return revenue;
    }

    /** Money as the screen shows it, through the app's one money format. */
    private static String money(BigDecimal value) {
        return Money.format(value);
    }

    /** Money without a currency marker, for the amount fields the user types into. */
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
            // Data.loadAsync restores the content host itself, so the workspace keeps whichever
            // arrangement applyBillingLayout last applied: a refresh can no longer resurrect a
            // stale layout.
            snapshot -> applySnapshot(snapshot),
            error -> contentHost.getChildren().setAll(UiKit.errorState(
                    com.gym.ui.PermissionGate.message(error) == null ? error.toString() : com.gym.ui.PermissionGate.message(error),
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
        BigDecimal revenueToday = revenueOn(payments, today);
        for (int i = payments.size() - 1; i >= 0; i--) {
            Payment payment = payments.get(i);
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
        selectDefault(chipMethodCard);
        // A click on the already-selected chip must not leave the register with no tender type:
        // selectedMethod() would fall back to CARD and record a cash payment as a card payment.
        keepOneSelected(methodGroup);
    }

    /**
     * Puts the three charge-item chips in one ToggleGroup: a settlement is exactly one item
     * (rule 12), so the group may never end up empty either.
     */
    private void keepChargeItemsExclusive() {
        chargeGroup = new ToggleGroup();
        chargeGroup.getToggles().addAll(chgMembership, chgSubscription, chgSession);
        selectDefault(chgMembership);
        keepOneSelected(chargeGroup);
    }

    /**
     * Selects a chip once its skin exists. A FILTER chip that is already selected when its skin is
     * built keeps a stray close icon: the chip's skin shows the checkmark and returns before it
     * hides the close slot, so the slot stays at its default (visible). Running the unselected
     * pass first (which the skin does at build time) clears it, and the chip then takes the
     * selection. Reported upstream; nothing in the shared component is changed here.
     *
     * @param chip the chip that carries a default selection
     */
    private static void selectDefault(M3Chip chip) {
        chip.skinProperty().addListener((obs, oldSkin, skin) -> {
            if (skin != null && !chip.isSelected()) {
                chip.setSelected(true);
            }
        });
    }

    /** Re-selects the previous toggle when a click would clear an exclusive single-choice group. */
    static void keepOneSelected(ToggleGroup group) {
        keepOneSelected(group.selectedToggleProperty(), previous -> previous.setSelected(true));
    }

    /**
     * The guard itself, on the selection rather than on the group, so the rule can be tested without
     * a live chip: when an exclusive group's selection falls to nothing, the toggle that was
     * selected is chosen again. Without it a second tap on Cash empties the group and
     * {@link #resolveMethod} falls through to CARD, which records a cash payment as a card payment.
     */
    static void keepOneSelected(ObservableValue<Toggle> selection, java.util.function.Consumer<Toggle> reselect) {
        selection.addListener((obs, previous, current) -> {
            if (current == null && previous != null) {
                reselect.accept(previous);
            }
        });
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
                    List<Customer> matches = com.gym.ui.MemberLookup.resolveAll(normalized,
                            customers);
                    Customer hit = matches.size() == 1 ? matches.get(0) : null;
                    boolean ambiguous = matches.size() > 1;
                    if (hit == null) {
                        return new LookupResult(null, BigDecimal.ZERO, Map.of(), ambiguous);
                    }
                    List<Payment> payments = new PaymentDao().findAll();
                    List<Membership> memberships = new MembershipDao().findAll();
                    List<TrainerSubscription> subscriptions = new TrainerSubscriptionDao().findAll();
                    List<Session> sessions = new SessionDao().findAll();
                    BigDecimal outstanding = outstandingTotal(hit.getId(), payments,
                            memberships, subscriptions, sessions);
                    Map<String, List<UnpaidItem>> unpaid =
                            unpaidItemsFor(hit.getId(), payments, memberships, subscriptions, sessions);
                    return new LookupResult(hit, outstanding, unpaid, false);
                },
                result -> {
                    Customer hit = result.customer();
                    BigDecimal outstanding = result.outstanding();
                    Map<String, List<UnpaidItem>> unpaid = result.unpaid();
                    if (hit == null) {
                        resolvedCustomer = null;
                        unpaidByType.clear();
                        lblCustomerName.setText(result.ambiguous()
                                ? I18n.tr("payment.customer.ambiguous", query)
                                : I18n.tr("payment.customer.notFound", query));
                        lblCustomerBalance.setText("-");
                        applyAthletePresence(false);
                        if (result.ambiguous()) {
                            customerTypeahead.openList();
                        }
                        feedback.showStatus(result.ambiguous()
                                ? I18n.tr("payment.status.ambiguous", query)
                                : I18n.tr("payment.status.noCustomer", query));
                        return;
                    }
                    resolvedCustomer = hit;
                    unpaidByType.clear();
                    unpaidByType.putAll(unpaid);
                    showAthlete(hit, outstanding);
                    applyAthletePresence(true);
                    feedback.showStatus(I18n.tr("payment.status.balance",
                            I18n.isolate(hit.getFullName()), money(outstanding)));
                },
                error -> feedback.showStatus(I18n.tr("payment.status.lookupFailed",
                        com.gym.ui.PermissionGate.message(error))));
    }

    /**
     * Capture seam: fills the lookup field from the first suggestion and then runs the balance
     * lookup the button runs, so a still shows the field filled and the balance live.
     *
     * @param query the partial text to type before picking
     */
    public void pickSuggestionForCapture(String query) {
        if (customerTypeahead.pickFirstSuggestionForCapture(query)) {
            onCheckBalanceClick();
        }
    }

    /** Capture seam: true once a balance lookup has resolved a customer. */
    public boolean lookupReadyForCapture() {
        return resolvedCustomer != null;
    }

    /**
     * Capture seam: fills the lookup field the way typing does, with the suggestion list open, so a
     * still can show the typeahead. Not part of the page's behaviour.
     *
     * @param query the partial text to put in the field
     */
    public void showLookupSuggestionsForCapture(String query) {
        customerTypeahead.showSuggestionsForCapture(query);
    }

    /**
     * Capture seam: moves the suggestion highlight the way the arrow keys do, so a still can show
     * the keyboard path on the list. Not part of the page's behaviour.
     *
     * @param steps how many rows down to move the highlight
     */
    public void moveLookupHighlightForCapture(int steps) {
        customerTypeahead.moveHighlightForCapture(steps);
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
                            chargeTypeLabel(type), money(amount),
                            method, resolvedCustomer.getFullName(), recorded.getReceiptNo()));
                    txtPaymentAmount.setText("");
                    resolvedCustomer = null;
                    unpaidByType.clear();
                    showReceipt(recorded);
                    showAthlete(null, null);
                    applyAthletePresence(false);
                    loadPayments();
                },
                error -> feedback.showStatus(I18n.tr("payment.status.recordFailed", com.gym.ui.PermissionGate.message(error))));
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
        return com.gym.dao.PaymentDao.isDuplicateReceipt(refusal);
    }

    /** Issues the next unique receipt number from the existing rows (REC-####). */
    private static String nextReceiptNumber(List<Payment> payments) {
        return com.gym.dao.PaymentDao.nextReceiptNumber(payments);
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
                                methodLabel(row.method()), money(row.amount()))),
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
                        feedback.showStatus(I18n.tr("payment.status.voidedNotice",
                                voided.getReceiptNo(), money(voided.getPreviousAmount())));
                        // A void re-opens whatever the payment covered, so the unpaid items the
                        // register holds for the resolved athlete are stale now. Drop them rather
                        // than letting Record charge against a list that no longer matches the DB.
                        resolvedCustomer = null;
                        unpaidByType.clear();
                        showAthlete(null, null);
                        applyAthletePresence(false);
                        offerReplacementPayment(voided);
                        loadPayments();
                    },
                    error -> feedback.showStatus(I18n.tr("payment.status.voidFailed", com.gym.ui.PermissionGate.message(error))));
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
                        money(voided.getPreviousAmount()))),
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
                            com.gym.ui.PermissionGate.message(error))));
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
            refuseReceipt(I18n.tr("payment.status.enterReceipt"));
            return;
        }
        Data.submit(
                () -> {
                    Data.ensureReady();
                    return new PaymentDao().findByReceiptNo(query.toUpperCase(Locale.ROOT));
                },
                payment -> {
                    if (payment == null) {
                        refuseReceipt(I18n.tr("payment.status.noReceipt", query));
                        return;
                    }
                    txtSearchReceipt.setError(false);
                    txtSearchReceipt.setSupportingText("");
                    showReceipt(payment);
                    feedback.showStatus(I18n.tr("payment.status.receiptOpened", payment.getReceiptNo()));
                },
                error -> refuseReceipt(I18n.tr("payment.status.receiptFailed",
                        com.gym.ui.PermissionGate.message(error))));
    }

    /**
     * Refuses a receipt lookup where the operator typed: the field carries the sentence and keeps
     * it until the next lookup or a corrected number.
     *
     * <p>A status message alone was the whole answer before, and it fades after a few seconds. A
     * mistyped number then left the screen exactly as it was, so the press read as a dead button
     * and nothing on screen said what had been tried. The field is what the operator just typed
     * into, so that is where the refusal belongs.
     *
     * @param message the sentence to keep under the receipt field
     */
    private void refuseReceipt(String message) {
        txtSearchReceipt.setError(true);
        txtSearchReceipt.setSupportingText(message);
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
                error -> notice(I18n.tr("payment.status.receiptLoadFailed", com.gym.ui.PermissionGate.message(error))));
    }

    /** Renders the real, itemized payment row into the receipt sheet. */
    private void showReceipt(Payment payment) {
        lblReceiptDetails.setText(receiptText(payment));
        receiptBottomSheet.setVisible(true);
        scrollReceiptIntoView();
    }

    /**
     * The sheet is pinned to the bottom of the page, and a page taller than the window leaves
     * that edge below the fold: the answer to the button would be drawn where nobody is
     * looking. Scrolling the page that holds it to its end puts the receipt on screen.
     */
    private void scrollReceiptIntoView() {
        javafx.scene.Node node = receiptGlass.getParent();
        while (node != null) {
            if (node instanceof ScrollPane pane) {
                pane.setVvalue(1);
                return;
            }
            node = node.getParent();
        }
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
                .append(SettingsService.get().gymName()).append('\n')
                .append(I18n.tr("payment.receipt.line1", orEmpty(payment.getReceiptNo()))).append('\n')
                .append(I18n.tr("payment.receipt.date", orEmpty(payment.getDate()))).append('\n')
                .append(I18n.tr("payment.receipt.customer",
                        receiptCustomer(payment.getCustomerId()))).append('\n')
                .append(I18n.tr("payment.receipt.method", method)).append('\n')
                .append(I18n.tr("payment.receipt.amount", money(payment.getAmount())))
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

    /**
     * The name a customer reads on the receipt they are handed. The row is the only source for it,
     * so a member whose row is gone prints as the number the ledger still has instead of a blank.
     */
    private String receiptCustomer(Integer customerId) {
        try {
            Customer customer = new CustomerDao().findById(customerId);
            if (customer != null && customer.getFullName() != null
                    && !customer.getFullName().isBlank()) {
                return customer.getFullName();
            }
        } catch (Exception ignored) {
            // falls through to the id the receipt can still print
        }
        return String.valueOf(customerId);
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
        return resolveMethod(methodGroup == null ? null : methodGroup.getSelectedToggle(),
                chipMethodCash, chipMethodTransfer);
    }

    /**
     * The tender the selected chip stands for. Card is the default, which is exactly why an empty
     * group is a money bug rather than a cosmetic one: a cleared selection used to record a cash
     * payment as a card payment. {@link #keepOneSelected} is what keeps the group from going empty.
     */
    static PaymentMethod resolveMethod(Toggle selected, Toggle cash, Toggle transfer) {
        if (selected == cash) {
            return PaymentMethod.CASH;
        }
        if (selected == transfer) {
            return PaymentMethod.TRANSFER;
        }
        return PaymentMethod.CARD;
    }

    /** Charge-item chip selection mapped to the rule-12 item type key. */
    private String selectedChargeItem() {
        Toggle selected = chargeGroup == null ? null : chargeGroup.getSelectedToggle();
        if (selected == chgSubscription) {
            return "subscription";
        }
        if (selected == chgSession) {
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
