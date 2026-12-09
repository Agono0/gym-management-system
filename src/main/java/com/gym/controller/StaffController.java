package com.gym.controller;

import com.gym.dao.AdministratorDao;
import com.gym.dao.CustomerDao;
import com.gym.dao.TrainerDao;
import com.gym.model.Administrator;
import com.gym.model.Customer;
import com.gym.model.StaffRole;
import com.gym.model.Trainer;
import com.gym.ui.Data;
import com.gym.ui.Dialogs;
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

public class StaffController implements ScreenController {
    private static final double COMPACT_BREAKPOINT = 1100;


    @FXML private StackPane viewRoot;
    @FXML private M3TextField txtSearchStaff;
    @FXML private M3DataTable<Administrator> staffDataTable;
    @FXML private M3Timeline auditTimeline;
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
    @FXML private M3Icon navBackIcon;
    @FXML private Label roleBadge;
    @FXML private Label lblSubtitle;
    @FXML private StackPane rosterHost;

    private M3Overlay feedback;

    private Administrator selectedAdmin;

    private M3TextField overrideFieldA;
    private M3TextField overrideFieldB;

    private String pendingOverride;
    @FXML private M3Button closeSheetBtn;
    @FXML private M3Button cancelSheetBtn;
    @FXML private M3Button executeSheetBtn;

    private final List<Administrator> admins = new ArrayList<>();

    public StaffController() {
        viewRoot = FxmlSupport.load(this, "staff");
        wireView();

        feedback = UiKit.installFeedback(viewRoot);
        populateStaffTable();
        loadStaff();
        wireSearch();
        txtSearchStaff.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene != null) {
                refreshRoleBadge();
            }
        });
        auditTimeline.addItem("", I18n.tr("staff.audit.emptyTitle"),
                I18n.tr("staff.audit.emptyDetail"),
                M3Timeline.Status.PENDING);
    }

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
            roleBadge.setText(I18n.tr("staff.badge.role",
                    roleLabel(role == null ? StaffRole.STAFF : role), name));
        }
    }

    private void wireView() {
        btnTopAddStaff.setOnAction(e -> onAddStaff());
        com.gym.ui.PermissionGate.apply(btnTopAddStaff, com.gym.model.Permission.STAFF_ACCOUNT_WRITE);
        com.gym.ui.PermissionGate.apply(btnEditStaffAction, com.gym.model.Permission.STAFF_ACCOUNT_WRITE);
        com.gym.ui.PermissionGate.apply(btnResetPasswordAction, com.gym.model.Permission.STAFF_ACCOUNT_WRITE);
        com.gym.ui.PermissionGate.apply(btnToggleActiveAction, com.gym.model.Permission.STAFF_ACCOUNT_WRITE);
        com.gym.ui.PermissionGate.apply(btnDeleteStaffAction, com.gym.model.Permission.STAFF_ACCOUNT_WRITE);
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
        for (M3Button action : List.of(btnEditStaffAction, btnResetPasswordAction,
                btnToggleActiveAction, btnDeleteStaffAction, btnReassignAction,
                btnAdjustPaymentAction)) {
            action.setDisable(true);
            Tooltip.install(action, M3Tooltip.plain(I18n.tr("staff.tooltip.selectFirst")));
        }

        applyTextDirection();
        viewRoot.effectiveNodeOrientationProperty().addListener(
                (obs, oldDirection, newDirection) -> applyTextDirection());

        viewRoot.widthProperty().addListener((obs, oldWidth, newWidth) -> {
            double w = newWidth.doubleValue();
            if (w <= 0) {
                return;
            }
            javafx.application.Platform.runLater(() -> applyStaffLayout(w));
        });
        applyStaffLayout(viewRoot.getWidth());
    }

    private void applyStaffLayout(double width) {
        boolean compact = width > 0 && width < COMPACT_BREAKPOINT;
        javafx.geometry.Orientation wanted = compact
                ? javafx.geometry.Orientation.VERTICAL : javafx.geometry.Orientation.HORIZONTAL;
        if (staffSplit.getOrientation() != wanted) {
            staffSplit.setOrientation(wanted);
            staffSplit.setDividerPositions(0.55);
        }
        roleBadge.setMinWidth(0);
        lblSubtitle.setWrapText(compact);
    }

    private void applyTextDirection() {
        boolean rightToLeft = viewRoot.getEffectiveNodeOrientation() == NodeOrientation.RIGHT_TO_LEFT;
        StackPane.setAlignment(overrideSideSheet,
                rightToLeft ? Pos.CENTER_LEFT : Pos.CENTER_RIGHT);
        String arrow = rightToLeft ? "arrow_forward" : "arrow_back";
        navBackIcon.setSymbolName(arrow);
        navBackIcon.setAccessibleText(arrow);
    }

    private static Label styledLabel(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }

    private void populateStaffTable() {
        if (!staffDataTable.getColumns().isEmpty()) {
            return;
        }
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

    private void applyStaffSnapshot() {
        refreshRoster();
        updateSelectionHint();
        refreshToggleLabel();
        refreshToolbarEnabled();
    }

    private void selectStaffRow(Administrator admin) {
        selectedAdmin = admin;
        updateSelectionHint();
        refreshToggleLabel();
        refreshToolbarEnabled();
    }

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

    private void refreshToggleLabel() {
        if (selectedAdmin != null) {
            btnToggleActiveAction.setText(selectedAdmin.isActive()
                    ? I18n.tr("staff.action.disable") : I18n.tr("staff.action.enable"));
        } else {
            btnToggleActiveAction.setText(I18n.tr("staff.action.disable"));
        }
    }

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

    private void wireSearch() {
        staffDataTable.getChildren().removeIf(n -> n instanceof M3SearchBar);
        txtSearchStaff.getInput().textProperty().addListener((obs, o, query) -> refreshRoster());
    }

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
            Dialogs.setBusy(dialog, true);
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
                        Dialogs.setBusy(dialog, false);
                        String message = com.gym.ui.PermissionGate.message(error) == null
                                ? error.toString() : com.gym.ui.PermissionGate.message(error);
                        markFieldError(nameField, usernameField, passwordField, phoneField,
                                roleField, message);
                        feedback.showStatus(message);
                    });
        });
        Dialogs.show(feedback, dialog);
    }

    static StaffRole parseRole(String text) {
        String trimmed = text == null ? "" : text.trim().toUpperCase(Locale.ROOT);
        for (StaffRole role : StaffRole.values()) {
            if (role.name().equals(trimmed)) {
                return role;
            }
        }
        return null;
    }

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

    private void setSheetActionsVisible(boolean visible) {
        for (M3Button action : List.of(cancelSheetBtn, executeSheetBtn)) {
            action.setVisible(visible);
            action.setManaged(visible);
        }
    }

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

    private static void markIdError(M3TextField field) {
        field.setError(true);
        field.setSupportingText(I18n.tr("staff.error.idRequired"));
    }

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
        Dialogs.show(feedback, dialog, Dialogs.Dismiss.EXPLICIT);
    }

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

    private static String textOf(M3TextField field) {
        return field == null || field.getText() == null ? "" : field.getText();
    }

    private static void clearFieldMessage(M3TextField field) {
        if (field == null) {
            return;
        }
        field.setError(false);
        field.setSupportingText("");
    }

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

    M3Overlay feedbackForTest() {
        return feedback;
    }

    M3TextField overrideFieldForTest(int index) {
        return index == 1 ? overrideFieldA : overrideFieldB;
    }

    void selectStaffForTest(Administrator admin) {
        selectStaffRow(admin);
    }
}
