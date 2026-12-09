package com.gym.controller;

import com.gym.dao.AdministratorDao;
import com.gym.dao.CustomerDao;
import com.gym.dao.TrainerDao;
import com.gym.model.Administrator;
import com.gym.model.Customer;
import com.gym.model.StaffRole;
import com.gym.model.Trainer;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.SessionContext;
import com.gym.ui.UiKit;
import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.data.M3DataTable;
import io.m3fx.controls.data.M3Timeline;
import io.m3fx.controls.common.M3Tooltip;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.search.M3SearchBar;
import io.m3fx.controls.sheet.M3SideSheet;
import io.m3fx.controls.textfield.M3TextField;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.NodeOrientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Controller for Staff RBAC Matrix &amp; Security Administration screen (ACT-18-STAFF), running
 * on {@link AdministratorDao} (rule 16): the roster table is a real {@code findAll} snapshot,
 * row activation selects the administrator the toolbar acts on (edit profile, password reset,
 * disable/enable, delete), Add Staff inserts through the DAO with the role the person types
 * from the {@link StaffRole} enum (no default: an empty or unknown role is answered on the
 * field instead of being silently replaced), and Disable/Enable flips the active flag with the
 * rule-16 copy (inactive accounts cannot sign in — the same guard the login gate's
 * {@code Data.authenticate} applies). Passwords are stored as the DAO stores them and are
 * never displayed. The audit timeline is an honest empty state: the current data model does
 * not record administrator actions, and none are invented. The reassign override is the rule-15
 * write on {@code Customer.trainerId}; the payment command is a pointer to the payment register
 * (rule 19) and carries no form of its own.
 *
 * <p>The node tree comes from {@code staff.fxml} through {@link FxmlSupport}: top app bar,
 * roster/workspace split and the override side sheet; {@link #wireView()} attaches the behavior.
 */
public class StaffController implements ScreenController {
    /** Below this width the roster and the inspector stack instead of splitting. */
    /**
     * Width at which the roster and the override panel stop sharing a row. Measured, not picked:
     * the roster's five columns (ID, Name, Username, Role, Status, Phone) render clean at 1100 and
     * wrap the phone number and the name at 1050, so below this the two panes stack.
     */
    private static final double COMPACT_BREAKPOINT = 1100;


    // ---- View fields (the former fx:id injections, now built by buildView) ----
    @FXML private StackPane viewRoot;
    @FXML private M3TextField txtSearchStaff;
    @FXML private M3DataTable<Administrator> staffDataTable;
    @FXML private M3Timeline auditTimeline;
    /** The roster/inspector split: side by side at desktop width, stacked below it. */
    @FXML private SplitPane staffSplit;
    @FXML private M3SideSheet overrideSideSheet;
    @FXML private Label lblSideSheetTitle;
    @FXML private VBox sideSheetFormContainer;
    @FXML private M3Button btnTopAddStaff;
    @FXML private M3Button btnEditStaffAction;
    @FXML private M3Button btnResetPasswordAction;
    @FXML private M3Button btnToggleActiveAction;
    @FXML private M3Button btnDeleteStaffAction;
    @FXML private M3Button btnReassignAction;
    @FXML private M3Button btnAdjustPaymentAction;
    @FXML private Label lblSelectedStaff;
    /** The app bar's back arrow, which turns with the reading direction. */
    @FXML private M3Icon navBackIcon;
    /** The viewer badge: real signed-in identity once the shell publishes it. */
    @FXML private Label roleBadge;
    @FXML private Label lblSubtitle;
    /** Content host around the roster table for the Data.loadAsync loading/error states. */
    @FXML private StackPane rosterHost;

    /** Hosts M3 status messages and dialogs for this screen (attached to the scene root at runtime). */
    private final M3Overlay feedback = new M3Overlay();

    /** The administrator the toolbar currently acts on (set by activating a roster row). */
    private Administrator selectedAdmin;

    /** Fields of the currently open override form, read by Execute Override. */
    private M3TextField overrideFieldA;
    private M3TextField overrideFieldB;

    /** What the open override sheet is for (add / edit / reassign / payment). */
    private String pendingOverride;
    @FXML private M3Button closeSheetBtn;
    @FXML private M3Button cancelSheetBtn;
    @FXML private M3Button executeSheetBtn;

    /** The administrators from the last successful load (search operates on this list). */
    private final List<Administrator> admins = new ArrayList<>();

    /**
     * Builds the complete Staff &amp; Access Governance view and initializes all behavior. Same
     * ordering semantics the FXMLLoader used to provide: the node tree exists and every field is
     * assigned before the former {@code initialize()} work runs.
     */
    public StaffController() {
        viewRoot = FxmlSupport.load(this, "staff");
        wireView();

        installFeedbackLayer(viewRoot);
        populateStaffTable();
        loadStaff();
        wireSearch();
        // B/C7: the viewer badge shows the real signed-in identity once the shell publishes
        // itself on the scene root (SHELL_CONTROLLER_KEY); standalone previews (no gate
        // sign-in) keep the honest "not signed in" fallback.
        txtSearchStaff.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene != null) {
                refreshRoleBadge();
            }
        });
        // B/C7: the audit timeline is an honest empty state — the current data model does not
        // record administrator actions, and none are invented here.
        auditTimeline.addItem("", I18n.tr("staff.audit.emptyTitle"),
                I18n.tr("staff.audit.emptyDetail"),
                M3Timeline.Status.PENDING);
    }

    /**
     * The operator chip names who is signed in. The session is read first: it is the source every
     * other rule check uses ({@link #staffActionRefused()}), and the shell controller is only
     * present when the screen runs inside the signed-in shell, so a harness that signs in through
     * {@link SessionContext} left the chip saying "not signed in" while the rest of the app had
     * accepted the same admin. The shell stays as the fallback, and an unnamed operator keeps the
     * honest "not signed in" label.
     */
    private void refreshRoleBadge() {
        String name = SessionContext.name();
        StaffRole role = SessionContext.role();
        var scene = txtSearchStaff.getScene();
        if ((name == null || name.isBlank()) && scene != null && scene.getRoot().getProperties()
                .get(AppShellController.SHELL_CONTROLLER_KEY)
                instanceof AppShellController shell) {
            name = shell.getSignedInName();
            role = shell.getSignedInRole();
        }
        if (name == null || name.isBlank()) {
            roleBadge.setText(I18n.tr("staff.badge.notSignedIn"));
        } else {
            // The role word, not the enum constant: passing the StaffRole itself printed
            // "ADMIN" in Latin inside an Arabic sentence.
            roleBadge.setText(I18n.tr("staff.badge.role",
                    roleLabel(role == null ? StaffRole.STAFF : role), name));
        }
    }

    /**
     * Wires behavior onto the nodes loaded from {@code staff.fxml}: handlers, the roster row
     * action and the honest disabled state of the roster toolbar.
     */
    private void wireView() {
        btnTopAddStaff.setOnAction(e -> onAddStaff());
        // A staff account is a manager's to change, exactly as it is an admin's, so the controls
        // say so before anyone presses one.
        com.gym.ui.PermissionGate.apply(btnTopAddStaff, com.gym.model.Permission.STAFF_ACCOUNT_WRITE);
        com.gym.ui.PermissionGate.apply(btnEditStaffAction, com.gym.model.Permission.STAFF_ACCOUNT_WRITE);
        com.gym.ui.PermissionGate.apply(btnResetPasswordAction, com.gym.model.Permission.STAFF_ACCOUNT_WRITE);
        com.gym.ui.PermissionGate.apply(btnToggleActiveAction, com.gym.model.Permission.STAFF_ACCOUNT_WRITE);
        com.gym.ui.PermissionGate.apply(btnDeleteStaffAction, com.gym.model.Permission.STAFF_ACCOUNT_WRITE);
        // B/C7: activating a roster row selects the administrator the toolbar acts on.
        staffDataTable.setOnRowAction(this::selectStaffRow);
        btnEditStaffAction.setOnAction(e -> onEditStaffClick());
        btnResetPasswordAction.setOnAction(e -> onResetPasswordClick());
        btnToggleActiveAction.setOnAction(e -> onToggleActiveClick());
        btnDeleteStaffAction.setOnAction(e -> onDeleteStaffClick());
        btnReassignAction.setOnAction(e -> onReassign());
        btnAdjustPaymentAction.setOnAction(e -> onAdjustPaymentClick());
        closeSheetBtn.setOnAction(e -> onCloseSideSheetClick());
        cancelSheetBtn.setOnAction(e -> onCloseSideSheetClick());
        executeSheetBtn.setOnAction(e -> onExecuteOverride());
        // Honest disabled state: without a selected row the toolbar cannot act on anything,
        // so the buttons start disabled (the library's disabled styling makes the hint above
        // true) and every button carries a tooltip explaining why.
        for (M3Button action : List.of(btnEditStaffAction, btnResetPasswordAction,
                btnToggleActiveAction, btnDeleteStaffAction, btnReassignAction,
                btnAdjustPaymentAction)) {
            action.setDisable(true);
            Tooltip.install(action, M3Tooltip.plain(I18n.tr("staff.tooltip.selectFirst")));
        }

        // Reading direction: the sheet edge and the back arrow are physical, so they do not
        // follow a mirrored scene on their own (see applyTextDirection).
        applyTextDirection();
        viewRoot.effectiveNodeOrientationProperty().addListener(
                (obs, oldDirection, newDirection) -> applyTextDirection());

        // Width-class listener (the dashboard's pattern): re-orient on resize instead of
        // special-casing one width. Deferred so the split is never re-laid out mid-pulse.
        viewRoot.widthProperty().addListener((obs, oldWidth, newWidth) -> {
            double w = newWidth.doubleValue();
            if (w <= 0) {
                return;
            }
            javafx.application.Platform.runLater(() -> applyStaffLayout(w));
        });
        applyStaffLayout(viewRoot.getWidth());
    }

    /**
     * Below COMPACT_BREAKPOINT the roster and the override panel stack instead of splitting the
     * width: at 600 px a horizontal split squeezed the table to about 230 px and wrapped phone
     * numbers mid-number. A column that moves beats a number that wraps. The orientation flips
     * back above the breakpoint, so a wide window keeps the side-by-side layout.
     */
    private void applyStaffLayout(double width) {
        boolean compact = width > 0 && width < COMPACT_BREAKPOINT;
        javafx.geometry.Orientation wanted = compact
                ? javafx.geometry.Orientation.VERTICAL : javafx.geometry.Orientation.HORIZONTAL;
        if (staffSplit.getOrientation() != wanted) {
            staffSplit.setOrientation(wanted);
            staffSplit.setDividerPositions(0.55);
        }
        // The badge gives up width instead of pushing the row. Pinned to its preferred width it
        // shoved the app bar's add button past the window edge on a narrow window, and in Arabic
        // the role name is longer still; the subtitle takes the squeeze by wrapping.
        roleBadge.setMinWidth(0);
        lblSubtitle.setWrapText(compact);
    }

    /**
     * Mirrors this screen's two directional pieces for Arabic. {@code CENTER_RIGHT} and
     * {@code arrow_back} are physical, so a mirrored scene leaves them alone: the override sheet
     * would still slide in from the right and the app bar's back arrow would still point left.
     * The direction is read from the node, not from the language, so the screen follows whatever
     * the shell resolved for the scene.
     */
    private void applyTextDirection() {
        boolean rightToLeft = viewRoot.getEffectiveNodeOrientation() == NodeOrientation.RIGHT_TO_LEFT;
        StackPane.setAlignment(overrideSideSheet,
                rightToLeft ? Pos.CENTER_LEFT : Pos.CENTER_RIGHT);
        String arrow = rightToLeft ? "arrow_forward" : "arrow_back";
        navBackIcon.setSymbolName(arrow);
        navBackIcon.setAccessibleText(arrow);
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

    /** Builds the roster columns from the real administrator fields. */
    private void populateStaffTable() {
        if (!staffDataTable.getColumns().isEmpty()) {
            return;
        }
        // Widths sum to ~620px so the phone numbers render whole inside the 55% roster
        // pane (the old 710px sum ellipsized every phone to "01012…" behind a scrollbar).
        staffDataTable.getColumns().addAll(List.of(
                new M3DataTable.Column<>(I18n.tr("staff.column.id"), a -> String.valueOf(a.getId()), 50),
                new M3DataTable.Column<>(I18n.tr("staff.column.name"), Administrator::getFullName, 150),
                new M3DataTable.Column<>(I18n.tr("staff.column.username"), Administrator::getUsername, 110),
                new M3DataTable.Column<>(I18n.tr("staff.column.role"), a -> roleName(a), 90),
                new M3DataTable.Column<>(I18n.tr("staff.column.status"),
                        a -> a.isActive() ? I18n.tr("staff.status.active")
                                : I18n.tr("staff.status.inactive"), 90),
                new M3DataTable.Column<>(I18n.tr("staff.column.phone"),
                        a -> a.getPhone() == null ? "" : a.getPhone(), 130)));
    }

    // ------------------------------------------------------------------
    // Snapshot (the single FX-touching step is applyStaffSnapshot)
    // ------------------------------------------------------------------

    /** Re-queries the administrator roster from {@link AdministratorDao} and applies it. */
    private void loadStaff() {
        Data.loadAsync(rosterHost,
                () -> {
                    Data.ensureReady();
                    return new AdministratorDao().findAll();
                },
                loaded -> {
                    admins.clear();
                    admins.addAll(loaded);
                    if (selectedAdmin != null) {
                        for (Administrator admin : loaded) {
                            if (admin.getId() == selectedAdmin.getId()) {
                                selectedAdmin = admin;
                                break;
                            }
                        }
                    }
                    applyStaffSnapshot();
                },
                error -> rosterHost.getChildren().setAll(UiKit.errorState(
                        com.gym.ui.PermissionGate.message(error) == null ? error.toString() : com.gym.ui.PermissionGate.message(error),
                        this::loadStaff)));
    }

    /** The only FX-touching step of a load: fills the roster and the selection hint. */
    private void applyStaffSnapshot() {
        refreshRoster();
        updateSelectionHint();
        refreshToggleLabel();
        refreshToolbarEnabled();
    }

    /** Row activation: selects the administrator the toolbar acts on. */
    private void selectStaffRow(Administrator admin) {
        selectedAdmin = admin;
        updateSelectionHint();
        refreshToggleLabel();
        refreshToolbarEnabled();
    }

    /** The selection hint under the roster, so the acting target is never a guess. */
    private void updateSelectionHint() {
        if (selectedAdmin == null) {
            lblSelectedStaff.setText(I18n.tr("staff.hint.none"));
            return;
        }
        String hint = I18n.tr("staff.hint.selected", selectedAdmin.getId(),
                selectedAdmin.getFullName(), roleName(selectedAdmin),
                selectedAdmin.isActive() ? I18n.tr("staff.status.active")
                        : I18n.tr("staff.status.inactive"));
        if (!mayActOnSelectedAccount()) {
            hint = hint + " " + refusalForSelection();
        }
        lblSelectedStaff.setText(hint);
    }

    /** The disable/enable button follows the selected administrator's active flag. */
    private void refreshToggleLabel() {
        if (selectedAdmin != null) {
            btnToggleActiveAction.setText(selectedAdmin.isActive()
                    ? I18n.tr("staff.action.disable") : I18n.tr("staff.action.enable"));
        } else {
            btnToggleActiveAction.setText(I18n.tr("staff.action.disable"));
        }
    }

    /** The roster toolbar only acts on a selected row: disabled when none is selected. */
    private void refreshToolbarEnabled() {
        boolean mayAct = mayActOnSelectedAccount();
        com.gym.ui.PermissionGate.setDisabled(btnEditStaffAction,
                com.gym.model.Permission.STAFF_ACCOUNT_WRITE, !mayAct);
        com.gym.ui.PermissionGate.setDisabled(btnResetPasswordAction,
                com.gym.model.Permission.STAFF_ACCOUNT_WRITE, !mayAct);
        com.gym.ui.PermissionGate.setDisabled(btnToggleActiveAction,
                com.gym.model.Permission.STAFF_ACCOUNT_WRITE, !mayAct);
        com.gym.ui.PermissionGate.setDisabled(btnDeleteStaffAction,
                com.gym.model.Permission.STAFF_ACCOUNT_WRITE, !mayAct);
        boolean hasSelection = selectedAdmin != null;
        btnReassignAction.setDisable(!hasSelection || SessionContext.role() != StaffRole.ADMIN);
        btnAdjustPaymentAction.setDisable(!hasSelection);
    }

    private boolean mayActOnSelectedAccount() {
        return selectedAdmin != null && com.gym.security.Permissions.mayActOnAccount(
                selectedAdmin.getId(), selectedAdmin.getRole());
    }

    private String refusalForSelection() {
        if (selectedAdmin == null) {
            return I18n.tr("staff.status.selectFirst");
        }
        if (!com.gym.security.Permissions.allows(com.gym.model.Permission.STAFF_ACCOUNT_WRITE)) {
            return com.gym.ui.PermissionGate.line(com.gym.model.Permission.STAFF_ACCOUNT_WRITE,
                    com.gym.model.Permission.STAFF_ACCOUNT_WRITE.minimumRole(), SessionContext.role());
        }
        Integer selfId = SessionContext.administratorId();
        if (selfId != null && selfId.equals(selectedAdmin.getId())) {
            return I18n.tr("staff.refusal.ownAccount");
        }
        if (selectedAdmin.getRole() == StaffRole.ADMIN) {
            return I18n.tr("staff.refusal.adminAccount");
        }
        return I18n.tr("staff.refusal.outranked",
                I18n.tr("permission.role." + selectedAdmin.getRole().name()),
                SessionContext.role() == null ? I18n.tr("permission.nobody")
                        : I18n.tr("permission.role." + SessionContext.role().name()));
    }

    private static String roleName(Administrator admin) {
        return admin.getRole() == null ? "—" : roleLabel(admin.getRole());
    }

    private static String roleLabel(StaffRole role) {
        return I18n.tr("staff.role." + role.name());
    }

    /** Wires the labeled search field to filter the visible roster live. */
    private void wireSearch() {
        // txtSearchStaff is this screen's labeled search affordance; the table's built-in
        // unlabeled search bar would duplicate it, so it is not shown here.
        staffDataTable.getChildren().removeIf(n -> n instanceof M3SearchBar);
        txtSearchStaff.getInput().textProperty().addListener((obs, o, query) -> refreshRoster());
    }

    /** Re-applies the current search query after the roster data changed. */
    private void refreshRoster() {
        String q = txtSearchStaff.getText() != null
                ? txtSearchStaff.getText().trim().toLowerCase(Locale.ROOT)
                : "";
        List<Administrator> visible = new ArrayList<>();
        for (Administrator admin : admins) {
            String haystack = (admin.getFullName() + " " + admin.getUsername() + " "
                    + roleName(admin) + " " + admin.getPhone()).toLowerCase(Locale.ROOT);
            if (q.isEmpty() || haystack.contains(q)) {
                visible.add(admin);
            }
        }
        staffDataTable.getItems().setAll(visible);
    }

    // ------------------------------------------------------------------
    // Event handlers (administrator CRUD via AdministratorDao, rule 16)
    // ------------------------------------------------------------------

    /** Opens the Add Staff dialog (full name, username, password, phone, role). */
    public void onAddStaff() {
        if (accountWriteRefused()) {
            return;
        }
        Label title = new Label(I18n.tr("staff.add.intro"));
        title.setWrapText(true);
        M3TextField nameField = new M3TextField(I18n.tr("staff.add.name"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        M3TextField usernameField = new M3TextField(I18n.tr("staff.add.username"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        M3TextField passwordField = new M3TextField(I18n.tr("staff.add.password"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        M3TextField phoneField = new M3TextField(I18n.tr("staff.add.phone"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        M3TextField roleField = new M3TextField(I18n.tr("staff.add.role"),
                io.m3fx.controls.textfield.TextFieldVariant.OUTLINED);
        // No role is pre-filled: the role is the account's permission level (rule 16), so the
        // person creating the account states it instead of accepting a default they never saw.
        // The label lists the accepted values; anything else is answered on the field itself.
        roleField.getInput().textProperty().addListener((obs, oldText, newText) -> {
            roleField.setError(false);
            roleField.setSupportingText("");
        });
        VBox form = new VBox(10, title,
                UiKit.formRow(I18n.tr("staff.add.name"), nameField),
                UiKit.formRow(I18n.tr("staff.add.row.username"), usernameField),
                UiKit.formRow(I18n.tr("staff.add.row.password"), passwordField),
                UiKit.formRow(I18n.tr("staff.add.row.phone"), phoneField),
                UiKit.formRow(I18n.tr("staff.add.row.role"), roleField));
        form.setPrefWidth(420);
        M3Button cancel = M3Button.text(I18n.tr("staff.dialog.cancel"));
        M3Button create = M3Button.text(I18n.tr("staff.add.confirm"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("staff.add.title"), form, cancel, create);
        dialog.setDefaultAction(create::activate);
        cancel.setOnAction(e -> dialog.hide());
        create.setOnAction(e -> {
            StaffRole role = parseRole(roleField.getText());
            if (role == null) {
                roleField.setError(true);
                roleField.setSupportingText(roleField.getText() == null || roleField.getText().isBlank()
                        ? I18n.tr("staff.field.required") : I18n.tr("staff.add.role"));
                return;
            }
            char[] plainPassword = (passwordField.getText() == null
                    ? "" : passwordField.getText()).toCharArray();
            try {
                com.gym.util.Passwords.requireAcceptable(plainPassword);
            } catch (com.gym.exception.ValidationException rejected) {
                passwordField.setError(true);
                passwordField.setSupportingText(I18n.tr("staff.field.passwordTooShort"));
                return;
            }
            Administrator admin = new Administrator(0,
                    nameField.getText() == null ? "" : nameField.getText().trim(),
                    usernameField.getText() == null ? "" : usernameField.getText().trim(),
                    com.gym.util.Passwords.hash(plainPassword),
                    role,
                    phoneField.getText() == null ? "" : phoneField.getText().trim(),
                    "", true, LocalDate.now().toString());
            Data.submit(
                    () -> new AdministratorDao().insert(admin),
                    inserted -> {
                        dialog.hide();
                        selectedAdmin = inserted;
                        loadStaff();
                        feedback.showStatus(I18n.tr("staff.status.created",
                                inserted.getFullName(), roleName(inserted)));
                    },
                    error -> {
                        String message = com.gym.ui.PermissionGate.message(error) == null
                                ? error.toString() : com.gym.ui.PermissionGate.message(error);
                        markFieldError(nameField, usernameField, passwordField, phoneField,
                                roleField, message);
                        feedback.showStatus(message);
                    });
        });
        feedback.showDialog(dialog);
    }

    /**
     * Maps the typed role onto the {@link StaffRole} enum, or {@code null} when the text names no
     * role. The form has no default, so an unknown value is answered on the field and the account
     * is not created: a silent fallback would give the account a permission level nobody chose.
     */
    static StaffRole parseRole(String text) {
        String trimmed = text == null ? "" : text.trim().toUpperCase(Locale.ROOT);
        for (StaffRole role : StaffRole.values()) {
            if (role.name().equals(trimmed)) {
                return role;
            }
        }
        return null;
    }

    /** Surfaces a DAO validation message on the field whose label the message names. */
    private static void markFieldError(M3TextField nameField, M3TextField usernameField,
                                       M3TextField passwordField, M3TextField phoneField,
                                       M3TextField roleField, String message) {
        String lower = message.toLowerCase(Locale.ROOT);
        M3TextField target = lower.contains("username") ? usernameField
                : lower.contains("password") ? passwordField
                : lower.contains("phone") ? phoneField
                : lower.contains("role") ? roleField
                : nameField;
        target.setError(true);
        target.setSupportingText(message);
    }

    /** Opens the edit side sheet for the selected administrator (name/phone/email). */
    public void onEditStaffClick() {
        if (staffActionRefused()) {
            return;
        }
        Administrator admin = requireSelection();
        if (admin == null) {
            return;
        }
        showOverrideForm(I18n.tr("staff.override.editTitle", admin.getId()),
                I18n.tr("staff.add.name"), admin.getFullName(),
                I18n.tr("staff.add.row.phone"), admin.getPhone(), "edit");
    }

    /** Opens the password reset side sheet for the selected administrator. */
    public void onResetPasswordClick() {
        if (staffActionRefused()) {
            return;
        }
        Administrator admin = requireSelection();
        if (admin == null) {
            return;
        }
        showOverrideForm(I18n.tr("staff.override.resetTitle", admin.getFullName()),
                I18n.tr("staff.field.newPassword"), "",
                I18n.tr("staff.field.repeatPassword"), "", "reset");
    }

    /** Disables or enables the selected administrator (rule 16), through the DAO. */
    public void onToggleActiveClick() {
        if (staffActionRefused()) {
            return;
        }
        Administrator admin = requireSelection();
        if (admin == null) {
            return;
        }
        boolean disabling = admin.isActive();
        Data.submit(
                () -> {
                    Administrator updated = new AdministratorDao().findById(admin.getId());
                    if (updated == null) {
                        throw new com.gym.exception.ValidationException(
                                I18n.tr("staff.error.gone", admin.getId()));
                    }
                    updated.setActive(!disabling);
                    new AdministratorDao().update(updated);
                    return updated;
                },
                updated -> {
                    selectedAdmin = updated;
                    loadStaff();
                    feedback.showStatus(updated.isActive()
                            ? I18n.tr("staff.status.enabled", updated.getFullName())
                            : I18n.tr("staff.status.disabled", updated.getFullName()));
                },
                error -> feedback.showStatus(I18n.tr("staff.status.updateFailed", com.gym.ui.PermissionGate.message(error))));
    }

    /** Destructive: confirms the delete in an M3Dialog, then removes the account via the DAO. */
    public void onDeleteStaffClick() {
        if (staffActionRefused()) {
            return;
        }
        Administrator admin = requireSelection();
        if (admin == null) {
            return;
        }
        UiKit.confirmDialog(feedback, I18n.tr("staff.delete.title", admin.getFullName()),
                I18n.tr("staff.delete.body"),
                I18n.tr("staff.delete.confirm"), I18n.tr("staff.delete.cancel"),
                () -> {
                    selectedAdmin = null;
                    Data.submit(
                            () -> {
                                new AdministratorDao().delete(admin.getId());
                                return admin;
                            },
                            removed -> {
                                loadStaff();
                                feedback.showStatus(I18n.tr("staff.status.removed",
                                        removed.getFullName()));
                            },
                            error -> {
                                loadStaff();
                                feedback.showStatus(I18n.tr("staff.status.deleteFailed", com.gym.ui.PermissionGate.message(error)));
                            });
                });
    }

    /** Answers the password reset with a visible, non-blocking confirmation. */
    public void onResetPassword(int adminId) {
        for (Administrator admin : admins) {
            if (admin.getId() == adminId) {
                selectStaffRow(admin);
                break;
            }
        }
        onResetPasswordClick();
    }

    public void onEditStaff(int adminId) {
        for (Administrator admin : admins) {
            if (admin.getId() == adminId) {
                selectStaffRow(admin);
                break;
            }
        }
        onEditStaffClick();
    }

    public void onDeleteStaff(int adminId) {
        for (Administrator admin : admins) {
            if (admin.getId() == adminId) {
                selectStaffRow(admin);
                break;
            }
        }
        onDeleteStaffClick();
    }

    public void onAdjustPayment(int paymentId) {
        feedback.showStatus(I18n.tr("staff.status.paymentAdjustHint", paymentId));
    }

    /**
     * Rule 16: staff management and admin overrides are administrator actions. The screen had no
     * role check at all, so any signed-in role could create an ADMINISTRATOR, disable one, reset
     * its password, delete it, or run the reassignment override. An operator the session cannot
     * name is treated as no access, the same answer every other rule check gives (see
     * {@link SessionContext}).
     *
     * @return true when the action was refused and the caller must stop
     */
    private boolean staffActionRefused() {
        if (mayActOnSelectedAccount()) {
            return false;
        }
        feedback.showStatus(refusalForSelection());
        return true;
    }

    private boolean accountWriteRefused() {
        if (com.gym.security.Permissions.allows(com.gym.model.Permission.STAFF_ACCOUNT_WRITE)) {
            return false;
        }
        feedback.showStatus(com.gym.ui.PermissionGate.line(com.gym.model.Permission.STAFF_ACCOUNT_WRITE,
                com.gym.model.Permission.STAFF_ACCOUNT_WRITE.minimumRole(), SessionContext.role()));
        return true;
    }

    private boolean overrideRefused() {
        if (SessionContext.role() == StaffRole.ADMIN) {
            return false;
        }
        feedback.showStatus(I18n.tr("rule16.status.adminOnly"));
        return true;
    }

    /** Requires a selected row; answers with the selection hint when none is active. */
    private Administrator requireSelection() {
        if (selectedAdmin == null) {
            feedback.showStatus(I18n.tr("staff.status.selectFirst"));
            return null;
        }
        return selectedAdmin;
    }

    public void onReassign() {
        if (overrideRefused()) {
            return;
        }
        showOverrideForm(I18n.tr("staff.override.reassignTitle"), I18n.tr("staff.field.athleteId"),
                "", I18n.tr("staff.field.newCoachId"), "", "reassign");
    }

    public void onAdjustPaymentClick() {
        showMessageSheet(I18n.tr("staff.override.paymentTitle"),
                I18n.tr("staff.sheet.paymentNotHere"));
    }

    /** Opens the side sheet with one explanation instead of a form. */
    private void showMessageSheet(String title, String message) {
        pendingOverride = null;
        overrideFieldA = null;
        overrideFieldB = null;
        lblSideSheetTitle.setText(title);
        Label body = new Label(message);
        body.setWrapText(true);
        body.getStyleClass().add("body-medium");
        sideSheetFormContainer.getChildren().setAll(body);
        setSheetActionsVisible(false);
        overrideSideSheet.setVisible(true);
    }

    /** Shows or hides the sheet's Cancel and Execute pair; a message sheet has neither. */
    private void setSheetActionsVisible(boolean visible) {
        for (M3Button action : List.of(cancelSheetBtn, executeSheetBtn)) {
            action.setVisible(visible);
            action.setManaged(visible);
        }
    }

    /**
     * Rule 15: moves the athlete to another coach by writing {@code Customer.trainerId}, the field
     * that is authoritative for the coach's roster and for medical access. The DAO refuses a coach
     * that does not exist, and the status message reports the write that actually happened.
     */
    private void commitReassign(String athleteText) {
        String coachText = overrideFieldB == null || overrideFieldB.getText() == null
                ? "" : overrideFieldB.getText().trim();
        Integer athleteId = parseId(athleteText);
        Integer coachId = parseId(coachText);
        if (athleteId == null) {
            markIdError(overrideFieldA);
            return;
        }
        if (coachId == null) {
            markIdError(overrideFieldB);
            return;
        }
        Data.submit(
                () -> {
                    Customer customer = new CustomerDao().findById(athleteId);
                    if (customer == null) {
                        throw new com.gym.exception.ValidationException(
                                I18n.tr("staff.error.athleteMissing", athleteId));
                    }
                    Trainer trainer = new TrainerDao().findById(coachId);
                    if (trainer == null) {
                        throw new com.gym.exception.ValidationException(
                                I18n.tr("staff.error.coachMissing", coachId));
                    }
                    customer.setTrainerId(trainer.getId());
                    new CustomerDao().update(customer);
                    return trainer;
                },
                trainer -> {
                    onCloseSideSheetClick();
                    feedback.showStatus(
                            I18n.tr("staff.status.reassigned", athleteId, trainer.getFullName()));
                },
                error -> feedback.showStatus(I18n.tr("staff.status.reassignFailed",
                        com.gym.ui.PermissionGate.message(error) == null ? error.toString() : com.gym.ui.PermissionGate.message(error))));
    }

    /** Answers an override field that does not hold a whole-number id. */
    private static void markIdError(M3TextField field) {
        field.setError(true);
        field.setSupportingText(I18n.tr("staff.error.idRequired"));
    }

    /** Parses a whole-number id typed into an override field, or {@code null} when it is not one. */
    private static Integer parseId(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(text.trim());
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    public void onCloseSideSheetClick() {
        overrideSideSheet.setVisible(false);
        pendingOverride = null;
    }

    /** Replaces the side sheet form area with the fields for the pending override. */
    private void showOverrideForm(String title, String fieldALabel, String fieldAValue,
                                  String fieldBLabel, String fieldBValue, String kind) {
        pendingOverride = kind;
        lblSideSheetTitle.setText(title);
        overrideFieldA = new M3TextField();
        overrideFieldA.setLabelText(fieldALabel);
        overrideFieldA.setText(fieldAValue);
        overrideFieldB = new M3TextField();
        overrideFieldB.setLabelText(fieldBLabel);
        overrideFieldB.setText(fieldBValue);
        Label hint = new Label(I18n.tr("staff.sheet.hint"));
        hint.getStyleClass().add("body-small");
        hint.setWrapText(true);
        sideSheetFormContainer.getChildren().setAll(overrideFieldA, overrideFieldB, hint);
        setSheetActionsVisible(true);
        overrideSideSheet.setVisible(true);
    }

    /**
     * Destructive override: checks the change, then confirms it in an M3Dialog that names what is
     * about to change.
     *
     * <p>Every check runs before the confirm opens. A dialog that asks "apply this change?" and
     * only then refuses the change asks the operator to approve something that was never going to
     * happen, and the refusal reads as the app changing its mind after it had agreed.
     */
    public void onExecuteOverride() {
        boolean reassign = "reassign".equals(pendingOverride);
        if (reassign ? overrideRefused() : staffActionRefused()) {
            return;
        }
        if (overrideFieldA != null && (overrideFieldA.getText() == null
                || overrideFieldA.getText().isBlank())) {
            overrideFieldA.setError(true);
            overrideFieldA.setSupportingText(I18n.tr("staff.field.required"));
            return;
        }
        String kind = pendingOverride == null ? "" : pendingOverride;
        if (!overrideInputsAreValid(kind)) {
            return;
        }
        M3Button keep = M3Button.text(I18n.tr("staff.dialog.review"));
        M3Button confirm = M3Button.text(I18n.tr("staff.dialog.execute"));
        Label body = new Label(overrideConfirmBody(kind));
        body.setWrapText(true);
        M3Dialog dialog = M3Dialog.basic(overrideConfirmTitle(kind), body, keep, confirm);
        dialog.setDefaultAction(confirm::activate);
        keep.setOnAction(e -> dialog.hide());
        confirm.setOnAction(e -> {
            dialog.hide();
            commitOverride(kind);
        });
        feedback.showDialog(dialog);
    }

    /**
     * The checks the pending override needs, run while the sheet is still the only thing on screen.
     * Each box carries at most one message, and a box is cleared before it is judged, so a message
     * from an earlier attempt cannot sit beside a verdict on a different problem.
     */
    private boolean overrideInputsAreValid(String kind) {
        if ("reset".equals(kind)) {
            return newPasswordPairIsUsable();
        }
        if ("reassign".equals(kind)) {
            if (parseId(textOf(overrideFieldA)) == null) {
                markIdError(overrideFieldA);
                return false;
            }
            if (parseId(textOf(overrideFieldB)) == null) {
                markIdError(overrideFieldB);
                return false;
            }
        }
        return true;
    }

    /**
     * Both password boxes: long enough, and the same as each other. Two equal values can never be
     * reported as a mismatch, and the length rule is answered on the box it belongs to.
     */
    private boolean newPasswordPairIsUsable() {
        String first = textOf(overrideFieldA);
        String second = textOf(overrideFieldB);
        clearFieldMessage(overrideFieldA);
        clearFieldMessage(overrideFieldB);
        boolean usable = true;
        try {
            com.gym.util.Passwords.requireAcceptable(first.toCharArray());
        } catch (com.gym.exception.ValidationException rejected) {
            overrideFieldA.setError(true);
            overrideFieldA.setSupportingText(I18n.tr("staff.field.passwordTooShort"));
            usable = false;
        }
        if (!first.equals(second)) {
            overrideFieldB.setError(true);
            overrideFieldB.setSupportingText(I18n.tr("staff.field.passwordMismatch"));
            usable = false;
        }
        return usable;
    }

    /** The typed text of an override box, or an empty string. */
    private static String textOf(M3TextField field) {
        return field == null || field.getText() == null ? "" : field.getText();
    }

    /** Takes a box back to unjudged, so one attempt's message never answers the next attempt. */
    private static void clearFieldMessage(M3TextField field) {
        if (field == null) {
            return;
        }
        field.setError(false);
        field.setSupportingText("");
    }

    /**
     * The confirm dialog's title: who the change lands on. The Delete dialog already names its
     * subject ("Delete {0}?"), and a confirm for a write should say as much as the one for a
     * delete.
     */
    String overrideConfirmTitle(String kind) {
        String who = selectedAdmin == null ? "" : selectedAdmin.getFullName();
        return switch (kind) {
            case "reset" -> I18n.tr("staff.dialog.resetTitle", who);
            case "edit" -> I18n.tr("staff.dialog.editTitle", who);
            case "reassign" -> I18n.tr("staff.dialog.reassignTitle",
                    textOf(overrideFieldA).trim(), textOf(overrideFieldB).trim());
            default -> I18n.tr("staff.dialog.title");
        };
    }

    /**
     * The confirm dialog's sentence: which field changes and what it becomes. A password is the one
     * value that is not printed - the sentence says the old one stops working instead, which is
     * what the operator is agreeing to.
     */
    String overrideConfirmBody(String kind) {
        String who = selectedAdmin == null ? "" : selectedAdmin.getFullName();
        String username = selectedAdmin == null ? "" : selectedAdmin.getUsername();
        return switch (kind) {
            case "reset" -> I18n.tr("staff.dialog.resetBody", who, username);
            case "edit" -> I18n.tr("staff.dialog.editBody",
                    textOf(overrideFieldA).trim(), textOf(overrideFieldB).trim());
            case "reassign" -> I18n.tr("staff.dialog.reassignBody",
                    textOf(overrideFieldA).trim(), textOf(overrideFieldB).trim());
            default -> I18n.tr("staff.dialog.body");
        };
    }

    /** Runs the override the operator confirmed. */
    private void commitOverride(String kind) {
        String name = overrideFieldA != null ? overrideFieldA.getText().trim() : "";
        if ("reassign".equals(kind)) {
            commitReassign(name);
            return;
        }
        if ("reset".equals(kind) && selectedAdmin != null) {
            Administrator admin = selectedAdmin;
            String first = textOf(overrideFieldA);
            Data.submit(
                    () -> {
                        Administrator updated = new AdministratorDao().findById(admin.getId());
                        if (updated == null) {
                            throw new com.gym.exception.ValidationException(
                                    I18n.tr("staff.error.gone", admin.getId()));
                        }
                        updated.setPasswordHash(com.gym.util.Passwords.hash(first.toCharArray()));
                        new AdministratorDao().update(updated);
                        return updated;
                    },
                    updated -> feedback.showStatus(
                            I18n.tr("staff.status.passwordReset", updated.getFullName())),
                    error -> feedback.showStatus(
                            I18n.tr("staff.status.passwordResetFailed", com.gym.ui.PermissionGate.message(error))));
            onCloseSideSheetClick();
            return;
        }
        if ("edit".equals(kind) && selectedAdmin != null) {
            Administrator admin = selectedAdmin;
            String phone = overrideFieldB != null && overrideFieldB.getText() != null
                    ? overrideFieldB.getText().trim() : admin.getPhone();
            Data.submit(
                    () -> {
                        Administrator updated = new AdministratorDao().findById(admin.getId());
                        if (updated == null) {
                            throw new com.gym.exception.ValidationException(
                                    I18n.tr("staff.error.gone", admin.getId()));
                        }
                        updated.setFullName(name);
                        updated.setPhone(phone);
                        new AdministratorDao().update(updated);
                        return updated;
                    },
                    updated -> {
                        selectedAdmin = updated;
                        loadStaff();
                        feedback.showStatus(I18n.tr("staff.status.profileUpdated", updated.getFullName()));
                    },
                    error -> {
                        loadStaff();
                        feedback.showStatus(I18n.tr("staff.status.profileUpdateFailed", com.gym.ui.PermissionGate.message(error)));
                    });
        }
        onCloseSideSheetClick();
    }

    /** The screen's feedback layer, so a test can see the dialog an operator would see. */
    M3Overlay feedbackForTest() {
        return feedback;
    }

    /** One of the two override boxes, so a test types where an operator types. */
    M3TextField overrideFieldForTest(int index) {
        return index == 1 ? overrideFieldA : overrideFieldB;
    }

    /** Selects a staff row the way a click does, so a test can drive the actions on it. */
    void selectStaffForTest(Administrator admin) {
        selectStaffRow(admin);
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
