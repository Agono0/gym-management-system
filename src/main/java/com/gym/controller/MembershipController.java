package com.gym.controller;

import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.dao.PaymentDao;
import com.gym.model.Customer;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.PlanType;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.UiKit;
import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.card.CardVariant;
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
import io.m3fx.controls.glass.GlassEffectParams;
import io.m3fx.controls.glass.GlassShape;
import io.m3fx.controls.glass.M3GlassPane;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.IconButtonVariant;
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
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.RowConstraints;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Controller for Membership Plans & Subscription Tiers screen (ACT-17-MEMBERSHIP).
 *
 * <p>Data contract (DECISIONS.md 77/78, task C6): the tier carousel, agreement funnel, roster
 * and inspector run on real data through one {@link Data#loadAsync} snapshot (MembershipDao +
 * PaymentDao + CustomerDao). The lifecycle actions enforce rule 7 via
 * {@code MembershipDao.update} mirroring the CLI's arithmetic — freeze stores the day counter
 * (ACTIVE-only), unfreeze shifts the end date and clears the counter, renew extends the plan
 * window and a CANCELLED renewal is refused; cancel is destructive and confirms with rule
 * copy. Sell inserts a real agreement for an ACTIVE customer at the plan price. The funnel is
 * an honest agreement history (sold -> paid -> active -> yearly) computed from Membership +
 * Payment rows — no invented conversion numbers. Every DAO {@code ValidationException}
 * surfaces verbatim in a snackbar.
 *
 * <p>The node tree is built in {@link #buildView()} — the programmatic replacement for the
 * former membership.fxml: tier carousel, agreement funnel, membership roster, inspector sheet.
 */
public class MembershipController implements ScreenController {

    /**
     * Corner radius of the floating inspector sheet's liquid glass surface — the same 28px the
     * bottom-sheet stylesheet uses, so both floating sheets read as one glass language (Apple
     * chrome is consistently rounded; the 20px sheet padding keeps content clear of the corners).
     */
    private static final double SHEET_GLASS_RADIUS = 28;

    // ---- View fields (the former fx:id injections, now built by buildView) ----
    private StackPane viewRoot;
    private M3Carousel tierCarousel;
    private M3BarChart conversionFunnelChart;
    private M3DataTable<String> membershipDataTable;
    private M3TextField searchMemberField;
    private M3Chip chipExpiringFilter;
    private M3Button btnTopSell;
    private M3Card cardMonthly;
    private M3Card cardYearlyVip;
    private M3Card cardQuarterly;
    private M3Button btnRenewAction;
    private M3Button btnFreezeAction;
    private M3Button btnUnfreezeAction;
    private M3Button btnCancelAction;
    private M3SideSheet membershipDetailSheet;

    private final ObservableList<String> masterLedger = FXCollections.observableArrayList();
    /** Membership id of the row activated in the roster (the lifecycle target), or null. */
    private Integer selectedMembershipId;
    /** Rows of the current snapshot in table order; the id travels in column 5 of each row. */
    private final Map<String, Integer> rowMembershipIds = new HashMap<>();

    /** Content host around the workspace: swaps loading/error states around DAO loads. */
    private StackPane contentHost;
    /** The workspace node, restored after loading/error states. */
    private Node workspaceView;

    // ---- Responsive layout (width-class reflow, shared nodes — see applyMembershipLayout) ----
    /** Desktop split: agreement funnel and roster side by side (38/62 percent columns). */
    private GridPane splitGrid;
    /** Compact counterpart of the split: the SAME panes stacked full-width. Starts EMPTY. */
    private VBox splitStack;
    /** Desktop top row: title, spacer, search and the sell action share one line. */
    private HBox topRow;
    /** Compact counterpart of the top row: the SAME nodes stacked (title above controls). */
    private VBox topStack;
    /** The search/sell controls row of the compact top stack. */
    private HBox controlsRow;
    /** The wrapping title label, shared by both top-bar layouts. */
    private Label screenTitle;
    /** The desktop top row's grow spacer (moved back in on the expanded swap). */
    private Region topSpacer;
    /** The top app bar container (the row/stack swap target). */
    private VBox topBarBox;
    /** The scrollable workspace (the split grid/stack swap target). */
    private VBox workspace;
    /** Current window width class driving the top-bar and split swaps. */
    private WindowSizeClass membershipWidthClass = WindowSizeClass.EXPANDED;

    /** Hosts M3 snackbars and dialogs for this screen (attached to the scene root at runtime). */
    private final M3Overlay feedback = new M3Overlay();

    /** Labels of the inspector sheet, filled from the selected agreement. */
    private Label lblInspectorCustomer;
    private Label lblInspectorStatus;
    private Label lblInspectorFrozen;
    private Label lblInspectorDates;
    private Label lblInspectorOutstanding;

    /**
     * Builds the complete Membership Plans view and initializes all behavior. Same ordering
     * semantics the FXMLLoader used to provide: the node tree exists and every field is
     * assigned before the former {@code initialize()} work runs.
     */
    public MembershipController() {
        viewRoot = buildView();

        applyDetailSheetGlass();
        wireRosterColumns();
        wireFilterListeners();
        installFeedbackLayer(viewRoot);
        loadAgreements();

    // fx:id parity: every node the markup used to tag with fx:id keeps its JavaFX id, so
    // CSS #id selectors, Node.lookup("#..."), the cross-screen rail navigation
    // (findById("navCustomers") and friends) and the interaction tests keep working unchanged.
        tierCarousel.setId("tierCarousel");
        conversionFunnelChart.setId("conversionFunnelChart");
        membershipDataTable.setId("membershipDataTable");
        searchMemberField.setId("searchMemberField");
        chipExpiringFilter.setId("chipExpiringFilter");
        btnTopSell.setId("btnTopSell");
        cardMonthly.setId("cardMonthly");
        cardYearlyVip.setId("cardYearlyVip");
        cardQuarterly.setId("cardQuarterly");
        btnRenewAction.setId("btnRenewAction");
        btnFreezeAction.setId("btnFreezeAction");
        btnUnfreezeAction.setId("btnUnfreezeAction");
        btnCancelAction.setId("btnCancelAction");
        membershipDetailSheet.setId("membershipDetailSheet");
    }

    /**
     * Constructs the whole node tree (the programmatic replacement for membership.fxml) and
     * wires every handler.
     */
    private StackPane buildView() {
        BorderPane layout = new BorderPane();
        layout.getStyleClass().add("membership-base-pane");

        // Top app bar / command strip. Two layouts share the same nodes: the side-by-side row
        // at desktop widths and a stacked column at compact widths — swapped by the
        // width-class listener at the bottom of buildView. The title wraps so it never clips
        // mid-word at in-between widths (same pattern as the shell's per-class title).
        topBarBox = new VBox(8);
        topBarBox.getStyleClass().add("top-bar-container");
        topRow = new HBox(16);
        topRow.setAlignment(Pos.CENTER_LEFT);
        topRow.setPadding(new Insets(16, 24, 16, 24));
        screenTitle = styledLabel(I18n.tr("membership.title"), "title-large");
        screenTitle.setWrapText(true);
        searchMemberField = new M3TextField(I18n.tr("membership.search.prompt"),
                TextFieldVariant.FILLED);
        searchMemberField.setPrefWidth(280);
        searchMemberField.setMaxWidth(Double.MAX_VALUE);
        btnTopSell = new M3Button(I18n.tr("membership.action.sell"), ButtonVariant.FILLED);
        btnTopSell.getStyleClass().add("m3-button-filled");
        btnTopSell.setOnAction(e -> onSell());
        topSpacer = new Region();
        HBox.setHgrow(topSpacer, Priority.ALWAYS);
        topRow.getChildren().addAll(screenTitle, topSpacer, searchMemberField, btnTopSell);
        topStack = new VBox(12);
        controlsRow = new HBox(16);
        topBarBox.getChildren().add(topRow);
        layout.setTop(topBarBox);

        // Main workspace.
        workspace = new VBox(16);
        workspace.setPadding(new Insets(16, 20, 64, 20));

        // Tier cards carousel (rebuilt from the snapshot in applyTierCards).
        VBox tierSection = new VBox(8);
        tierSection.getChildren().add(styledLabel(I18n.tr("membership.tiers.header"), "label-small"));
        tierCarousel = new M3Carousel();
        // No explicit height cap: the carousel computes its height from the tier cards, and a
        // fixed 270 squeezed the 285px cards, which compressed the wrapped metric headline
        // back down to a single ellipsized line.
        tierCarousel.setPrefHeight(Region.USE_COMPUTED_SIZE);
        tierCarousel.getItems().addAll(
                monthlyCard(), yearlyVipCard(), quarterlyCard());
        tierSection.getChildren().add(tierCarousel);

        // Split section: agreement funnel & roster table. Row/column constraints carry no
        // rigid minimums — the roster table's own content height (its rows paint without a
        // viewport, so squeezing the table makes rows spill over the lifecycle bar below it)
        // decides the row height, and the workspace ScrollPane scrolls the rest.
        splitGrid = new GridPane(16, 16);
        VBox.setVgrow(splitGrid, Priority.ALWAYS);
        ColumnConstraints funnelColumn = new ColumnConstraints();
        funnelColumn.setPercentWidth(38);
        ColumnConstraints rosterColumn = new ColumnConstraints();
        rosterColumn.setPercentWidth(62);
        RowConstraints rowConstraint = new RowConstraints();
        rowConstraint.setVgrow(Priority.ALWAYS);
        splitGrid.getColumnConstraints().addAll(funnelColumn, rosterColumn);
        splitGrid.getRowConstraints().add(rowConstraint);

        // Compact counterpart of the split: the SAME panes stacked full-width. Starts EMPTY —
        // filling it here would steal the panes out of the desktop grid; applyMembershipLayout
        // moves the nodes on the first class swap.
        splitStack = new VBox(16);

        // Left column: agreement funnel.
        VBox funnelPane = new VBox(12);
        funnelPane.getStyleClass().add("card-surface");
        funnelPane.setPadding(new Insets(16));
        HBox funnelHeader = new HBox(8);
        funnelHeader.setAlignment(Pos.CENTER_LEFT);
        Region funnelSpacer = new Region();
        HBox.setHgrow(funnelSpacer, Priority.ALWAYS);
        Label funnelBadge = new Label(I18n.tr("membership.funnel.badge"));
        funnelBadge.getStyleClass().add("badge-featured");
        funnelHeader.getChildren().addAll(
                styledLabel(I18n.tr("membership.funnel.title"), "title-medium"),
                funnelSpacer,
                funnelBadge);
        conversionFunnelChart = new M3BarChart();
        VBox.setVgrow(conversionFunnelChart, Priority.ALWAYS);
        conversionFunnelChart.setMinHeight(350);
        conversionFunnelChart.setPrefHeight(390);
        funnelPane.getChildren().addAll(funnelHeader, conversionFunnelChart);

        // Right column: active memberships table & action toolbar. The lifecycle bar below
        // the table is RESERVED layout space — it never floats over the rows — so the table
        // is never squeezed below its content height (the workspace ScrollPane absorbs any
        // shortfall).
        VBox rosterPane = new VBox(12);
        rosterPane.getStyleClass().add("card-surface");
        rosterPane.setPadding(new Insets(16));
        HBox rosterHeader = new HBox(12);
        rosterHeader.setAlignment(Pos.CENTER_LEFT);
        Region rosterSpacer = new Region();
        HBox.setHgrow(rosterSpacer, Priority.ALWAYS);
        chipExpiringFilter = new M3Chip(I18n.tr("membership.filter.expiring"), ChipVariant.ASSIST);
        chipExpiringFilter.setSelected(false);
        rosterHeader.getChildren().addAll(
                styledLabel(I18n.tr("membership.roster.title"), "title-medium"),
                rosterSpacer,
                chipExpiringFilter);
        membershipDataTable = new M3DataTable<>();
        VBox.setVgrow(membershipDataTable, Priority.ALWAYS);
        // The lifecycle bar wraps instead of clipping: four buttons in one HBox pinned the
        // screen's minimum width past 600dp, and a squeezed HBox would clip the actions.
        FlowPane lifecycleBar = new FlowPane(10, 8);
        lifecycleBar.setAlignment(Pos.CENTER_RIGHT);
        btnRenewAction = new M3Button(I18n.tr("membership.action.renew"), ButtonVariant.TONAL);
        btnRenewAction.getStyleClass().add("m3-button-tonal");
        btnRenewAction.setOnAction(e -> onRenew());
        btnFreezeAction = new M3Button(I18n.tr("membership.action.freeze"), ButtonVariant.OUTLINED);
        btnFreezeAction.getStyleClass().add("m3-button-outlined");
        btnFreezeAction.setOnAction(e -> onFreeze());
        btnUnfreezeAction = new M3Button(I18n.tr("membership.action.unfreeze"), ButtonVariant.OUTLINED);
        btnUnfreezeAction.getStyleClass().add("m3-button-outlined");
        btnUnfreezeAction.setOnAction(e -> onUnfreeze());
        btnCancelAction = new M3Button(I18n.tr("membership.action.cancel"), ButtonVariant.TEXT);
        btnCancelAction.getStyleClass().add("m3-button-text-danger");
        btnCancelAction.setOnAction(e -> onCancel());
        lifecycleBar.getChildren().addAll(btnRenewAction, btnFreezeAction, btnUnfreezeAction, btnCancelAction);
        rosterPane.getChildren().addAll(rosterHeader, membershipDataTable, lifecycleBar);

        splitGrid.add(funnelPane, 0, 0);
        splitGrid.add(rosterPane, 1, 0);
        GridPane.setHgrow(rosterPane, Priority.ALWAYS);

        workspace.getChildren().addAll(tierSection, splitGrid);

        // Contextual inspector side sheet.
        membershipDetailSheet = new M3SideSheet();
        membershipDetailSheet.setVisible(false);
        StackPane.setAlignment(membershipDetailSheet, Pos.CENTER_RIGHT);
        membershipDetailSheet.setPrefWidth(380);
        VBox sheetContent = new VBox(16);
        sheetContent.setPadding(new Insets(20));
        HBox sheetHeader = new HBox();
        sheetHeader.setAlignment(Pos.CENTER_LEFT);
        Region sheetSpacer = new Region();
        HBox.setHgrow(sheetSpacer, Priority.ALWAYS);
        M3IconButton closeBtn = new M3IconButton(M3Icon.symbol("close"), IconButtonVariant.STANDARD);
        closeBtn.setAccessibleText(I18n.tr("membership.inspector.closeAccessible"));
        Tooltip.install(closeBtn, M3Tooltip.plain(I18n.tr("membership.inspector.closeTooltip")));
        closeBtn.setOnAction(e -> onCloseDetailSheet());
        sheetHeader.getChildren().addAll(
                styledLabel(I18n.tr("membership.inspector.title"), "headline-small"),
                sheetSpacer,
                closeBtn);
        VBox lifecycleSummary = new VBox(8);
        VBox.setVgrow(lifecycleSummary, Priority.ALWAYS);
        lblInspectorCustomer = styledLabel(I18n.tr("membership.inspector.customer", "-"), "body-medium");
        lblInspectorStatus = styledLabel(I18n.tr("membership.inspector.status", "-", "-"), "body-medium");
        lblInspectorFrozen = styledLabel(I18n.tr("membership.inspector.frozen", "-"), "body-medium");
        lblInspectorDates = styledLabel(I18n.tr("membership.inspector.dates", "-", "-"), "body-medium");
        lblInspectorOutstanding = styledLabel(I18n.tr("membership.inspector.outstanding", "-"), "body-medium");
        lifecycleSummary.getChildren().addAll(
                styledLabel(I18n.tr("membership.inspector.summaryHeader"), "label-small"),
                lblInspectorCustomer,
                lblInspectorStatus,
                lblInspectorFrozen,
                lblInspectorDates,
                lblInspectorOutstanding);
        sheetContent.getChildren().addAll(
                sheetHeader,
                styledLabel(I18n.tr("membership.inspector.subtitle"), "body-small"),
                new Separator(),
                lifecycleSummary);
        membershipDetailSheet.setContent(sheetContent);

        // The workspace lives in its own smooth vertical ScrollPane so the roster table is
        // never compressed below its content height (compressed rows spill past the table's
        // bounds and paint over the lifecycle bar) — the scroll absorbs any shortfall and the
        // action bar keeps its reserved space below the table.
        workspaceView = workspace;
        ScrollPane workspaceScroll = new ScrollPane(workspace);
        workspaceScroll.setFitToWidth(true);
        workspaceScroll.setFitToHeight(false);
        workspaceScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        workspaceScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        AppShellController.enableSmoothScrolling(workspaceScroll);
        contentHost = new StackPane(workspaceScroll);
        layout.setCenter(contentHost);

        viewRoot = new StackPane();
        viewRoot.getStyleClass().add("membership-root");
        viewRoot.getChildren().addAll(layout, membershipDetailSheet);

        // Width-class listener (library breakpoints, same pattern as the shell's
        // applyResponsiveChrome and the dashboard's applyDashboardLayout): swaps the top bar
        // and the funnel/roster split between the desktop and compact layouts. Deferred with
        // Platform.runLater so the children lists are never mutated re-entrantly mid-layout.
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
        return viewRoot;
    }

    /**
     * Applies the current width class to the top bar and the funnel/roster split by swapping
     * between two layouts that SHARE the same nodes: desktop widths keep the side-by-side
     * split and one-line top bar, compact widths stack the panes full-width and move the
     * title above the controls, because neither the 38/62 split nor the one-line bar can fit
     * a 600dp window without clipping. Idempotent fills, so repeated swaps are safe.
     */
    private void applyMembershipLayout() {
        boolean compact = membershipWidthClass == WindowSizeClass.COMPACT;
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

    /** The Monthly tier card (values applied from the snapshot in applyTierCards). */
    private M3Card monthlyCard() {
        cardMonthly = new M3Card(CardVariant.OUTLINED);
        cardMonthly.getStyleClass().add("tier-card-standard");
        cardMonthly.setPrefSize(310, 285);
        cardMonthly.setMaxHeight(Double.MAX_VALUE);
        cardMonthly.setPadding(new Insets(16));
        cardMonthly.setContent(new VBox(10));
        return cardMonthly;
    }

    /** The featured yearly tier card (values applied from the snapshot in applyTierCards). */
    private M3Card yearlyVipCard() {
        cardYearlyVip = new M3Card(CardVariant.ELEVATED);
        cardYearlyVip.getStyleClass().add("tier-card-vip");
        cardYearlyVip.setPrefSize(350, 285);
        cardYearlyVip.setMaxHeight(Double.MAX_VALUE);
        cardYearlyVip.setPadding(new Insets(16));
        cardYearlyVip.setContent(new VBox(10));
        return cardYearlyVip;
    }

    /** The quarterly tier card (values applied from the snapshot in applyTierCards). */
    private M3Card quarterlyCard() {
        cardQuarterly = new M3Card(CardVariant.OUTLINED);
        cardQuarterly.getStyleClass().add("tier-card-standard");
        cardQuarterly.setPrefSize(310, 285);
        cardQuarterly.setMaxHeight(Double.MAX_VALUE);
        cardQuarterly.setPadding(new Insets(16));
        cardQuarterly.setContent(new VBox(10));
        return cardQuarterly;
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
     * Moves the floating agreement-inspector side sheet onto a real liquid glass surface
     * (Apple iOS 26): a REGULAR interactive {@link M3GlassPane} takes the sheet's exact place in
     * the screen root and the sheet becomes its content, so the inspector reads as Apple floating
     * chrome over the ledger. The sheet's opaque surface fill is cleared (Apple: no opaque
     * backgrounds behind glass) and the glass mirrors the sheet's visibility, which keeps the
     * row-click reveal and the close handler working unchanged. The tier cards, funnel chart and
     * ledger table deliberately stay non-glass — glass is reserved for floating chrome, never
     * page content.
     */
    private void applyDetailSheetGlass() {
        wrapSheetInGlass(membershipDetailSheet, "Membership sheet glass skipped: ");
    }

    /**
     * Re-parents the inspector sheet into a REGULAR interactive liquid glass pane that takes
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

    /** Wires the roster columns once; the fifth (off-width) column carries the membership id. */
    private void wireRosterColumns() {
        // Widths sum to ~480px so the renewal dates render whole at the compact roster
        // card (the old 550px sum cut "2027-11-09" to "2027-11-" mid-value).
        membershipDataTable.getColumns().addAll(List.of(
                new M3DataTable.Column<>(I18n.tr("membership.column.member"), r -> rowField(r, 0), 170),
                new M3DataTable.Column<>(I18n.tr("membership.column.plan"), r -> rowField(r, 1), 100),
                new M3DataTable.Column<>(I18n.tr("membership.column.status"), r -> rowField(r, 2), 100),
                new M3DataTable.Column<>(I18n.tr("membership.column.renews"), r -> rowField(r, 3), 110)));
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
        Map<Integer, Double> paidByMembership = new HashMap<>();
        double paidRevenue = 0;
        for (com.gym.model.Payment payment : payments) {
            if (payment.isVoided() || payment.getMembershipId() == null) {
                continue;
            }
            paidByMembership.merge(payment.getMembershipId(),
                    payment.getAmount().doubleValue(), Double::sum);
            paidRevenue += payment.getAmount().doubleValue();
        }

        List<AgreementRow> rows = new ArrayList<>();
        Map<PlanType, Integer> soldPlans = new HashMap<>();
        Map<PlanType, Integer> activePlans = new HashMap<>();
        Map<PlanType, List<Double>> pricesByPlan = new HashMap<>();
        int paidCount = 0;
        int activeCount = 0;
        int yearlyActive = 0;
        for (Membership membership : memberships) {
            PlanType plan = membership.getPlan() == null ? PlanType.MONTHLY : membership.getPlan();
            soldPlans.merge(plan, 1, Integer::sum);
            double price = membership.getPrice() == null ? 0 : membership.getPrice().doubleValue();
            pricesByPlan.computeIfAbsent(plan, k -> new ArrayList<>()).add(price);
            double paid = paidByMembership.getOrDefault(membership.getId(), 0.0);
            if (paid > 0) {
                paidCount++;
            }
            boolean active = membership.getStatus() == MembershipStatus.ACTIVE
                    && membership.getEndDate() != null
                    && !LocalDate.parse(membership.getEndDate()).isBefore(today);
            if (active) {
                activeCount++;
                activePlans.merge(plan, 1, Integer::sum);
                if (plan == PlanType.YEARLY) {
                    yearlyActive++;
                }
            }
            rows.add(new AgreementRow(membership.getId(),
                    I18n.tr("membership.row.memberLabel",
                            customerNames.getOrDefault(membership.getCustomerId(),
                                    I18n.tr("membership.customerFallback", membership.getCustomerId())),
                            String.format("%04d", membership.getCustomerId())),
                    planLabel(plan), statusLabel(membership.getStatus(),
                            membership.getEndDate(), today),
                    membership.getEndDate() == null ? "-" : membership.getEndDate()));
        }

        Map<PlanType, Double> avgPriceByPlan = new HashMap<>();
        for (Map.Entry<PlanType, List<Double>> entry : pricesByPlan.entrySet()) {
            double sum = 0;
            for (double value : entry.getValue()) {
                sum += value;
            }
            avgPriceByPlan.put(entry.getKey(),
                    entry.getValue().isEmpty() ? 0 : sum / entry.getValue().size());
        }
        return new MembershipSnapshot(rows, soldPlans, activePlans, avgPriceByPlan,
                memberships.size(), paidCount, paidRevenue, activeCount, paidRevenue,
                yearlyActive, paidRevenue);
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

    /** Plan list prices (the tier-card anchors, used when selling a new agreement). */
    private static java.math.BigDecimal planPrice(PlanType plan) {
        return switch (plan == null ? PlanType.MONTHLY : plan) {
            case MONTHLY -> new java.math.BigDecimal("59.00");
            case QUARTERLY -> new java.math.BigDecimal("149.00");
            case YEARLY -> new java.math.BigDecimal("499.00");
        };
    }

    /** Plan window length in days (mirrors the CLI's rule-7 arithmetic). */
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
    private record AgreementRow(int membershipId, String memberLabel, String planLabel,
                                String statusLabel, String renewsLabel) {
    }

    private record MembershipSnapshot(List<AgreementRow> rows,
                                      Map<PlanType, Integer> soldPlans,
                                      Map<PlanType, Integer> activePlans,
                                      Map<PlanType, Double> avgPriceByPlan,
                                      int totalSold, int paidCount, double paidRevenue,
                                      int activeCount, double activeRevenue,
                                      int yearlyActive, double yearlyRevenue) {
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
        double avgPrice = snapshot.avgPriceByPlan().getOrDefault(plan, 0.0);
        // The metric is a value + caption pair: one long headline-medium string slivered
        // mid-amount on every tier card ("$60.00 average sold …" — the card skin does not
        // honor wrapped-content minimums), so the amount renders alone and the caption
        // carries the unit on its own line.
        Label headline = styledLabel(sold == 0 ? I18n.tr("membership.tier.noSales")
                : String.format(Locale.ROOT, "$%,.2f", avgPrice),
                "headline-medium");
        Region bodySpacer = new Region();
        VBox.setVgrow(bodySpacer, Priority.ALWAYS);
        M3Button sell = new M3Button(I18n.tr("membership.action.sellPlan", planLabel(plan)), ButtonVariant.OUTLINED);
        sell.getStyleClass().add("m3-button-outlined");
        sell.setMaxWidth(Double.MAX_VALUE);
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
            String tableRow = row.memberLabel() + "|" + row.planLabel() + "|"
                    + row.statusLabel() + "|" + row.renewsLabel() + "|"
                    + row.membershipId();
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
                    double outstanding = 0;
                    if (membership != null && membership.getPrice() != null) {
                        double paid = 0;
                        for (com.gym.model.Payment payment : new PaymentDao().findAll()) {
                            if (!payment.isVoided()
                                    && membership.getId() == payment.getMembershipId()) {
                                paid += payment.getAmount().doubleValue();
                            }
                        }
                        outstanding = Math.max(0,
                                membership.getPrice().doubleValue() - paid);
                    }
                    String customerName = null;
                    if (membership != null) {
                        Customer customer = new CustomerDao().findById(membership.getCustomerId());
                        customerName = customer == null ? null : customer.getFullName();
                    }
                    return new Object[] {membership, outstanding, customerName};
                },
                read -> {
                    Membership membership = (Membership) read[0];
                    double outstanding = (Double) read[1];
                    String customerName = (String) read[2];
                    if (membership == null) {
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
                    lblInspectorOutstanding.setText(I18n.tr("membership.inspector.outstandingRule",
                            String.format(Locale.ROOT, "$%,.2f", outstanding)));
                },
                error -> lblInspectorCustomer.setText(I18n.tr("membership.error.loadFailed",
                        error.getMessage())));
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
                int id = target.getId();
                PlanType plan = target.getPlan();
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
                            LocalDate baseDate = LocalDate.now();
                            if (current.getEndDate() != null
                                    && !current.getEndDate().isBlank()
                                    && !LocalDate.parse(current.getEndDate()).isBefore(baseDate)) {
                                baseDate = LocalDate.parse(current.getEndDate());
                            }
                            current.setEndDate(baseDate.plusDays(planDays(plan)).toString());
                            current.setStatus(MembershipStatus.ACTIVE);
                            new MembershipDao().update(current);
                            return current;
                        },
                        renewed -> {
                            feedback.showSnackbar(I18n.tr("membership.snackbar.renewed",
                                    renewed.getEndDate()));
                            loadAgreements();
                        },
                        error -> feedback.showSnackbar(I18n.tr("membership.snackbar.renewFailed",
                                error.getMessage())));
            });
            feedback.showDialog(dialog);
        } catch (Exception e) {
            // Bootstrap or lookup failures answer the same way as rule refusals: a snackbar
            // with the DAO's own message.
            feedback.showSnackbar(e.getMessage());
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
                            feedback.showSnackbar(I18n.tr("membership.snackbar.frozen", days));
                            loadAgreements();
                        },
                        error -> feedback.showSnackbar(I18n.tr("membership.snackbar.freezeFailed",
                                error.getMessage())));
            });
            feedback.showDialog(dialog);
        } catch (Exception e) {
            // Bootstrap or lookup failures answer the same way as rule refusals: a snackbar
            // with the DAO's own message.
            feedback.showSnackbar(e.getMessage());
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
                    () -> {
                        Membership current = new MembershipDao().findById(id);
                        if (current == null) {
                            throw new com.gym.exception.ValidationException(
                                    I18n.tr("membership.error.gone"));
                        }
                        if (current.getStatus() != MembershipStatus.FROZEN) {
                            throw new com.gym.exception.ValidationException(
                                    I18n.tr("membership.error.unfreezeState"));
                        }
                        LocalDate newEnd = LocalDate.parse(current.getEndDate())
                                .plusDays(current.getFrozenDays());
                        current.setEndDate(newEnd.toString());
                        current.setFrozenDays(0);
                        current.setStatus(MembershipStatus.ACTIVE);
                        new MembershipDao().update(current);
                        return current;
                    },
                    unfrozen -> {
                        feedback.showSnackbar(I18n.tr("membership.snackbar.unfrozen",
                                unfrozen.getEndDate()));
                        loadAgreements();
                    },
                    error -> feedback.showSnackbar(I18n.tr("membership.snackbar.unfreezeFailed",
                            error.getMessage())));
        } catch (Exception e) {
            // Bootstrap or lookup failures answer the same way as rule refusals: a snackbar
            // with the DAO's own message.
            feedback.showSnackbar(e.getMessage());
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
                            feedback.showSnackbar(I18n.tr("membership.snackbar.cancelled"));
                            loadAgreements();
                        },
                        error -> feedback.showSnackbar(I18n.tr("membership.snackbar.cancelFailed",
                                error.getMessage())));
            });
            feedback.showDialog(dialog);
        } catch (Exception e) {
            // Bootstrap or lookup failures answer the same way as rule refusals: a snackbar
            // with the DAO's own message.
            feedback.showSnackbar(e.getMessage());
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

    /** One menu entry per ACTIVE customer; continues to the plan picker when no plan is fixed. */
    private void openCustomerPickerMenu(PlanType fixedPlan) {
        Data.submit(
                () -> {
                    Data.ensureReady();
                    List<Customer> actives = new ArrayList<>();
                    for (Customer customer : new CustomerDao().findAll()) {
                        if (customer.getStatus() == com.gym.model.CustomerStatus.ACTIVE) {
                            actives.add(customer);
                        }
                    }
                    return actives;
                },
                actives -> {
                    M3Menu customerMenu = new M3Menu();
                    if (actives.isEmpty()) {
                        customerMenu.item(I18n.tr("membership.menu.noCustomers"), () -> { });
                    }
                    for (Customer customer : actives) {
                        if (fixedPlan != null) {
                            customerMenu.item(I18n.tr("membership.menu.customerPlan",
                                    customer.getFullName(), planLabel(fixedPlan)),
                                    () -> sellAgreement(customer.getId(), fixedPlan));
                        } else {
                            for (PlanType plan : PlanType.values()) {
                                customerMenu.item(I18n.tr("membership.menu.customerPlan",
                                        customer.getFullName(), planLabel(plan)),
                                        () -> sellAgreement(customer.getId(), plan));
                            }
                        }
                    }
                    showMenuBelow(btnTopSell, customerMenu, I18n.tr("membership.snackbar.sellWindow"));
                },
                error -> feedback.showSnackbar(I18n.tr("membership.snackbar.customersFailed", error.getMessage())));
    }

    /** Inserts the agreement at the plan price, starting today (rule 7 window). */
    private void sellAgreement(int customerId, PlanType plan) {
        Data.submit(
                () -> {
                    Membership membership = new Membership(0, customerId, plan,
                            planPrice(plan), LocalDate.now().toString(),
                            LocalDate.now().plusDays(planDays(plan)).toString(),
                            MembershipStatus.ACTIVE, 0);
                    return new MembershipDao().insert(membership);
                },
                sold -> {
                    feedback.showSnackbar(I18n.tr("membership.snackbar.sold", planLabel(sold.getPlan()),
                            sold.getCustomerId(), sold.getEndDate()));
                    loadAgreements();
                },
                error -> feedback.showSnackbar(I18n.tr("membership.snackbar.sellFailed",
                        error.getMessage())));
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
        feedback.showSnackbar(I18n.tr("membership.snackbar.freezeRange"));
        return null;
    }

    public void onCloseDetailSheet() {
        membershipDetailSheet.setVisible(false);
    }

    /** Shows an anchored menu; without a window (headless preview) it answers via snackbar. */
    private void showMenuBelow(Node anchor, M3Menu menu, String fallback) {
        if (anchor.getScene() == null || anchor.getScene().getWindow() == null) {
            feedback.showSnackbar(fallback);
            return;
        }
        menu.showBelow(anchor);
    }

    /**
     * Hosts the shared feedback overlay on the scene root while this screen is visible.
     * Attach/detach are deferred with {@link Platform#runLater(Runnable) Platform.runLater} so
     * the scene root children list is never mutated re-entrantly during a screen swap.
     */
    private void installFeedbackLayer(Node anchor) {
        anchor.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene != null && scene.getRoot() instanceof Pane root
                    && !root.getChildren().contains(feedback)) {
                root.getChildren().add(feedback);
            }
            if (oldScene != null && oldScene.getRoot() instanceof Pane oldRoot) {
                Platform.runLater(() -> oldRoot.getChildren().remove(feedback));
            }
        });
    }
}
