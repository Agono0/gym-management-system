package com.gym.controller;

import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.dao.PaymentDao;
import com.gym.dao.SessionDao;
import com.gym.dao.TrainerSubscriptionDao;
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
import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.button.M3SplitButton;
import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chip.ChipVariant;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.data.M3DataTable;
import io.m3fx.controls.data.M3StatCard;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.glass.GlassEffectParams;
import io.m3fx.controls.glass.GlassShape;
import io.m3fx.controls.glass.M3GlassPane;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.sheet.M3BottomSheet;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.controls.textfield.TextFieldVariant;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Controller for Cashless POS Register &amp; Split Billing screen (ACT-18-BILLING).
 *
 * <p>Data contract (DECISIONS.md 77/78, task C6): the ledger, the KPIs and the balance lookup
 * run on real {@code PaymentDao} rows through one {@link Data#loadAsync} snapshot, with the
 * rule-6 outstanding balance mirrored exactly from the CLI's {@code GymRulesHelper
 * .computeOutstandingBalance} (non-CANCELLED memberships/subscriptions priced minus their
 * non-voided payments, non-cancelled non-subscription sessions with a positive price, voided
 * money never counting). Record inserts through {@code PaymentDao} with rule 12 (exactly one
 * linked item; the DAO surfaces any customer-match refusal); the target item is the
 * customer's oldest unpaid item of the selected type, resolved by the balance lookup. Void
 * follows rule 19 — void fields on the row (previous amount, reason, date), no hard delete —
 * and offers a same-item replacement payment so receipts reconcile. The receipt lookup uses
 * {@code PaymentDao.findByReceiptNo} and the receipt sheet renders the real, itemized row.
 *
 * <p>The node tree is built in {@link #buildView()} — the programmatic replacement for the
 * former payment.fxml: register pane (lookup, charge item, tender pads), financial ledger,
 * digital receipt drawer on liquid glass.
 */
public class PaymentController implements ScreenController {

    /**
     * Corner radius of the floating receipt sheet's liquid glass surface — the same 28px the
     * {@code .m3-bottom-sheet} stylesheet uses, so the glass keeps the sheet's geometry.
     */
    private static final double SHEET_GLASS_RADIUS = 28;

    // ---- View fields (the former fx:id injections, now built by buildView) ----
    private StackPane viewRoot;
    private M3TextField txtSearchReceipt;
    private M3TextField txtCustomerLookup;
    private Label lblCustomerName;
    private Label lblCustomerBalance;
    private RadioButton rbMembership;
    private RadioButton rbSubscription;
    private RadioButton rbSession;
    private M3Chip chipMethodCard;
    private M3Chip chipMethodCash;
    private M3Chip chipMethodTransfer;
    private M3TextField txtPaymentAmount;
    private M3SplitButton actionSplitButton;
    private M3DataTable<String> paymentDataTable;
    private M3StatCard statRevenueCard;
    private M3StatCard statUnpaidCard;
    private M3Button btnShowReceipt;
    private M3Button btnVoidPayment;
    private M3BottomSheet receiptBottomSheet;
    private Label lblReceiptDetails;

    /** Hosts M3 snackbars and dialogs for this screen (attached to the scene root at runtime). */
    private final M3Overlay feedback = new M3Overlay();
    /** Most recent ledger row activated by a click — the Void button's first target. */
    private String selectedPaymentRow;

    /** Exclusive single-selection group behind the three tender-method chips. */
    private ToggleGroup methodGroup;

    /** Content host around the workspace: swaps loading/error states around DAO loads. */
    private StackPane contentHost;
    /** The workspace node, restored after loading/error states. */
    private Node workspaceView;

    // ---- Responsive layout (width-class reflow, shared nodes — see applyBillingLayout) ----
    /** Desktop top row: title, spacer, receipt search and the lookup action share one line. */
    private HBox topRow;
    /** Compact counterpart of the top row: the SAME nodes stacked (title above controls). */
    private VBox topStack;
    /** The receipt search/lookup controls row of the compact top stack. */
    private HBox topControlsRow;
    /** The wrapping screen title, shared by both top-bar layouts. */
    private Label topTitle;
    /** The desktop top row's grow spacer (moved back in on the expanded swap). */
    private Region topSpacer;
    /** The top app bar container (the row/stack swap target). */
    private VBox topBarBox;
    /** The receipt lookup action, shared by both top-bar layouts. */
    private M3Button lookupReceiptBtn;
    /** The customer name / unpaid balance pair, side by side at desktop widths. */
    private HBox balanceRow;
    /** Compact counterpart of the balance pair: the SAME labels stacked. Starts EMPTY. */
    private VBox balanceStack;
    /** The desktop balance pair's grow spacer (moved back in on the expanded swap). */
    private Region balanceSpacer;
    /** The register pane (left of the desktop split; full-width first at compact). */
    private VBox registerPane;
    /** The ledger pane (right of the desktop split; full-width second at compact). */
    private VBox ledgerPane;
    /** The two financial stat cards, side by side at desktop widths. */
    private HBox telemetryRow;
    /** Compact counterpart of the telemetry pair: the SAME cards stacked. Starts EMPTY. */
    private VBox telemetryStack;
    /** Compact counterpart of the workspace: the SAME panes stacked full-width. */
    private VBox compactWorkspace;
    /** Desktop workspace split: register left (44%), ledger right. */
    private SplitPane workspaceSplit;
    /** Current window width class driving the top-bar, balance and workspace swaps. */
    private WindowSizeClass billingWidthClass = WindowSizeClass.EXPANDED;

    /** Rows of the current snapshot in table order; the payment id travels in column 5. */
    private final Map<String, Integer> rowPaymentIds = new HashMap<>();
    /** Customers of the current snapshot, kept for the lookup flow. */
    private final List<Customer> customerDirectory = new ArrayList<>();
    /** The customer resolved by the last balance lookup, or null. */
    private Customer resolvedCustomer;
    /** The resolved customer's unpaid items by type (rule 6), refreshed with every lookup. */
    private final Map<String, List<UnpaidItem>> unpaidByType = new HashMap<>();

    /** One unpaid rule-6 item (the record-payment target). */
    private record UnpaidItem(String type, int itemId, double outstanding) {
    }

    /** The immutable result of one background snapshot. */
    private record PaymentSnapshot(List<String> ledgerRows, Map<String, Integer> rowIds,
                                   double revenueToday, double totalOutstanding) {
    }

    /**
     * Builds the complete Cashless POS &amp; Billing view and initializes all behavior. Same
     * ordering semantics the FXMLLoader used to provide: the node tree exists and every field
     * is assigned before the former {@code initialize()} work runs.
     */
    public PaymentController() {
        viewRoot = buildView();

        keepPaymentMethodsExclusive();
        wireLedgerColumns();
        applyReceiptSheetGlass();
        installFeedbackLayer(paymentDataTable);
        loadPayments();

    // fx:id parity: every node the markup used to tag with fx:id keeps its JavaFX id, so
    // CSS #id selectors, Node.lookup("#..."), the cross-screen rail navigation
    // (findById("navCustomers") and friends) and the interaction tests keep working unchanged.
        txtSearchReceipt.setId("txtSearchReceipt");
        txtCustomerLookup.setId("txtCustomerLookup");
        lblCustomerName.setId("lblCustomerName");
        lblCustomerBalance.setId("lblCustomerBalance");
        rbMembership.setId("rbMembership");
        rbSubscription.setId("rbSubscription");
        rbSession.setId("rbSession");
        chipMethodCard.setId("chipMethodCard");
        chipMethodCash.setId("chipMethodCash");
        chipMethodTransfer.setId("chipMethodTransfer");
        txtPaymentAmount.setId("txtPaymentAmount");
        actionSplitButton.setId("actionSplitButton");
        paymentDataTable.setId("paymentDataTable");
        statRevenueCard.setId("statRevenueCard");
        statUnpaidCard.setId("statUnpaidCard");
        btnShowReceipt.setId("btnShowReceipt");
        btnVoidPayment.setId("btnVoidPayment");
        receiptBottomSheet.setId("receiptBottomSheet");
        lblReceiptDetails.setId("lblReceiptDetails");
        paymentDataTable.setOnRowAction(this::selectPaymentRow);
    }

    /**
     * Constructs the whole node tree (the programmatic replacement for payment.fxml) and wires
     * every handler.
     */
    private StackPane buildView() {
        BorderPane layout = new BorderPane();
        layout.getStyleClass().add("billing-base-pane");

        // Top app bar. Two layouts share the same nodes: the side-by-side row at desktop
        // widths and a stacked column at compact widths — swapped by the width-class listener
        // at the bottom of buildView. The title wraps so it never clips mid-word.
        topBarBox = new VBox(8);
        topBarBox.getStyleClass().add("top-bar-container");
        topRow = new HBox(16);
        topRow.setAlignment(Pos.CENTER_LEFT);
        topRow.setPadding(new Insets(16, 24, 16, 24));
        txtSearchReceipt = new M3TextField(I18n.tr("payment.search.prompt"),
                TextFieldVariant.FILLED);
        // Width sized for the whole prompt: at 250 the filled variant's inner insets cut
        // it to "Search receipt # (e.g. REC-…" even at full desktop width.
        txtSearchReceipt.setPrefWidth(280);
        // Min floor keeps the whole prompt readable when the wrapped title squeezes the
        // top row (the field slivered to "Search receipt # (e.g. RE…" at 700px).
        txtSearchReceipt.setMinWidth(240);
        txtSearchReceipt.setMaxWidth(Double.MAX_VALUE);
        lookupReceiptBtn = new M3Button(I18n.tr("payment.action.lookup"), ButtonVariant.TONAL);
        lookupReceiptBtn.getStyleClass().add("m3-button-tonal");
        lookupReceiptBtn.setOnAction(e -> onReceiptLookupClick());
        topSpacer = new Region();
        HBox.setHgrow(topSpacer, Priority.ALWAYS);
        topTitle = styledLabel(I18n.tr("payment.title"), "title-large");
        topTitle.setWrapText(true);
        topRow.getChildren().addAll(topTitle, topSpacer, txtSearchReceipt, lookupReceiptBtn);
        topStack = new VBox(12);
        topControlsRow = new HBox(16);
        balanceStack = new VBox(4);
        topBarBox.getChildren().add(topRow);
        layout.setTop(topBarBox);

        // Left half: cash register & tender engine.
        registerPane = new VBox(16);
        registerPane.getStyleClass().add("register-pane");
        registerPane.setPadding(new Insets(16, 16, 64, 16));

        // Member lookup & balance card. The name/balance pair shares one row at desktop
        // widths and stacks at compact widths (in the 44% register pane the pair abutted and
        // slivered each other) — swapped with the rest of the responsive layout.
        M3Card balanceCard = new M3Card(CardVariant.OUTLINED);
        balanceCard.getStyleClass().add("customer-balance-card");
        balanceCard.setPadding(new Insets(12));
        VBox balanceContent = new VBox(8);
        balanceContent.getChildren().add(styledLabel(I18n.tr("payment.lookup.header"), "label-small"));
        HBox lookupRow = new HBox(8);
        txtCustomerLookup = new M3TextField(I18n.tr("payment.lookup.prompt"),
                TextFieldVariant.FILLED);
        HBox.setHgrow(txtCustomerLookup, Priority.ALWAYS);
        M3Button balanceBtn = new M3Button(I18n.tr("payment.action.checkBalance"), ButtonVariant.OUTLINED);
        balanceBtn.getStyleClass().add("m3-button-outlined");
        balanceBtn.setOnAction(e -> onCheckBalanceClick());
        lookupRow.getChildren().addAll(txtCustomerLookup, balanceBtn);
        balanceRow = new HBox();
        balanceRow.setAlignment(Pos.CENTER_LEFT);
        lblCustomerName = new Label(I18n.tr("payment.customer.notSelected"));
        lblCustomerName.getStyleClass().add("title-medium");
        lblCustomerBalance = new Label(I18n.tr("payment.balance.zero"));
        lblCustomerBalance.getStyleClass().add("headline-small");
        balanceSpacer = new Region();
        HBox.setHgrow(balanceSpacer, Priority.ALWAYS);
        balanceRow.getChildren().addAll(lblCustomerName, balanceSpacer, lblCustomerBalance);
        balanceContent.getChildren().addAll(lookupRow, balanceRow);
        balanceCard.setContent(balanceContent);

        // Single item link selector (Rule 12).
        VBox itemSelector = new VBox(8);
        itemSelector.getChildren().add(styledLabel(I18n.tr("payment.item.header"), "label-small"));
        ToggleGroup itemGroup = new ToggleGroup();
        rbMembership = radio(I18n.tr("payment.item.membership"), itemGroup, true);
        rbSubscription = radio(I18n.tr("payment.item.subscription"), itemGroup, false);
        rbSession = radio(I18n.tr("payment.item.session"), itemGroup, false);
        itemSelector.getChildren().addAll(rbMembership, rbSubscription, rbSession);

        // Payment method selector.
        VBox methodSelector = new VBox(8);
        methodSelector.getChildren().add(styledLabel(I18n.tr("payment.method.header"), "label-small"));
        HBox methodRow = new HBox(8);
        chipMethodCard = new M3Chip(I18n.tr("payment.method.card"), ChipVariant.ASSIST);
        chipMethodCard.setSelected(true);
        chipMethodCash = new M3Chip(I18n.tr("payment.method.cash"), ChipVariant.ASSIST);
        chipMethodCash.setSelected(false);
        chipMethodTransfer = new M3Chip(I18n.tr("payment.method.transfer"), ChipVariant.ASSIST);
        chipMethodTransfer.setSelected(false);
        methodRow.getChildren().addAll(chipMethodCard, chipMethodCash, chipMethodTransfer);
        methodSelector.getChildren().add(methodRow);

        // Amount field & tender pads.
        VBox amountSection = new VBox(10);
        amountSection.getChildren().add(styledLabel(I18n.tr("payment.amount.header"), "label-small"));
        txtPaymentAmount = new M3TextField();
        txtPaymentAmount.getStyleClass().add("currency-hero-field");
        HBox tenderPads = new HBox(8);
        M3Button tender20 = new M3Button("$20", ButtonVariant.TONAL);
        tender20.getStyleClass().add("m3-button-tonal");
        tender20.setOnAction(e -> onTender20());
        M3Button tender50 = new M3Button("$50", ButtonVariant.TONAL);
        tender50.getStyleClass().add("m3-button-tonal");
        tender50.setOnAction(e -> onTender50());
        M3Button tender100 = new M3Button("$100", ButtonVariant.TONAL);
        tender100.getStyleClass().add("m3-button-tonal");
        tender100.setOnAction(e -> onTender100());
        M3Button tenderExact = new M3Button(I18n.tr("payment.tender.exact"), ButtonVariant.OUTLINED);
        tenderExact.getStyleClass().add("m3-button-outlined");
        tenderExact.setOnAction(e -> onTenderExact());
        tenderPads.getChildren().addAll(tender20, tender50, tender100, tenderExact);
        amountSection.getChildren().addAll(txtPaymentAmount, tenderPads);

        Region registerSpacer = new Region();
        VBox.setVgrow(registerSpacer, Priority.ALWAYS);

        // Primary record split button.
        actionSplitButton = new M3SplitButton(I18n.tr("payment.action.record"), ButtonVariant.FILLED, null);
        actionSplitButton.getStyleClass().add("m3-split-button-filled");
        actionSplitButton.setMaxWidth(Double.MAX_VALUE);
        actionSplitButton.setOnAction(e -> onRecord());

        registerPane.getChildren().addAll(balanceCard, itemSelector, methodSelector,
                amountSection, registerSpacer, actionSplitButton);

        // Right half: financial ledger table.
        ledgerPane = new VBox(16);
        ledgerPane.setPadding(new Insets(16, 16, 64, 16));

        // Telemetry row. Desktop widths keep the stretching pair; compact widths stack the
        // SAME cards full-width (each ~250px card slivered "Today's Reve…" beside its
        // badge) — swapped with the rest of the responsive layout below.
        telemetryRow = new HBox(16);
        telemetryStack = new VBox(16);
        statRevenueCard = new M3StatCard(I18n.tr("payment.kpi.revenue.title"), "-", I18n.tr("payment.kpi.revenue.delta"));
        statUnpaidCard = new M3StatCard(I18n.tr("payment.kpi.receivable.title"), "-", I18n.tr("payment.kpi.receivable.delta"));
        HBox.setHgrow(statRevenueCard, Priority.ALWAYS);
        HBox.setHgrow(statUnpaidCard, Priority.ALWAYS);
        telemetryRow.getChildren().addAll(statRevenueCard, statUnpaidCard);

        // Ledger data table.
        paymentDataTable = new M3DataTable<>();
        VBox.setVgrow(paymentDataTable, Priority.ALWAYS);

        // Action toolbar.
        HBox ledgerToolbar = new HBox(12);
        ledgerToolbar.setAlignment(Pos.CENTER_RIGHT);
        btnShowReceipt = new M3Button(I18n.tr("payment.action.receipt"), ButtonVariant.TONAL);
        btnShowReceipt.getStyleClass().add("m3-button-tonal");
        btnShowReceipt.setOnAction(e -> onShowReceiptClick());
        btnVoidPayment = new M3Button(I18n.tr("payment.action.voidPayment"), ButtonVariant.TEXT);
        btnVoidPayment.getStyleClass().add("m3-button-text-danger");
        btnVoidPayment.setOnAction(e -> onVoidClick());
        ledgerToolbar.getChildren().addAll(btnShowReceipt, btnVoidPayment);

        ledgerPane.getChildren().addAll(telemetryRow, paymentDataTable, ledgerToolbar);

        // Desktop workspace: register and ledger side by side (the 44% register keeps the
        // tender pads honest). Compact counterpart: the SAME panes stacked full-width —
        // a 44/56 split cannot fit a 600dp window, and a squeezed register slivers its
        // lookup copy. Starts EMPTY; applyBillingLayout moves the panes on the class swap.
        workspaceSplit = new SplitPane(registerPane, ledgerPane);
        workspaceSplit.setDividerPositions(0.44);
        compactWorkspace = new VBox(16);
        layout.setCenter(workspaceSplit);

        // Bottom digital receipt drawer (M3BottomSheet).
        receiptBottomSheet = new M3BottomSheet();
        receiptBottomSheet.setVisible(false);
        StackPane.setAlignment(receiptBottomSheet, Pos.BOTTOM_CENTER);
        VBox receiptContent = new VBox(12);
        receiptContent.getStyleClass().add("receipt-paper-surface");
        receiptContent.setPadding(new Insets(20, 24, 20, 24));
        lblReceiptDetails = new Label(I18n.tr("payment.receipt.placeholder"));
        lblReceiptDetails.getStyleClass().add("body-medium");
        HBox receiptActions = new HBox(12);
        receiptActions.setAlignment(Pos.CENTER_RIGHT);
        M3Button previewBtn = new M3Button(I18n.tr("payment.action.preview"), ButtonVariant.FILLED);
        previewBtn.getStyleClass().add("m3-button-filled");
        previewBtn.setOnAction(e -> onShowReceiptClick());
        M3Button closeBtn = new M3Button(I18n.tr("payment.dialog.close"), ButtonVariant.OUTLINED);
        closeBtn.getStyleClass().add("m3-button-outlined");
        closeBtn.setOnAction(e -> onCloseReceiptClick());
        receiptActions.getChildren().addAll(previewBtn, closeBtn);
        receiptContent.getChildren().addAll(
                styledLabel(I18n.tr("payment.receipt.header"), "title-large"),
                lblReceiptDetails,
                receiptActions);
        receiptBottomSheet.setContent(receiptContent);

        // Content host so the real-data load can swap the workspace for loading/error states.
        workspaceView = workspaceSplit;
        contentHost = new StackPane(workspaceSplit);
        layout.setCenter(contentHost);

        viewRoot = new StackPane();
        viewRoot.getStyleClass().add("billing-root");
        viewRoot.getChildren().addAll(layout, receiptBottomSheet);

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
        return viewRoot;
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

    /** Builds one radio button inside the given group. */
    private static RadioButton radio(String text, ToggleGroup group, boolean selected) {
        RadioButton button = new RadioButton(text);
        button.setToggleGroup(group);
        button.setSelected(selected);
        return button;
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

    /**
     * Moves the floating digital-receipt drawer onto a real liquid glass surface (Apple iOS 26):
     * a REGULAR interactive {@link M3GlassPane} takes the sheet's exact place in the screen root
     * and the sheet becomes its content, so the drawer reads as Apple floating chrome over the
     * register. The sheet's opaque surface fill is cleared (Apple: no opaque backgrounds behind
     * glass) and the glass mirrors the sheet's visibility, which keeps every existing
     * {@code receiptBottomSheet.setVisible(...)} toggle, the snackbar and the dialog flows
     * byte-identical. Page cards (balance card, KPI cards, register table) deliberately stay
     * non-glass — glass is reserved for floating chrome, never page content.
     */
    private void applyReceiptSheetGlass() {
        wrapSheetInGlass(receiptBottomSheet, "Receipt sheet glass skipped: ");
    }

    /**
     * Re-parents the receipt sheet into a REGULAR interactive liquid glass pane that takes
     * over the sheet's position, constraints and visibility. Defensive by construction: any
     * failure leaves the plain sheet in place, because glass chrome must never break a screen.
     *
     * @param sheet the sheet node shown/hidden by the action handlers
     * @param errorPrefix stderr prefix identifying the caller in the log
     */
    private static void wrapSheetInGlass(Region sheet, String errorPrefix) {
        try {
            if (!(sheet.getParent() instanceof Pane parent)) {
                return;
            }
            int index = parent.getChildren().indexOf(sheet);
            if (index < 0) {
                return;
            }
            M3GlassPane glass = M3GlassPane.of(new GlassEffectParams()
                    .in(GlassShape.RECT, SHEET_GLASS_RADIUS)
                    .interactive());
            // Replace-then-reparent: the glass takes the sheet's slot first (so no child index
            // shifts underneath us), then the sheet moves into the glass's content box.
            parent.getChildren().set(index, glass);
            glass.setContent(sheet);
            // The sheet's own paint moves onto the glass (inline style outranks the
            // .m3-bottom-sheet / .m3-side-sheet stylesheet fill).
            sheet.setStyle("-fx-background-color: transparent;");
            // The view flow toggles the sheet node directly; the glass chrome mirrors it so the
            // existing show/hide handlers keep working unchanged.
            glass.visibleProperty().bind(sheet.visibleProperty());
            // Preserve the placement constraints (they live on the child node).
            if (StackPane.getAlignment(sheet) != null) {
                StackPane.setAlignment(glass, StackPane.getAlignment(sheet));
            }
            if (StackPane.getMargin(sheet) != null) {
                StackPane.setMargin(glass, StackPane.getMargin(sheet));
            }
            glass.setMaxSize(sheet.getMaxWidth(), sheet.getMaxHeight());
        } catch (Throwable t) {
            System.err.println(errorPrefix + t);
        }
    }

    /** Wires the ledger columns once; the fifth (off-width) column carries the payment id. */
    private void wireLedgerColumns() {
        paymentDataTable.getColumns().addAll(List.of(
                new M3DataTable.Column<>(I18n.tr("payment.column.date"), r -> rowField(r, 0), 88),
                new M3DataTable.Column<>(I18n.tr("payment.column.member"), r -> rowField(r, 1), 150),
                new M3DataTable.Column<>(I18n.tr("payment.column.method"), r -> rowField(r, 2), 90),
                new M3DataTable.Column<>(I18n.tr("payment.column.amount"), r -> rowField(r, 3), 80),
                new M3DataTable.Column<>(I18n.tr("payment.column.status"), r -> rowField(r, 4), 72)));
    }

    /** One pipe-separated ledger field (the hidden 5th field carries the payment id). */
    private static String rowField(String row, int index) {
        String[] parts = row.split("\\|", -1);
        return index < parts.length ? parts[index] : "";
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

        // Ledger rows, newest first; the payment id travels in the hidden 5th column.
        List<String> rows = new ArrayList<>();
        Map<String, Integer> rowIds = new HashMap<>();
        double revenueToday = 0;
        for (int i = payments.size() - 1; i >= 0; i--) {
            Payment payment = payments.get(i);
            String statusLabel = payment.isVoided()
                    ? I18n.tr("payment.status.voided") : I18n.tr("payment.status.paid");
            if (!payment.isVoided() && today.toString().equals(payment.getDate())) {
                revenueToday += payment.getAmount().doubleValue();
            }
            String row = orEmpty(payment.getDate()) + "|"
                    + customerNames.getOrDefault(payment.getCustomerId(),
                            I18n.tr("payment.customer.fallback", payment.getCustomerId())) + "|"
                    + (payment.getMethod() == null ? "-" : payment.getMethod().name()) + "|"
                    + String.format(Locale.ROOT, "%.2f",
                            payment.getAmount() == null ? 0 : payment.getAmount().doubleValue())
                    + "|" + statusLabel + "|" + payment.getId();
            rowIds.put(row, payment.getId());
            rows.add(row);
        }

        // Rule 6, mirrored from the CLI: unpaid = price - non-voided payments, per item,
        // across memberships, subscriptions and non-subscription sessions.
        double totalOutstanding = 0;
        for (Customer customer : customers) {
            totalOutstanding += computeOutstandingBalance(customer.getId(), payments,
                    memberships, subscriptions, sessions);
        }

        return new PaymentSnapshot(rows, rowIds, revenueToday, totalOutstanding);
    }

    /**
     * Rule 6 outstanding balance for one customer — mirrors the CLI's
     * {@code GymRulesHelper.computeOutstandingBalance}: non-CANCELLED memberships and
     * subscriptions owed their price minus non-voided payments; non-cancelled,
     * non-subscription-covered sessions with a positive price owed the same; voided payments
     * never count.
     */
    private static double computeOutstandingBalance(int customerId, List<Payment> payments,
                                                   List<Membership> memberships,
                                                   List<TrainerSubscription> subscriptions,
                                                   List<Session> sessions) {
        double total = 0;
        for (Membership membership : memberships) {
            if (membership.getCustomerId() != customerId
                    || membership.getStatus() == MembershipStatus.CANCELLED
                    || membership.getPrice() == null) {
                continue;
            }
            double owed = membership.getPrice().doubleValue()
                    - sumNonVoidedForItem(payments, "membership", membership.getId());
            total += Math.max(0, owed);
        }
        for (TrainerSubscription subscription : subscriptions) {
            if (subscription.getCustomerId() != customerId
                    || subscription.getStatus() == SubscriptionStatus.CANCELLED
                    || subscription.getRatePerPeriod() == null) {
                continue;
            }
            double owed = subscription.getRatePerPeriod().doubleValue()
                    - sumNonVoidedForItem(payments, "subscription", subscription.getId());
            total += Math.max(0, owed);
        }
        for (Session session : sessions) {
            if (session.getCustomerId() != customerId
                    || session.getSubscriptionId() != null
                    || session.getStatus() == SessionStatus.CANCELLED
                    || session.getPrice() == null
                    || session.getPrice().doubleValue() <= 0) {
                continue;
            }
            double owed = session.getPrice().doubleValue()
                    - sumNonVoidedForItem(payments, "session", session.getId());
            total += Math.max(0, owed);
        }
        return total;
    }

    /** Sums the non-voided payments linked to one item (rule 12 target types). */
    private static double sumNonVoidedForItem(List<Payment> payments, String type, int itemId) {
        double sum = 0;
        for (Payment payment : payments) {
            if (payment.isVoided()) {
                continue;
            }
            Integer target = switch (type) {
                case "membership" -> payment.getMembershipId();
                case "subscription" -> payment.getSubscriptionId();
                default -> payment.getSessionId();
            };
            if (target != null && target == itemId) {
                sum += payment.getAmount().doubleValue();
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
            double outstanding = membership.getPrice().doubleValue()
                    - sumNonVoidedForItem(payments, "membership", membership.getId());
            if (outstanding > 0.005) {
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
            double outstanding = subscription.getRatePerPeriod().doubleValue()
                    - sumNonVoidedForItem(payments, "subscription", subscription.getId());
            if (outstanding > 0.005) {
                unpaid.get("subscription").add(new UnpaidItem("subscription",
                        subscription.getId(), outstanding));
            }
        }
        for (Session session : sessions) {
            if (session.getCustomerId() != customerId
                    || session.getSubscriptionId() != null
                    || session.getStatus() == SessionStatus.CANCELLED
                    || session.getPrice() == null
                    || session.getPrice().doubleValue() <= 0) {
                continue;
            }
            double outstanding = session.getPrice().doubleValue()
                    - sumNonVoidedForItem(payments, "session", session.getId());
            if (outstanding > 0.005) {
                unpaid.get("session").add(new UnpaidItem("session",
                        session.getId(), outstanding));
            }
        }
        return unpaid;
    }

    /** Applies a finished snapshot: ledger rows and KPI values. */
    private void applySnapshot(PaymentSnapshot snapshot) {
        rowPaymentIds.clear();
        rowPaymentIds.putAll(snapshot.rowIds());
        paymentDataTable.getItems().setAll(snapshot.ledgerRows());
        statRevenueCard.setValue(String.format(Locale.ROOT, "$%,.2f",
                snapshot.revenueToday()));
        statUnpaidCard.setValue(String.format(Locale.ROOT, "$%,.2f",
                snapshot.totalOutstanding()));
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
            feedback.showSnackbar(I18n.tr("payment.snackbar.enterCustomer"));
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
                        return new Object[] {null, 0.0, new HashMap<String, List<UnpaidItem>>()};
                    }
                    List<Payment> payments = new PaymentDao().findAll();
                    List<Membership> memberships = new MembershipDao().findAll();
                    List<TrainerSubscription> subscriptions = new TrainerSubscriptionDao().findAll();
                    List<Session> sessions = new SessionDao().findAll();
                    double outstanding = computeOutstandingBalance(hit.getId(), payments,
                            memberships, subscriptions, sessions);
                    Map<String, List<UnpaidItem>> unpaid =
                            unpaidItemsFor(hit.getId(), payments, memberships, subscriptions, sessions);
                    return new Object[] {hit, outstanding, unpaid};
                },
                read -> {
                    Customer hit = (Customer) read[0];
                    double outstanding = (Double) read[1];
                    @SuppressWarnings("unchecked")
                    Map<String, List<UnpaidItem>> unpaid =
                            (Map<String, List<UnpaidItem>>) read[2];
                    if (hit == null) {
                        resolvedCustomer = null;
                        unpaidByType.clear();
                        lblCustomerName.setText(I18n.tr("payment.customer.notFound", query));
                        lblCustomerBalance.setText(I18n.tr("payment.balance.zero"));
                        feedback.showSnackbar(I18n.tr("payment.snackbar.noCustomer", query));
                        return;
                    }
                    resolvedCustomer = hit;
                    unpaidByType.clear();
                    unpaidByType.putAll(unpaid);
                    lblCustomerName.setText(I18n.tr("payment.customer.found", hit.getFullName(),
                            String.format("%04d", hit.getId())));
                    lblCustomerBalance.setText(I18n.tr("payment.balance.rule6",
                            String.format(Locale.ROOT, "%.2f", outstanding)));
                    feedback.showSnackbar(I18n.tr("payment.snackbar.balance", hit.getFullName(),
                            String.format(Locale.ROOT, "%.2f", outstanding)));
                },
                error -> feedback.showSnackbar(I18n.tr("payment.snackbar.lookupFailed",
                        error.getMessage())));
    }

    /**
     * Rule-12 record: the resolved customer's oldest unpaid item of the selected type is the
     * payment's single link (exactly one of membershipId/subscriptionId/sessionId), the amount
     * defaults to that item's outstanding, and the DAO surfaces any rule-12 customer-match
     * refusal verbatim.
     */
    public void onRecord() {
        if (resolvedCustomer == null) {
            feedback.showSnackbar(I18n.tr("payment.snackbar.needLookup"));
            return;
        }
        double amount = parseAmount(txtPaymentAmount.getText());
        if (amount <= 0) {
            txtPaymentAmount.setError(true);
            txtPaymentAmount.setSupportingText(I18n.tr("payment.amount.helperError"));
            feedback.showSnackbar(I18n.tr("payment.snackbar.fixAmount"));
            return;
        }
        txtPaymentAmount.setError(false);
        txtPaymentAmount.setSupportingText("");

        String type = selectedChargeItem();
        List<UnpaidItem> candidates = unpaidByType.getOrDefault(type, List.of());
        if (candidates.isEmpty()) {
            feedback.showSnackbar(I18n.tr("payment.snackbar.noUnpaid", chargeTypeLabel(type),
                    resolvedCustomer.getFullName()));
            return;
        }
        UnpaidItem item = candidates.get(0); // oldest unpaid item of the selected type
        PaymentMethod method = selectedMethod();

        Data.submit(
                () -> {
                    String receiptNo = nextReceiptNumber(new PaymentDao().findAll());
                    Payment payment = switch (type) {
                        case "membership" -> Payment.forMembership(resolvedCustomer.getId(),
                                item.itemId(), java.math.BigDecimal.valueOf(amount), method,
                                LocalDate.now().toString(), receiptNo);
                        case "subscription" -> Payment.forSubscription(resolvedCustomer.getId(),
                                item.itemId(), java.math.BigDecimal.valueOf(amount), method,
                                LocalDate.now().toString(), receiptNo);
                        default -> Payment.forSession(resolvedCustomer.getId(),
                                item.itemId(), java.math.BigDecimal.valueOf(amount), method,
                                LocalDate.now().toString(), receiptNo);
                    };
                    return new PaymentDao().insert(payment);
                },
                recorded -> {
                    feedback.showSnackbar(I18n.tr("payment.snackbar.recorded",
                            chargeTypeLabel(type), String.format(Locale.ROOT, "%.2f", amount),
                            method, resolvedCustomer.getFullName(), recorded.getReceiptNo()));
                    txtPaymentAmount.setText("");
                    resolvedCustomer = null;
                    unpaidByType.clear();
                    lblCustomerName.setText(I18n.tr("payment.customer.notSelected"));
                    lblCustomerBalance.setText(I18n.tr("payment.balance.zero"));
                    loadPayments();
                },
                error -> feedback.showSnackbar(I18n.tr("payment.snackbar.recordFailed", error.getMessage())));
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
        String row = voidTargetRow();
        if (row == null) {
            feedback.showSnackbar(I18n.tr("payment.snackbar.nothingToVoid"));
            return;
        }
        int paymentId = rowPaymentIds.getOrDefault(row, -1);
        if (paymentId < 0) {
            feedback.showSnackbar(I18n.tr("payment.snackbar.selectRow"));
            return;
        }
        String[] parts = row.split("\\|", -1);
        TextField reasonField = new TextField();
        reasonField.setPromptText(I18n.tr("payment.void.prompt"));
        M3Button cancel = M3Button.text(I18n.tr("payment.void.cancel"));
        M3Button voidButton = M3Button.text(I18n.tr("payment.action.voidPayment"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("payment.void.title"),
                new VBox(10,
                        new Label(I18n.tr("payment.void.body", parts[1], parts[2],
                                String.format(Locale.ROOT, "%.2f", parseAmount(parts[3])))),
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
                            throw new com.gym.exception.ValidationException(
                                    I18n.tr("payment.error.gone"));
                        }
                        if (current.isVoided()) {
                            throw new com.gym.exception.ValidationException(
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
                        feedback.showSnackbar(I18n.tr("payment.snackbar.voided",
                                voided.getReceiptNo(), String.format(Locale.ROOT, "%.2f",
                                        voided.getPreviousAmount() == null
                                                ? 0 : voided.getPreviousAmount().doubleValue())));
                        offerReplacementPayment(voided);
                        loadPayments();
                    },
                    error -> feedback.showSnackbar(I18n.tr("payment.snackbar.voidFailed", error.getMessage())));
        });
        feedback.showDialog(dialog);
    }

    /**
     * Rule 19: after a void, offers the same-item replacement payment so receipts reconcile;
     * the replacement links to the very same membership/subscription/session id.
     */
    private void offerReplacementPayment(Payment voided) {
        if (voided.getPreviousAmount() == null
                || voided.getPreviousAmount().doubleValue() <= 0) {
            return;
        }
        M3Button later = M3Button.text(I18n.tr("payment.dialog.notNow"));
        M3Button replace = M3Button.text(I18n.tr("payment.dialog.replace"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("payment.dialog.replaceTitle"),
                new Label(I18n.tr("payment.dialog.replaceBody", String.format(Locale.ROOT,
                        "%.2f", voided.getPreviousAmount().doubleValue()))),
                later, replace);
        dialog.setDefaultAction(replace::activate);
        later.setOnAction(e -> dialog.hide());
        replace.setOnAction(e -> {
            dialog.hide();
            Data.submit(
                    () -> {
                        String receiptNo = nextReceiptNumber(new PaymentDao().findAll());
                        Payment replacement = new Payment(0, voided.getCustomerId(),
                                voided.getMembershipId(), voided.getSubscriptionId(),
                                voided.getSessionId(), voided.getPreviousAmount(),
                                voided.getMethod(), LocalDate.now().toString(),
                                receiptNo, false);
                        return new PaymentDao().insert(replacement);
                    },
                    replacement -> {
                        feedback.showSnackbar(I18n.tr("payment.snackbar.replaced",
                                replacement.getReceiptNo()));
                        loadPayments();
                    },
                    error -> feedback.showSnackbar(I18n.tr("payment.snackbar.replaceFailed",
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
            feedback.showSnackbar(I18n.tr("payment.snackbar.enterReceipt"));
            return;
        }
        Data.submit(
                () -> {
                    Data.ensureReady();
                    return new PaymentDao().findByReceiptNo(query.toUpperCase(Locale.ROOT));
                },
                payment -> {
                    if (payment == null) {
                        feedback.showSnackbar(I18n.tr("payment.snackbar.noReceipt", query));
                        return;
                    }
                    showReceipt(payment);
                    feedback.showSnackbar(I18n.tr("payment.snackbar.receiptOpened", payment.getReceiptNo()));
                },
                error -> feedback.showSnackbar(I18n.tr("payment.snackbar.receiptFailed",
                        error.getMessage())));
    }

    public void onShowReceiptClick() {
        if (selectedPaymentRow == null) {
            feedback.showSnackbar(I18n.tr("payment.snackbar.selectRowOrReceipt"));
            return;
        }
        Integer paymentId = rowPaymentIds.get(selectedPaymentRow);
        if (paymentId == null) {
            feedback.showSnackbar(I18n.tr("payment.snackbar.selectRow"));
            return;
        }
        Data.submit(
                () -> new PaymentDao().findById(paymentId),
                payment -> {
                    if (payment == null) {
                        notice(I18n.tr("payment.snackbar.paymentGone"));
                        return;
                    }
                    showReceipt(payment);
                },
                error -> notice(I18n.tr("payment.snackbar.receiptLoadFailed", error.getMessage())));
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
            feedback.showSnackbar(I18n.tr("payment.snackbar.needLookupExact"));
            return;
        }
        String type = selectedChargeItem();
        List<UnpaidItem> candidates = unpaidByType.getOrDefault(type, List.of());
        double exact = candidates.isEmpty() ? 0 : candidates.get(0).outstanding();
        txtPaymentAmount.setText(String.format(Locale.ROOT, "%.2f", exact));
        txtPaymentAmount.setError(false);
        feedback.showSnackbar(I18n.tr("payment.snackbar.exactLoaded", chargeTypeLabel(type)));
    }

    /** Voids the payment row of the given member id (ledger lookup), if present. */
    public void onVoid(int paymentId) {
        for (String row : paymentDataTable.getItems()) {
            Integer id = rowPaymentIds.get(row);
            if (id != null && id == paymentId && !I18n.tr("payment.status.voided").equals(rowField(row, 4))) {
                selectedPaymentRow = row;
                onVoidClick();
                return;
            }
        }
        feedback.showSnackbar(I18n.tr("payment.snackbar.noVoidable", paymentId));
    }

    /**
     * Renders the real, itemized payment into the receipt sheet text (a thermal-copy preview:
     * receipt number, date, member, method, linked item, amount, status and void fields).
     */
    private String receiptText(Payment payment) {
        String method = payment.getMethod() == null ? "-" : payment.getMethod().name();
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
                .append(I18n.tr("payment.receipt.amount", String.format(Locale.ROOT, "%.2f",
                        payment.getAmount() == null ? 0 : payment.getAmount().doubleValue())))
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

    /** A headless-safe snackbar answer (the feedback layer attaches once a scene exists). */
    private void notice(String message) {
        feedback.showSnackbar(message);
    }

    /** The Void target: the activated ledger row, else the most recent voidable row. */
    private String voidTargetRow() {
        if (selectedPaymentRow != null && paymentDataTable.getItems().contains(selectedPaymentRow)
                && !I18n.tr("payment.status.voided").equals(rowField(selectedPaymentRow, 4))) {
            return selectedPaymentRow;
        }
        return paymentDataTable.getItems().stream()
                .filter(r -> !I18n.tr("payment.status.voided").equals(rowField(r, 4)))
                .findFirst().orElse(null);
    }

    private void selectPaymentRow(String row) {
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

    /** User-facing label of a rule-12 charge item type (snackbar copy). */
    private static String chargeTypeLabel(String type) {
        return switch (type) {
            case "subscription" -> I18n.tr("payment.type.subscription");
            case "session" -> I18n.tr("payment.type.session");
            default -> I18n.tr("payment.type.membership");
        };
    }

    /** Tolerant amount parsing ("45.00" -> 45.0; anything else -> -1). */
    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    private static double parseAmount(String raw) {
        try {
            return Double.parseDouble(raw == null ? "" : raw.trim());
        } catch (NumberFormatException e) {
            return -1;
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
