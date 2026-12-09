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
import com.gym.ui.Dialogs;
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

public class PaymentController implements ScreenController {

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
    @FXML private M3GlassPane receiptGlass;
    @FXML private M3BottomSheet receiptBottomSheet;
    @FXML private Label lblReceiptDetails;

    private M3Overlay feedback;
    private LedgerRow selectedPaymentRow;

    private ToggleGroup methodGroup;
    private ToggleGroup chargeGroup;

    @FXML private StackPane contentHost;
    @FXML private ScrollPane workspaceScroll;
    @FXML private ScrollPane registerBodyScroll;
    @FXML private VBox actionDock;

    @FXML private HBox topRow;
    @FXML private VBox topStack;
    @FXML private HBox topControlsRow;
    @FXML private Label topTitle;
    @FXML private Label lblGymName;
    @FXML private Region topSpacer;
    @FXML private VBox headerBand;
    @FXML private M3Button lookupReceiptBtn;
    @FXML private M3Card registerCard;
    @FXML private VBox formSections;
    @FXML private VBox balanceCard;
    @FXML private VBox settleEmptyState;
    @FXML private M3Button emptyLookupBtn;
    @FXML private M3Card ledgerCard;
    @FXML private HBox workspaceRow;
    @FXML private VBox workspaceColumn;
    @FXML private VBox compactWorkspace;
    private WindowSizeClass billingWidthClass = WindowSizeClass.EXPANDED;
    private boolean twoCardRowTooNarrow;

    private Customer resolvedCustomer;
    private final Map<String, List<UnpaidItem>> unpaidByType = new HashMap<>();

    private CustomerTypeahead customerTypeahead;

    private record UnpaidItem(String type, int itemId, BigDecimal outstanding) {
    }

    private record LedgerRow(String date, Integer customerId, String customerName,
                             PaymentMethod method, BigDecimal amount, boolean voided,
                             int paymentId) {
    }

    private record LookupResult(Customer customer, BigDecimal outstanding,
                                Map<String, List<UnpaidItem>> unpaid, boolean ambiguous) {
    }

    private static final int RECEIPT_ATTEMPTS = 3;

    private static final double REGISTER_CARD_WIDTH = 500;
    private static final double REGISTER_CARD_MIN_HEIGHT = 260;

    private static final double TWO_CARD_MIN_WIDTH = 1230;

    private interface ReceiptedPayment {
        Payment withReceipt(String receiptNo);
    }

    private record PaymentSnapshot(List<LedgerRow> ledgerRows, BigDecimal revenueToday,
                                   BigDecimal totalOutstanding, int owingMembers, int rosterSize) {
    }

    public PaymentController() {
        viewRoot = FxmlSupport.load(this, "payment");
        feedback = UiKit.installFeedback(viewRoot);
        wireView();

        keepPaymentMethodsExclusive();
        keepChargeItemsExclusive();
        lblGymName.setText(SettingsService.get().gymName());

        wireLedgerColumns();
        loadPayments();

        paymentDataTable.setOnRowAction(this::selectPaymentRow);
    }

    private void applyAthletePresence(boolean present) {
        formSections.setVisible(present);
        formSections.setManaged(present);
        actionDock.setVisible(present);
        actionDock.setManaged(present);
        registerBodyScroll.setVisible(present);
        registerBodyScroll.setManaged(present);
        settleEmptyState.setVisible(!present);
        settleEmptyState.setManaged(!present);
        actionSplitButton.setDisable(!present
                || !com.gym.security.Permissions.allows(com.gym.model.Permission.PAYMENT_WRITE));
    }

    private void showAthlete(Customer customer, BigDecimal outstanding) {
        if (customer == null) {
            lblCustomerMeta.setText("");
            lblCustomerName.setText("");
            lblCustomerName.setVisible(false);
            lblCustomerName.setManaged(false);
            lblCustomerBalance.setText("-");
            return;
        }
        lblCustomerName.setVisible(true);
        lblCustomerName.setManaged(true);
        lblCustomerMeta.setText(I18n.tr("register.athlete.meta", String.format("%04d", customer.getId())));
        lblCustomerName.setText(customer.getFullName());
        lblCustomerBalance.setText(money(outstanding));
    }

    private void wireView() {
        lookupReceiptBtn.setOnAction(e -> onReceiptLookupClick());
        txtSearchReceipt.getInput().setOnAction(e -> onReceiptLookupClick());
        txtSearchReceipt.textProperty().addListener((obs, oldText, newText) -> {
            if (txtSearchReceipt.isError()) {
                txtSearchReceipt.setError(false);
                txtSearchReceipt.setSupportingText("");
            }
        });
        balanceBtn.setOnAction(e -> onCheckBalanceClick());
        tender20.setText(I18n.tr("payment.tender.20", Money.currency()));
        tender50.setText(I18n.tr("payment.tender.50", Money.currency()));
        tender100.setText(I18n.tr("payment.tender.100", Money.currency()));
        tender20.setOnAction(e -> onTender20());
        tender50.setOnAction(e -> onTender50());
        tender100.setOnAction(e -> onTender100());
        tenderExact.setOnAction(e -> onTenderExact());
        actionSplitButton.setOnAction(e -> onRecord());
        com.gym.ui.PermissionGate.apply(txtPaymentAmount, com.gym.model.Permission.PAYMENT_WRITE);
        emptyLookupBtn.setOnAction(e -> {
            txtCustomerLookup.requestFocus();
            customerTypeahead.openDirectory();
        });
        customerTypeahead = CustomerTypeahead.install(txtCustomerLookup,
                customer -> String.format("M-%04d", customer.getId()),
                picked -> onCheckBalanceClick());
        txtCustomerLookup.getInput().setOnAction(e -> {
            customerTypeahead.hide();
            onCheckBalanceClick();
        });
        txtCustomerLookup.getInput().focusedProperty().addListener((obs, was, focused) -> {
            if (focused) {
                txtCustomerLookup.getInput().selectAll();
            }
        });
        showAthlete(null, null);
        applyAthletePresence(false);
        btnShowReceipt.setOnAction(e -> onShowReceiptClick());
        btnVoidPayment.setOnAction(e -> onVoidClick());
        com.gym.ui.PermissionGate.apply(btnVoidPayment, com.gym.model.Permission.PAYMENT_VOID);
        closeBtn.setOnAction(e -> onCloseReceiptClick());

        Runnable keepStatusClearOfDock = () -> feedback.setStatusBottomMargin(
                actionDock.isVisible() && actionDock.getHeight() > 0
                        ? actionDock.getHeight() + 32
                        : 32);
        actionDock.heightProperty().addListener((obs, oldHeight, height) -> keepStatusClearOfDock.run());
        actionDock.visibleProperty().addListener((obs, was, now) -> keepStatusClearOfDock.run());
        keepStatusClearOfDock.run();

        receiptGlass.visibleProperty().bind(receiptBottomSheet.visibleProperty());
        receiptGlass.setMaxSize(receiptBottomSheet.getMaxWidth(), receiptBottomSheet.getMaxHeight());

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

        workspaceScroll.viewportBoundsProperty().addListener((obs, oldBounds, bounds) -> {
            double viewportHeight = bounds.getHeight();
            registerCard.setMaxHeight(viewportHeight > 0
                    ? Math.max(REGISTER_CARD_MIN_HEIGHT, viewportHeight - 8)
                    : Double.MAX_VALUE);
        });
    }

    private void applyBillingLayout() {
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


    private static void showFirst(javafx.scene.layout.Pane host, Node target) {
        if (host.getChildren().size() == 1 && host.getChildren().get(0) == target) {
            return;
        }
        host.getChildren().setAll(target);
    }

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

    private String memberLabel(LedgerRow row) {
        return row.customerName() != null
                ? row.customerName()
                : I18n.tr("payment.customer.fallback", row.customerId());
    }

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

    private static String statusLabel(boolean voided) {
        return I18n.tr(voided ? "payment.status.voided" : "payment.status.paid");
    }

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
    private static String receivableLine(int owing, int roster) {
        if (owing <= 0) {
            return I18n.tr("payment.kpi.receivable.delta.none");
        }
        return owing == 1
                ? I18n.tr("payment.kpi.receivable.delta.one", owing, roster)
                : I18n.tr("payment.kpi.receivable.delta.many", owing, roster);
    }

    private static String money(BigDecimal value) {
        return Money.format(value);
    }

    private static String amountText(BigDecimal value) {
        return String.format(Locale.ROOT, "%.2f", value == null ? BigDecimal.ZERO : value);
    }

    private void loadPayments() {
        Data.loadAsync(contentHost,
            () -> {
                Data.ensureReady();
                return buildSnapshot();
            },
            snapshot -> applySnapshot(snapshot),
            error -> contentHost.getChildren().setAll(UiKit.errorState(
                    com.gym.ui.PermissionGate.message(error) == null ? error.toString() : com.gym.ui.PermissionGate.message(error),
                    this::loadPayments)));
    }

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

        List<LedgerRow> rows = new ArrayList<>();
        BigDecimal revenueToday = revenueOn(payments, today);
        for (int i = payments.size() - 1; i >= 0; i--) {
            Payment payment = payments.get(i);
            rows.add(new LedgerRow(payment.getDate(), payment.getCustomerId(),
                    customerNames.get(payment.getCustomerId()), payment.getMethod(),
                    payment.getAmount(), payment.isVoided(), payment.getId()));
        }

        BigDecimal totalOutstanding = BigDecimal.ZERO;
        int owingMembers = 0;
        for (Customer customer : customers) {
            BigDecimal owed = outstandingTotal(customer.getId(), payments,
                    memberships, subscriptions, sessions);
            if (owed.compareTo(BigDecimal.ZERO) > 0) {
                owingMembers++;
            }
            totalOutstanding = totalOutstanding.add(owed);
        }

        return new PaymentSnapshot(rows, revenueToday, totalOutstanding, owingMembers,
                customers.size());
    }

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

    private void applySnapshot(PaymentSnapshot snapshot) {
        paymentDataTable.getItems().setAll(snapshot.ledgerRows());
        selectedPaymentRow = null;
        statRevenueCard.setValue(money(snapshot.revenueToday()));
        statUnpaidCard.setValue(money(snapshot.totalOutstanding()));
        statUnpaidCard.setDeltaText(receivableLine(snapshot.owingMembers(), snapshot.rosterSize()));
    }

    private void keepPaymentMethodsExclusive() {
        methodGroup = new ToggleGroup();
        methodGroup.getToggles().addAll(chipMethodCard, chipMethodCash, chipMethodTransfer);
        selectDefault(chipMethodCard);
        keepOneSelected(methodGroup);
    }

    private void keepChargeItemsExclusive() {
        chargeGroup = new ToggleGroup();
        chargeGroup.getToggles().addAll(chgMembership, chgSubscription, chgSession);
        selectDefault(chgMembership);
        keepOneSelected(chargeGroup);
    }

    private static void selectDefault(M3Chip chip) {
        chip.skinProperty().addListener((obs, oldSkin, skin) -> {
            if (skin != null && !chip.isSelected()) {
                chip.setSelected(true);
            }
        });
    }

    static void keepOneSelected(ToggleGroup group) {
        keepOneSelected(group.selectedToggleProperty(), previous -> previous.setSelected(true));
    }

    static void keepOneSelected(ObservableValue<Toggle> selection, java.util.function.Consumer<Toggle> reselect) {
        selection.addListener((obs, previous, current) -> {
            if (current == null && previous != null) {
                reselect.accept(previous);
            }
        });
    }

    public void onCheckBalanceClick() {
        if (customerTypeahead != null) {
            customerTypeahead.hide();
        }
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

    public void pickSuggestionForCapture(String query) {
        if (customerTypeahead.pickFirstSuggestionForCapture(query)) {
            onCheckBalanceClick();
        }
    }

    public boolean lookupReadyForCapture() {
        return resolvedCustomer != null;
    }

    public void showLookupSuggestionsForCapture(String query) {
        customerTypeahead.showSuggestionsForCapture(query);
    }

    public void moveLookupHighlightForCapture(int steps) {
        customerTypeahead.moveHighlightForCapture(steps);
    }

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
        UnpaidItem item = candidates.get(0);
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

    private static boolean isDuplicateReceipt(ValidationException refusal) {
        return com.gym.dao.PaymentDao.isDuplicateReceipt(refusal);
    }

    private static String nextReceiptNumber(List<Payment> payments) {
        return com.gym.dao.PaymentDao.nextReceiptNumber(payments);
    }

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
                        resolvedCustomer = null;
                        unpaidByType.clear();
                        showAthlete(null, null);
                        applyAthletePresence(false);
                        offerReplacementPayment(voided);
                        loadPayments();
                    },
                    error -> feedback.showStatus(I18n.tr("payment.status.voidFailed", com.gym.ui.PermissionGate.message(error))));
        });
        Dialogs.show(feedback, dialog, Dialogs.Dismiss.EXPLICIT);
    }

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
        Dialogs.show(feedback, dialog);
    }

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

    private void showReceipt(Payment payment) {
        lblReceiptDetails.setText(receiptText(payment));
        receiptBottomSheet.setVisible(true);
        scrollReceiptIntoView();
    }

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

    public void onTenderExact() {
        if (resolvedCustomer == null) {
            feedback.showStatus(I18n.tr("payment.status.needLookupExact"));
            return;
        }
        String type = selectedChargeItem();
        List<UnpaidItem> candidates = unpaidByType.getOrDefault(type, List.of());
        if (candidates.isEmpty()) {
            txtPaymentAmount.setError(true);
            feedback.showStatus(I18n.tr("payment.status.noUnpaid", chargeTypeLabel(type),
                    resolvedCustomer.getFullName()));
            return;
        }
        txtPaymentAmount.setText(amountText(candidates.get(0).outstanding()));
        txtPaymentAmount.setError(false);
        feedback.showStatus(I18n.tr("payment.status.exactLoaded", chargeTypeLabel(type)));
    }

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

    private String receiptCustomer(Integer customerId) {
        try {
            Customer customer = new CustomerDao().findById(customerId);
            if (customer != null && customer.getFullName() != null
                    && !customer.getFullName().isBlank()) {
                return customer.getFullName();
            }
        } catch (Exception ignored) {
        }
        return String.valueOf(customerId);
    }

    private void notice(String message) {
        feedback.showStatus(message);
    }

    private LedgerRow voidTargetRow() {
        if (selectedPaymentRow == null || selectedPaymentRow.voided()) {
            return null;
        }
        return paymentDataTable.getItems().contains(selectedPaymentRow) ? selectedPaymentRow : null;
    }

    private void selectPaymentRow(LedgerRow row) {
        selectedPaymentRow = row;
    }

    private PaymentMethod selectedMethod() {
        return resolveMethod(methodGroup == null ? null : methodGroup.getSelectedToggle(),
                chipMethodCash, chipMethodTransfer);
    }

    static PaymentMethod resolveMethod(Toggle selected, Toggle cash, Toggle transfer) {
        if (selected == cash) {
            return PaymentMethod.CASH;
        }
        if (selected == transfer) {
            return PaymentMethod.TRANSFER;
        }
        return PaymentMethod.CARD;
    }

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

    private static String chargeTypeLabel(String type) {
        return switch (type) {
            case "subscription" -> I18n.tr("payment.type.subscription");
            case "session" -> I18n.tr("payment.type.session");
            default -> I18n.tr("payment.type.membership");
        };
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    private static BigDecimal parseAmount(String raw) {
        try {
            return new BigDecimal(raw == null ? "" : raw.trim());
        } catch (NumberFormatException e) {
            return BigDecimal.valueOf(-1);
        }
    }

}
