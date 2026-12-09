package com.gym.controller;

import com.gym.dao.AttendanceDao;
import com.gym.dao.CustomerDao;
import com.gym.dao.MembershipDao;
import com.gym.dao.TrainerDao;
import com.gym.model.Attendance;
import com.gym.model.Customer;
import com.gym.data.MemberLifecycle;
import com.gym.data.MemberStanding;
import com.gym.model.CustomerStatus;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.Trainer;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.UiKit;
import com.gym.util.PhoneUtil;
import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.data.M3DataTable;
import io.m3fx.controls.data.M3SpeedDial;
import io.m3fx.controls.data.M3StatCard;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.list.M3ListItem;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.M3Stylesheets;
import io.m3fx.controls.glass.GlassStyles;
import io.m3fx.controls.glass.M3GlassPane;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.controls.progress.M3LinearProgress;
import io.m3fx.controls.search.M3SearchBar;
import io.m3fx.controls.sheet.M3SideSheet;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.controls.textfield.TextFieldVariant;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.Clipboard;
import javafx.scene.input.DataFormat;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Controller for the Customer List Roster & Athlete Directory.
 * Conforms to docs/ui/members/CUSTOMER_LIST_UI.md Section 7 contract.
 *
 * <p>Data contract (DECISIONS.md 77/78): the roster is loaded from the real SQLite database
 * through {@code CustomerDao} on a background task via {@link Data#loadAsync} — no service
 * layer, no business rules in the UI; DAO {@code ValidationException} messages surface
 * verbatim in status messages. The KPI strip is computed from the same loaded rows, so it always
 * agrees with the table. Freeze/renew/assign (rules 6/7/15) and the profile flows are
 * Milestone-3 (C3) scope.
 *
 * <p>UX contract: the search bar and filter chips filter the live roster (so the table's
 * empty states are reachable), Add Member opens a real entry dialog backed by
 * {@code CustomerDao}, delete implements rule 4 (status change to INACTIVE) with Undo,
 * export copies a CSV to the clipboard with its header in the UI language and a leading UTF-8
 * BOM, and every answer surfaces through an {@link M3Overlay} status message.
 *
 * <p>Locale contract: the member number is formatted with {@link Locale#ROOT} so it keeps Latin
 * digits on an ar-EG machine, the join date is shown as a locale date instead of the stored ISO
 * string, and the Latin runs that sit inside Arabic copy (the member id and that date) are
 * wrapped in {@link I18n#isolate(String)} so the bidi algorithm cannot reorder them against the
 * surrounding words.
 *
 * <p>The node tree is loaded from {@code customer-list.fxml} (Scene Builder compatible) and
 * wired in {@link #wireView()}: app bar, KPI cards, search + filter chips, master table,
 * quick-peek side sheet, floating speed dial.
 */
public class CustomerListController implements ScreenController {

    /**
     * Row layout: id, name, phone, email, status, trainer, 8-wk activity %, joined, raw status,
     * db id, standing. The label in COL_STATUS is what the cell prints; COL_STANDING is what the
     * chips filter on, so a translated label can never break the filter.
     */
    private static final int COL_ID = 0;
    private static final int COL_NAME = 1;
    private static final int COL_PHONE = 2;
    private static final int COL_EMAIL = 3;
    private static final int COL_STATUS = 4;
    private static final int COL_TRAINER = 5;
    private static final int COL_ACTIVITY = 6;
    private static final int COL_JOINED = 7;
    private static final int COL_RAW_STATUS = 8;
    private static final int COL_CUSTOMER_ID = 9;
    private static final int COL_STANDING = 10;

    /** The activity column counts attendance weeks within this many past days. */
    private static final int ACTIVITY_WINDOW_DAYS = 56;

    /**
     * Byte order mark at the head of the exported CSV. Excel on Windows reads a BOM-less UTF-8
     * file as the local code page and turns Arabic names into mojibake; with the mark present it
     * detects UTF-8. Spreadsheet and text tools skip it, so the first cell stays readable.
     */
    private static final String CSV_BOM = "\uFEFF";

    // ---- View fields (injected from the screen FXML) ----
    @FXML private StackPane rootContainer;
    @FXML private BorderPane mainLayout;
    @FXML private M3TopAppBar topAppBar;
    @FXML private M3IconButton btnNavMenu;
    @FXML private M3Button btnExport;
    @FXML private M3IconButton btnHelp;
    @FXML private M3LinearProgress loadingBar;
    @FXML private M3StatCard cardTotalActive;
    @FXML private M3StatCard cardExpiringSoon;
    @FXML private M3StatCard cardSuspended;
    @FXML private M3StatCard cardNewThisMonth;
    @FXML private M3SearchBar searchBar;
    @FXML private M3Button btnAddMember;
    @FXML private M3Chip chipFilterAll;
    @FXML private M3Chip chipFilterActive;
    @FXML private M3Chip chipFilterSuspended;
    @FXML private M3Chip chipFilterFrozen;
    @FXML private M3Chip chipFilterInactive;
    @FXML private M3Chip chipFilterExpiring;
    /** Host of the master table; swaps to loading/empty/error states around DAO loads. */
    @FXML private StackPane contentHost;
    private final java.util.List<M3DataTable.Column<Object[]>> rosterColumns = new java.util.ArrayList<>();
    private final java.util.List<Double> rosterColumnWidths = new java.util.ArrayList<>();
    private final java.util.List<Boolean> rosterColumnOptional = new java.util.ArrayList<>();
    @FXML private M3DataTable<Object[]> customerTable;
    private TableColumn<Object[], ?> colId;
    private TableColumn<Object[], ?> colFullName;
    private TableColumn<Object[], ?> colPhone;
    private TableColumn<Object[], ?> colEmail;
    private TableColumn<Object[], ?> colStatus;
    private TableColumn<Object[], ?> colTrainer;
    private TableColumn<Object[], ?> colAttendanceSpark;
    private TableColumn<Object[], ?> colActions;
    @FXML private M3SideSheet sideSheetQuickPeek;
    @FXML private M3IconButton btnCloseSideSheet;
    @FXML private StackPane identityPassHost;
    @FXML private VBox biometricHudBox;
    @FXML private M3Button btnOpenFullProfile;
    @FXML private M3IconButton btnDeleteCustomer;
    @FXML private M3SpeedDial speedDial;

    /** Overlay host for status messages and dialogs, added to the screen root in code (no fx:id). */
    private M3Overlay overlay;
    /** Exclusive single-selection group behind the five filter chips. */
    private ToggleGroup filterGroup;
    /** The full roster loaded from CustomerDao; the table shows the chip/search-filtered subset. */
    private final List<Object[]> roster = new ArrayList<>();
    /** Row currently shown in the quick-peek side sheet, or {@code null}. */
    private Object[] selectedRow;

    /**
     * Builds the complete Member Roster view and initializes all behavior. Same ordering
     * semantics the FXMLLoader used to provide: the node tree exists and every field is
     * assigned before the former {@code initialize()} work runs.
     */
    public CustomerListController() {
        // Column declarations wired onto the M3DataTable in wireRosterColumns()
        // (M3DataTable.Column is not declarable in markup).
        colId = column(I18n.tr("roster.column.id"), 70);
        colFullName = column(I18n.tr("roster.column.name"), 220);
        colPhone = column(I18n.tr("roster.column.phone"), 140);
        colEmail = column(I18n.tr("roster.column.email"), 200);
        colStatus = column(I18n.tr("roster.column.status"), 120);
        colTrainer = column(I18n.tr("roster.column.trainer"), 160);
        colAttendanceSpark = column(I18n.tr("roster.column.activity"), 110);
        colActions = column(I18n.tr("roster.column.actions"), 120);

        rootContainer = FxmlSupport.load(this, "customer-list");
        wireView();
        overlay = UiKit.installFeedback(rootContainer);

        wireRosterColumns();
        mainLayout.widthProperty().addListener((observable, before, after) -> applyPeekLayout());
        keepFilterChipsExclusive();
        hideTableBuiltInSearch();
        hideSideSheet();
        wireSpeedDial();
        loadRoster();
    }

    /** One roster table column definition (header text + preferred width). */
    private static TableColumn<Object[], ?> column(String text, double prefWidth) {
        TableColumn<Object[], ?> col = new TableColumn<>(text);
        col.setPrefWidth(prefWidth);
        return col;
    }

    /**
     * Wires behavior onto the nodes loaded from {@code customer-list.fxml}: node ids, handlers
     * and the placeholder KPI values the first roster load replaces.
     */
    private void wireView() {
        rootContainer.setId("rootContainer");
        mainLayout.setId("mainLayout");
        topAppBar.setId("topAppBar");
        btnNavMenu.setId("btnNavMenu");
        btnExport.setId("btnExport");
        btnHelp.setId("btnHelp");
        loadingBar.setId("loadingBar");
        cardTotalActive.setId("cardTotalActive");
        cardExpiringSoon.setId("cardExpiringSoon");
        cardSuspended.setId("cardSuspended");
        cardNewThisMonth.setId("cardNewThisMonth");
        searchBar.setId("searchBar");
        javafx.scene.Node searchInput = searchBar.lookup(".m3-search-input");
        if (searchInput instanceof javafx.scene.control.TextField tf) {
            tf.setPromptText(I18n.tr("roster.search.prompt"));
        }
        btnAddMember.setId("btnAddMember");
        chipFilterAll.setId("chipFilterAll");
        chipFilterActive.setId("chipFilterActive");
        chipFilterSuspended.setId("chipFilterSuspended");
        chipFilterInactive.setId("chipFilterInactive");
        chipFilterExpiring.setId("chipFilterExpiring");
        customerTable.setId("customerTable");
        contentHost.setId("contentHost");
        colId.setId("colId");
        colFullName.setId("colFullName");
        colPhone.setId("colPhone");
        colEmail.setId("colEmail");
        colStatus.setId("colStatus");
        colTrainer.setId("colTrainer");
        colAttendanceSpark.setId("colAttendanceSpark");
        colActions.setId("colActions");
        sideSheetQuickPeek.setId("sideSheetQuickPeek");
        btnCloseSideSheet.setId("btnCloseSideSheet");
        identityPassHost.setId("holographicPassCard");
        biometricHudBox.setId("biometricHudBox");
        btnOpenFullProfile.setId("btnOpenFullProfile");
        btnDeleteCustomer.setId("btnDeleteCustomer");
        speedDial.setId("speedDial");
        for (M3StatCard card : List.of(cardTotalActive, cardExpiringSoon, cardSuspended, cardNewThisMonth)) {
            card.setValue("-");
        }
        btnNavMenu.setOnAction(e -> onToggleNavRail());
        btnExport.setOnAction(e -> onExportData());
        btnHelp.setOnAction(e -> onShowHelp());
        searchBar.setOnKeyReleased(e -> onSearch());
        btnAddMember.setOnAction(e -> onAdd());
        for (M3Chip chip : List.of(chipFilterAll, chipFilterActive, chipFilterSuspended,
                chipFilterInactive, chipFilterExpiring)) {
            chip.setOnAction(e -> onFilterChanged());
        }
        btnCloseSideSheet.setOnAction(e -> onCloseSideSheet());
        btnOpenFullProfile.setOnAction(e -> onOpenSelectedProfile());
        btnDeleteCustomer.setOnAction(e -> onDeleteSelectedCustomer());
    }

    @Override
    public Parent getRoot() {
        return rootContainer;
    }

    // ------------------------------------------------------------------
    // Event handlers (answers for every visible action)
    // ------------------------------------------------------------------

    /** Opens a small in-screen menu: jump to the search box or clear search + filters. */
    public void onToggleNavRail() {
        M3Menu menu = new M3Menu();
        menu.item(I18n.tr("roster.menu.focusSearch"), searchBar::requestFocus);
        menu.item(I18n.tr("roster.menu.clearFilters"), this::clearSearchAndFilters);
        showMenuBelow(btnNavMenu, menu, I18n.tr("roster.status.searchTip"));
    }

    /** Exports the visible roster rows as CSV to the clipboard and confirms the count. */
    public void onExportData() {
        List<Object[]> visible = customerTable.getItems();
        if (visible.isEmpty()) {
            overlay.showStatus(I18n.tr("roster.status.nothingToExport"));
            return;
        }
        StringBuilder csv = new StringBuilder(CSV_BOM).append(csvHeader());
        for (Object[] row : visible) {
            csv.append(csvField(row[COL_ID])).append(',')
                    .append(csvField(row[COL_NAME])).append(',')
                    .append(csvField(row[COL_PHONE])).append(',')
                    .append(csvField(row[COL_EMAIL])).append(',')
                    .append(csvField(row[COL_STATUS])).append(',')
                    .append(csvField(row[COL_TRAINER])).append(',')
                    .append(csvField(row[COL_ACTIVITY] + "%")).append(',')
                    .append(csvField(row[COL_JOINED])).append('\n');
        }
        try {
            Clipboard.getSystemClipboard()
                    .setContent(Map.of(DataFormat.PLAIN_TEXT, csv.toString()));
            overlay.showStatus(I18n.countCopy("roster.status.exported.one",
                    "roster.status.exported.few", "roster.status.exported", visible.size()));
        } catch (RuntimeException clipboardUnavailable) {
            overlay.showStatus(I18n.tr("roster.status.clipboardUnavailable"));
        }
    }

    /** Quotes one CSV cell (RFC 4180): a name or email with a comma used to split columns. */
    private static String csvField(Object value) {
        return '"' + String.valueOf(value).replace("\"", "\"\"") + '"';
    }

    /**
     * The CSV header line, built from the same bundle keys as the table headers so the export
     * follows the UI language instead of shipping English column names in an Arabic app. The
     * join-date column reuses {@code roster.peek.sinceTitle}, the app's own label for that field,
     * because the bundles are serial and held by another lane.
     * Package-private for {@code CustomerListLocaleTest}.
     */
    static String csvHeader() {
        return String.join(",",
                csvField(I18n.tr("roster.column.id")),
                csvField(I18n.tr("roster.column.name")),
                csvField(I18n.tr("roster.column.phone")),
                csvField(I18n.tr("roster.column.email")),
                csvField(I18n.tr("roster.column.status")),
                csvField(I18n.tr("roster.column.trainer")),
                csvField(I18n.tr("roster.column.activity")),
                csvField(I18n.tr("roster.peek.sinceTitle")))
                + '\n';
    }

    /**
     * The zero-padded member number behind the display id, pinned to Latin digits with
     * {@link Locale#ROOT}: the default locale prints Arabic-Indic digits under ar-EG, which would
     * give the same member a different id depending on the machine it runs on.
     * Package-private for {@code CustomerListLocaleTest}.
     */
    static String memberNumber(int customerId) {
        return String.format(Locale.ROOT, "%04d", customerId);
    }

    /**
     * A stored {@code yyyy-MM-dd} join date as the app shows dates elsewhere: a locale month name,
     * never the raw ISO string. Text that is not a date is returned unchanged, so a legacy or
     * empty value cannot blank the line.
     * Package-private for {@code CustomerListLocaleTest}.
     */
    static String joinedForDisplay(Object raw) {
        String text = raw == null ? "" : String.valueOf(raw).trim();
        if (text.isEmpty()) {
            return "";
        }
        try {
            return LocalDate.parse(text)
                    .format(DateTimeFormatter.ofPattern("MMM dd, yyyy", I18n.locale()));
        } catch (DateTimeParseException notADate) {
            return text;
        }
    }

    /** Explains the roster screen in a dismissible dialog (real content, not a stub). */
    public void onShowHelp() {
        M3Button gotIt = M3Button.text(I18n.tr("roster.help.confirm"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("roster.help.title"), helpContent(), gotIt);
        gotIt.setOnAction(e -> dialog.hide());
        dialog.setDefaultAction(gotIt::activate);
        overlay.showDialog(dialog);
    }

    /** Live search: combines the query with the active filter chip and re-renders. */
    public void onSearch() {
        applyRosterView();
    }

    /**
     * Opens the Add Member dialog; confirming inserts a real customer through
     * {@code CustomerDao} on a background task ({@link Data#submit}). The inline checks
     * mirror the DAO's rules for instant field feedback; a DAO {@code ValidationException}
     * surfaces verbatim in a status message and the dialog stays open so the values can be fixed.
     */
    public void onAdd() {
        M3TextField nameField = new M3TextField(I18n.tr("roster.add.name"), TextFieldVariant.OUTLINED);
        M3TextField phoneField = new M3TextField(I18n.tr("roster.add.phone"), TextFieldVariant.OUTLINED);
        phoneField.setSupportingText(I18n.tr("roster.add.phoneHelper"));
        M3TextField emergencyNameField = new M3TextField(I18n.tr("roster.add.emergencyName"), TextFieldVariant.OUTLINED);
        M3TextField emergencyPhoneField = new M3TextField(I18n.tr("roster.add.emergencyPhone"), TextFieldVariant.OUTLINED);
        emergencyPhoneField.setSupportingText(I18n.tr("roster.add.phoneHelper"));
        Label hint = new Label(I18n.tr("roster.add.hint"));
        hint.setWrapText(true);

        M3Button cancel = M3Button.text(I18n.tr("roster.dialog.cancel"));
        M3Button add = M3Button.text(I18n.tr("roster.action.add"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("roster.add.title"), new VBox(10,
                UiKit.formRow(I18n.tr("roster.add.row.member"), nameField),
                UiKit.formRow(I18n.tr("roster.add.row.phone"), phoneField),
                UiKit.formRow(I18n.tr("roster.add.row.emergency"), emergencyNameField),
                UiKit.formRow(I18n.tr("roster.add.row.contactNo"), emergencyPhoneField),
                hint),
                cancel, add);
        dialog.setDefaultAction(add::activate);
        add.setOnAction(e -> {
            String name = nameField.getText().trim();
            String phone = phoneField.getText().trim();
            String emergencyName = emergencyNameField.getText().trim();
            String emergencyPhone = emergencyPhoneField.getText().trim();
            boolean nameOk = !name.isEmpty();
            boolean phoneOk = PhoneUtil.isValid(phone);
            boolean emergencyNameOk = !emergencyName.isEmpty();
            boolean emergencyPhoneOk = PhoneUtil.isValid(emergencyPhone);
            nameField.setError(!nameOk);
            phoneField.setError(!phoneOk);
            emergencyNameField.setError(!emergencyNameOk);
            emergencyPhoneField.setError(!emergencyPhoneOk);
            if (!nameOk || !phoneOk || !emergencyNameOk || !emergencyPhoneOk) {
                return;
            }
            CustomerDao customerDao = new CustomerDao();
            Data.submit(
                    () -> customerDao.insert(new Customer(0, name, phone, "", "", "", "",
                            emergencyName, emergencyPhone, CustomerStatus.ACTIVE,
                            LocalDate.now().toString(), null)),
                    inserted -> {
                        dialog.hide();
                        chipFilterAll.setSelected(true);
                        loadRoster();
                        overlay.showStatus(I18n.tr("roster.status.added",
                                inserted.getFullName(), memberNumber(inserted.getId())));
                    },
                    error -> overlay.showStatus(
                            I18n.tr("roster.status.addFailed", error.getMessage())));
        });
        cancel.setOnAction(e -> dialog.hide());
        overlay.showDialog(dialog);
    }

    /** Applies the selected filter chip (exactly one active) to the roster view. */
    public void onFilterChanged() {
        applyRosterView();
    }

    /** Hides the quick-peek side sheet. */
    public void onCloseSideSheet() {
        hideSideSheet();
    }

    /**
     * Navigates the shell to the athlete's full dossier (customer-profile): fires the pinned
     * {@code navCustomers} rail destination on the way, exactly like a rail click, and passes
     * the selected member identity so {@link CustomerProfileController} prefills the name. The
     * quick-peek side sheet stays the answer for the peek action (row click / row icon).
     * Standalone previews and tests without the owning shell answer with a status message.
     */
    public void onOpenSelectedProfile() {
        if (selectedRow == null) {
            overlay.showStatus(I18n.tr("roster.status.selectRow"));
            return;
        }
        String name = String.valueOf(selectedRow[COL_NAME]);
        String memberId = String.valueOf(selectedRow[COL_ID]);
        AppShellController shell = shellFromScene();
        if (shell != null) {
            shell.openScreenViaRail("navCustomers", Screen.CUSTOMER_PROFILE, controller -> {
                if (controller instanceof CustomerProfileController profile) {
                    profile.showMember(name, memberId);
                }
            });
            return;
        }
        overlay.showStatus(I18n.tr("roster.status.profileWindow", name,
                I18n.isolate(memberId)));
    }

    /**
     * The owning shell controller, published in the scene-root properties by
     * {@link AppShellController} ({@code AppShellController.SHELL_CONTROLLER_KEY}); null in
     * standalone previews and tests.
     */
    private AppShellController shellFromScene() {
        if (rootContainer.getScene() == null
                || !(rootContainer.getScene().getRoot() instanceof javafx.scene.Parent sceneRoot)) {
            return null;
        }
        Object shell = sceneRoot.getProperties().get(AppShellController.SHELL_CONTROLLER_KEY);
        return shell instanceof AppShellController controller ? controller : null;
    }

    /** Two-step delete of the selected athlete with an Undo status message answer. */
    public void onDeleteSelectedCustomer() {
        deleteRow(selectedRow);
    }

    // ------------------------------------------------------------------
    // Roster loading (CustomerDao on a background task), columns, filtering
    // ------------------------------------------------------------------

    /**
     * Loads the roster from the database on a background task: the bootstrap
     * ({@link Data#ensureReady()}), the four queries and the row assembly run off the FX
     * thread; the result lands in {@link #roster} and the KPI strip on the FX thread. Shows
     * {@link UiKit#loadingState()} while running, {@link UiKit#emptyState()} when the database
     * has no customers and {@link UiKit#errorState()} with retry on failure.
     */
    private void loadRoster() {
        Data.loadAsync(contentHost,
            () -> {
                Data.ensureReady();
                List<Customer> customers = new CustomerDao().findAll();
                List<Membership> memberships = new MembershipDao().findAll();
                loadedCounts = MemberLifecycle.standingCounts(customers, memberships,
                        LocalDate.now());
                return buildRows(customers, new TrainerDao().findAll(),
                        memberships, new AttendanceDao().findAll());
            },
            rows -> {
                roster.clear();
                roster.addAll(rows);
                contentHost.getChildren().setAll(roster.isEmpty()
                        ? UiKit.emptyState(I18n.tr("roster.empty.title"),
                                I18n.tr("roster.action.add"), this::onAdd)
                        : customerTable);
                applyKpis();
                fillSearchSuggestions();
                applyRosterView();
            },
            error -> contentHost.getChildren().setAll(UiKit.errorState(
                    error.getMessage() == null ? error.toString() : error.getMessage(),
                    this::loadRoster)));
    }

    /**
     * Assembles the table rows off the FX thread (no JavaFX types touched here).
     * Presentation-only derivations, owned by C3 to revisit: display status "Expiring" means
     * an ACTIVE customer whose latest ACTIVE membership ends within {@link com.gym.data.MemberStanding}
     * days; "8-Wk Activity %" is the share of the past 8 weeks (of 8) with at least one
     * attendance check-in. These are UI metrics, not business rules.
     */
    private static List<Object[]> buildRows(List<Customer> customers, List<Trainer> trainers,
                                            List<Membership> memberships,
                                            List<Attendance> attendance) {
        LocalDate today = LocalDate.now();
        Map<Integer, String> trainerNames = new HashMap<>();
        for (Trainer trainer : trainers) {
            trainerNames.put(trainer.getId(), trainer.getFullName());
        }
        // Every agreement, not only the running ones: a cancelled or lapsed agreement is what
        // tells the desk a member's standing, and the list used to throw those rows away here.
        Map<Integer, List<Membership>> agreements = new HashMap<>();
        for (Membership membership : memberships) {
            agreements.computeIfAbsent(membership.getCustomerId(), id -> new ArrayList<>())
                    .add(membership);
        }
        Map<Integer, Set<Integer>> attendanceWeeks = new HashMap<>();
        for (Attendance record : attendance) {
            long daysAgo = ChronoUnit.DAYS.between(LocalDate.parse(record.getDate()), today);
            if (daysAgo < 0 || daysAgo >= ACTIVITY_WINDOW_DAYS) {
                continue;
            }
            attendanceWeeks.computeIfAbsent(record.getCustomerId(), id -> new HashSet<>())
                    .add((int) (daysAgo / 7));
        }

        List<Object[]> rows = new ArrayList<>();
        for (Customer customer : customers) {
            CustomerStatus rawStatus = customer.getStatus() == null
                    ? CustomerStatus.ACTIVE : customer.getStatus();
            // One standing, read from the member row and every agreement, so this cell cannot
            // disagree with the plan the desk just froze, renewed or cancelled.
            MemberStanding standing = MemberStanding.of(rawStatus,
                    agreements.get(customer.getId()), today);
            String displayStatus = I18n.tr(standing.i18nKey());
            String trainerName = customer.getTrainerId() == null
                    ? I18n.tr("roster.coach.unassigned")
                    : trainerNames.getOrDefault(customer.getTrainerId(),
                            I18n.tr("roster.coach.fallback", customer.getTrainerId()));
            Set<Integer> weeks = attendanceWeeks.get(customer.getId());
            int activityPct = weeks == null ? 0
                    : Math.min(100, weeks.size() * 100 / (ACTIVITY_WINDOW_DAYS / 7));

            rows.add(new Object[] {
                    "M-" + memberNumber(customer.getId()),
                    customer.getFullName(),
                    customer.getPhone(),
                    customer.getEmail() == null ? "" : customer.getEmail(),
                    displayStatus,
                    trainerName,
                    activityPct,
                    customer.getJoinDate() == null ? "" : customer.getJoinDate(),
                    rawStatus,
                    customer.getId(),
                    standing});
        }
        return rows;
    }

    private MemberLifecycle.StandingCounts loadedCounts = new MemberLifecycle.StandingCounts(0, 0, 0);

    private void applyKpis() {
        int newThisMonth = 0;
        LocalDate today = LocalDate.now();
        String monthPrefix = today.getYear() + "-"
                + String.format(Locale.ROOT, "%02d", today.getMonthValue());
        for (Object[] row : roster) {
            if (String.valueOf(row[COL_JOINED]).startsWith(monthPrefix)) {
                newThisMonth++;
            }
        }
        cardTotalActive.setValue(String.valueOf(loadedCounts.active()));
        cardTotalActive.setDeltaText(rosterActiveDeltaCopy(roster.size()));
        cardExpiringSoon.setValue(String.valueOf(loadedCounts.expiring()));
        cardSuspended.setValue(String.valueOf(loadedCounts.suspended()));
        cardNewThisMonth.setValue(String.valueOf(newThisMonth));
        cardNewThisMonth.setDeltaText(I18n.tr("roster.kpi.new.deltaFull",
                today.getMonth().getDisplayName(TextStyle.SHORT, I18n.locale())));
    }

    static String rosterActiveDeltaCopy(int members) {
        return I18n.countCopy("roster.kpi.active.deltaFull.one",
                "roster.kpi.active.deltaFull.few", "roster.kpi.active.deltaFull", members);
    }

    /**
     * Maps the column definitions (header text + preferred width) onto the M3DataTable with
     * real per-column extractors, a status badge cell and per-row actions.
     */
    private void wireRosterColumns() {
        M3DataTable.Column<Object[]> idColumn = new M3DataTable.Column<>(
                colId.getText(), row -> (String) row[COL_ID], colId.getPrefWidth());
        M3DataTable.Column<Object[]> nameColumn = new M3DataTable.Column<>(
                colFullName.getText(), row -> (String) row[COL_NAME], colFullName.getPrefWidth());
        M3DataTable.Column<Object[]> phoneColumn = new M3DataTable.Column<>(
                colPhone.getText(), row -> (String) row[COL_PHONE], colPhone.getPrefWidth());
        M3DataTable.Column<Object[]> emailColumn = new M3DataTable.Column<>(
                colEmail.getText(), row -> (String) row[COL_EMAIL], colEmail.getPrefWidth());
        M3DataTable.Column<Object[]> statusColumn = new M3DataTable.Column<>(
                colStatus.getText(), row -> (String) row[COL_STATUS], colStatus.getPrefWidth());
        statusColumn.withCellFactory((row, value) -> statusBadge(value));
        M3DataTable.Column<Object[]> trainerColumn = new M3DataTable.Column<>(
                colTrainer.getText(), row -> (String) row[COL_TRAINER], colTrainer.getPrefWidth());
        M3DataTable.Column<Object[]> activityColumn = new M3DataTable.Column<>(
                colAttendanceSpark.getText(),
                row -> String.valueOf(row[COL_ACTIVITY]) + "%", colAttendanceSpark.getPrefWidth());
        M3DataTable.Column<Object[]> actionsColumn = new M3DataTable.Column<>(
                colActions.getText(), row -> "", colActions.getPrefWidth());
        actionsColumn.withCellFactory((row, value) -> rowActions(row));

        rosterColumns.clear();
        rosterColumnWidths.clear();
        rosterColumnOptional.clear();
        addRosterColumn(idColumn, colId.getPrefWidth(), true);
        addRosterColumn(nameColumn, colFullName.getPrefWidth(), false);
        addRosterColumn(phoneColumn, colPhone.getPrefWidth(), false);
        addRosterColumn(emailColumn, colEmail.getPrefWidth(), true);
        addRosterColumn(statusColumn, colStatus.getPrefWidth(), false);
        addRosterColumn(trainerColumn, colTrainer.getPrefWidth(), true);
        addRosterColumn(activityColumn, colAttendanceSpark.getPrefWidth(), true);
        addRosterColumn(actionsColumn, colActions.getPrefWidth(), false);

        applyRosterColumns(rosterRoom());

        // Row activation opens the quick-peek side sheet (click or Enter/Space).
        customerTable.setOnRowAction(this::openSideSheet);
    }

    private void addRosterColumn(M3DataTable.Column<Object[]> column, double width, boolean optional) {
        rosterColumns.add(column);
        rosterColumnWidths.add(width);
        rosterColumnOptional.add(optional);
    }

    private void applyRosterColumns(double available) {
        if (rosterColumns.isEmpty() || available <= 0) {
            return;
        }
        int tail = rosterColumns.size() - 1;
        double required = 0;
        for (int index = 0; index < rosterColumns.size(); index++) {
            if (!rosterColumnOptional.get(index)) {
                required += rosterColumnWidths.get(index);
            }
        }
        double spare = available - required - 20;
        java.util.List<M3DataTable.Column<Object[]>> keep = new java.util.ArrayList<>();
        for (int index = 0; index < tail; index++) {
            if (rosterColumnOptional.get(index)) {
                double width = rosterColumnWidths.get(index);
                if (width > spare) {
                    continue;
                }
                spare -= width;
            }
            keep.add(rosterColumns.get(index));
        }
        keep.add(rosterColumns.get(tail));
        if (!keep.equals(customerTable.getColumns())) {
            customerTable.getColumns().setAll(keep);
        }
    }

    /** Puts the five filter chips in one ToggleGroup so exactly one filter is active at a time. */
    private void keepFilterChipsExclusive() {
        filterGroup = new ToggleGroup();
        filterGroup.getToggles().addAll(chipFilterAll, chipFilterActive, chipFilterSuspended,
                chipFilterFrozen, chipFilterInactive, chipFilterExpiring);
    }

    /** The table ships its own search field; this screen drives filtering from the app bar one. */
    private void hideTableBuiltInSearch() {
        customerTable.getChildren().removeIf(node -> node instanceof M3SearchBar);
    }

    /** Search suggestions: athlete names from the loaded roster for quick jump-in. */
    private void fillSearchSuggestions() {
        searchBar.getSuggestions().clear();
        for (Object[] row : roster) {
            searchBar.getSuggestions().add((String) row[COL_NAME]);
        }
    }

    /** Applies the active chip filter + search query to the visible table rows. */
    private void applyRosterView() {
        String query = searchBar.getQuery() == null ? "" : searchBar.getQuery().toLowerCase(Locale.ROOT).trim();
        MemberStanding statusFilter = selectedStatusFilter();
        List<Object[]> view = new ArrayList<>();
        for (Object[] row : roster) {
            boolean matchesStatus = statusFilter == null || statusFilter == row[COL_STANDING];
            boolean matchesQuery = query.isEmpty() || rowMatches(row, query);
            if (matchesStatus && matchesQuery) {
                view.add(row);
            }
        }
        customerTable.getItems().setAll(view);
    }

    /**
     * The standing the selected chip asks for, or null for All. Compared as an enum rather than
     * against the cell's label, so the filter keeps working in every language.
     */
    private MemberStanding selectedStatusFilter() {
        if (filterGroup == null) {
            return null;
        }
        Toggle selected = filterGroup.getSelectedToggle();
        if (selected == chipFilterActive) {
            return MemberStanding.ACTIVE;
        }
        if (selected == chipFilterSuspended) {
            return MemberStanding.SUSPENDED;
        }
        if (selected == chipFilterFrozen) {
            return MemberStanding.FROZEN;
        }
        if (selected == chipFilterInactive) {
            return MemberStanding.INACTIVE;
        }
        if (selected == chipFilterExpiring) {
            return MemberStanding.EXPIRING;
        }
        return null;
    }

    private boolean rowMatches(Object[] row, String query) {
        for (int i = COL_ID; i <= COL_TRAINER; i++) {
            String value = String.valueOf(row[i]).toLowerCase(Locale.ROOT);
            if (value.contains(query)) {
                return true;
            }
        }
        return false;
    }

    private void clearSearchAndFilters() {
        searchBar.setQuery("");
        chipFilterAll.setSelected(true);
        applyRosterView();
        overlay.showStatus(I18n.tr("roster.status.cleared", roster.size()));
    }

    // ------------------------------------------------------------------
    // Row cells, side sheet and destructive actions
    // ------------------------------------------------------------------

    /** Status cell: a themed label matching the table's cell typography. */
    private Label statusBadge(String status) {
        Label cell = new Label(status == null ? "" : status);
        cell.getStyleClass().add("m3-data-table-cell");
        return cell;
    }

    /** Per-row actions: peek the athlete in the side sheet, or delete with confirmation. */
    private HBox rowActions(Object[] row) {
        M3IconButton peek = M3IconButton.standard(M3Icon.symbol("person"));
        peek.setAccessibleText(I18n.tr("roster.peek.accessible", row[COL_NAME]));
        peek.setOnAction(e -> openSideSheet(row));

        M3IconButton delete = M3IconButton.standard(M3Icon.symbol("delete"));
        delete.setAccessibleText(I18n.tr("roster.delete.accessibleName", row[COL_NAME]));
        delete.setOnAction(e -> deleteRow(row));

        HBox actions = new HBox(4, peek, delete);
        actions.setMaxHeight(40);
        return actions;
    }

    private void openSideSheet(Object[] row) {
        selectedRow = row;
        fillSideSheet(row);
        sideSheetQuickPeek.setVisible(true);
        sideSheetQuickPeek.setManaged(true);
        applyPeekLayout();
    }

    private void hideSideSheet() {
        selectedRow = null;
        sideSheetQuickPeek.setVisible(false);
        sideSheetQuickPeek.setManaged(false);
        applyPeekLayout();
    }

    private void applyPeekLayout() {
        if (mainLayout == null) {
            return;
        }
        double inset = sideSheetQuickPeek.isVisible()
                ? sideSheetQuickPeek.getPrefWidth() + 16 : 0;
        mainLayout.setPadding(com.gym.ui.I18n.isRtl()
                ? new javafx.geometry.Insets(0, 0, 0, inset)
                : new javafx.geometry.Insets(0, inset, 0, 0));
        applyRosterColumns(rosterRoom());
    }

    private double rosterRoom() {
        if (mainLayout == null || mainLayout.getWidth() <= 0) {
            return Double.MAX_VALUE;
        }
        double inset = sideSheetQuickPeek.isVisible()
                ? sideSheetQuickPeek.getPrefWidth() + 16 : 0;
        return Math.max(0, mainLayout.getWidth() - inset - 80);
    }

    private void fillSideSheet(Object[] row) {
        identityPassHost.getChildren().setAll(glassCard(identityPass(row)));
        biometricHudBox.getChildren().setAll(sheetItems(row));
    }

    /**
     * The peek's identity card: the same name and meta on a liquid glass surface. It used to be a
     * tilting holographic card; the card is now a still surface, so the content reads the same at
     * any pointer position. {@code GlassStyles.defaultSurface} is the treatment the project ships
     * for cards, tinted from the current theme's surface-container colour.
     */
    private static M3GlassPane glassCard(javafx.scene.Node content) {
        return GlassStyles.defaultSurface(content,
                M3Stylesheets.getLatestTheme().get(ColorRole.SURFACE_CONTAINER));
    }

    private VBox identityPass(Object[] row) {
        Label name = new Label((String) row[COL_NAME]);
        name.getStyleClass().add("m3-list-headline");
        // The sheet is 380 px wide, so a long name wraps instead of running off the card.
        name.setWrapText(true);
        Label meta = new Label(I18n.tr("roster.peek.meta",
                I18n.isolate(String.valueOf(row[COL_ID])), row[COL_STATUS],
                I18n.isolate(joinedForDisplay(row[COL_JOINED]))));
        meta.getStyleClass().add("m3-list-supporting");
        meta.setWrapText(true);
        return new VBox(6, name, meta);
    }

    /** The peek sheet shows the three headline facts; the full dossier lives in the profile screen. */
    private List<M3ListItem> sheetItems(Object[] row) {
        List<M3ListItem> items = new ArrayList<>();
        items.add(listItem("person", I18n.tr("roster.peek.statusTitle"),
                I18n.tr("roster.peek.statusDetail", row[COL_STATUS], row[COL_ACTIVITY])));
        items.add(listItem("group", I18n.tr("roster.peek.coachTitle"), String.valueOf(row[COL_TRAINER])));
        items.add(listItem("calendar", I18n.tr("roster.peek.sinceTitle"),
                joinedForDisplay(row[COL_JOINED])));
        return items;
    }

    private M3ListItem listItem(String symbol, String headline, String supporting) {
        M3ListItem item = new M3ListItem(headline, supporting, M3ListItem.TWO_LINES);
        item.setLeading(M3Icon.symbol(symbol));
        return item;
    }

    /**
     * Rule 4 delete for the selected athlete: confirms first (the destructive-action
     * contract), then flips the customer's status to INACTIVE through {@code CustomerDao} on
     * a background task — no record is hard-deleted — and offers Undo restoring the previous
     * status. Any DAO {@code ValidationException} surfaces verbatim in a status message.
     */
    private void deleteRow(Object[] row) {
        if (row == null) {
            overlay.showStatus(I18n.tr("roster.status.selectRow"));
            return;
        }
        String name = String.valueOf(row[COL_NAME]);
        String memberId = String.valueOf(row[COL_ID]);
        CustomerStatus previousStatus = (CustomerStatus) row[COL_RAW_STATUS];
        int customerId = (Integer) row[COL_CUSTOMER_ID];
        UiKit.confirmDialog(overlay, I18n.tr("roster.delete.title", name),
                I18n.tr("roster.delete.body"),
                I18n.tr("roster.delete.confirm"), I18n.tr("roster.delete.cancel"),
                () -> Data.submit(
                        () -> {
                            CustomerDao customerDao = new CustomerDao();
                            Customer customer = customerDao.findById(customerId);
                            if (customer != null) {
                                customer.setStatus(CustomerStatus.INACTIVE);
                                customerDao.update(customer);
                            }
                            return customer;
                        },
                        updated -> {
                            if (selectedRow == row) {
                                hideSideSheet();
                            }
                            loadRoster();
                            overlay.showStatus(I18n.tr("roster.status.inactiveNotice", name,
                                    I18n.isolate(memberId)),
                                    I18n.tr("roster.status.undo"),
                                    () -> restoreStatus(customerId, name, previousStatus));
                        },
                        error -> overlay.showStatus(
                                I18n.tr("roster.status.deleteFailed", error.getMessage()))));
    }

    /** Undo for a rule-4 delete: restores the member's previous status through the DAO. */
    private void restoreStatus(int customerId, String name, CustomerStatus previousStatus) {
        Data.submit(
                () -> {
                    CustomerDao customerDao = new CustomerDao();
                    Customer customer = customerDao.findById(customerId);
                    if (customer != null) {
                        customer.setStatus(previousStatus);
                        customerDao.update(customer);
                    }
                    return customer;
                },
                restored -> {
                    loadRoster();
                    overlay.showStatus(I18n.tr("roster.status.restored", name));
                },
                error -> overlay.showStatus(I18n.tr("roster.status.undoFailed", error.getMessage())));
    }

    private VBox helpContent() {
        Label intro = new Label(I18n.tr("roster.help.intro"));
        intro.setWrapText(true);
        M3ListItem search = listItem("search", I18n.tr("roster.help.search"),
                I18n.tr("roster.help.searchDetail"));
        M3ListItem filter = listItem("check", I18n.tr("roster.help.filterChips"),
                I18n.tr("roster.help.filterDetail"));
        M3ListItem row = listItem("person", I18n.tr("roster.help.rows"),
                I18n.tr("roster.help.rowsDetail"));
        VBox box = new VBox(10, intro, search, filter, row);
        box.setPrefWidth(380);
        return box;
    }

    /** The floating speed dial mirrors the two real roster answers. */
    private void wireSpeedDial() {
        speedDial.addAction(I18n.tr("roster.action.add"), M3Icon.symbol("add"), this::onAdd);
        speedDial.addAction(I18n.tr("roster.dial.export"), M3Icon.symbol("stats"), this::onExportData);
    }

    /** Shows an anchored menu; without a window (headless preview) it answers via status message. */
    private void showMenuBelow(Node anchor, M3Menu menu, String fallback) {
        if (anchor.getScene() == null || anchor.getScene().getWindow() == null) {
            overlay.showStatus(fallback);
            return;
        }
        menu.showBelow(anchor);
    }
}
