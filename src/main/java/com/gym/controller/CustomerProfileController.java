package com.gym.controller;

import com.gym.dao.CustomerDao;
import com.gym.dao.MedicalProfileDao;
import com.gym.dao.MembershipDao;
import com.gym.dao.ProgressRecordDao;
import com.gym.dao.TrainerDao;
import com.gym.dao.WorkoutProgramDao;
import com.gym.model.Customer;
import com.gym.model.MedicalProfile;
import com.gym.model.Membership;
import com.gym.model.MembershipStatus;
import com.gym.model.PlanType;
import com.gym.model.ProgressRecord;
import com.gym.model.StaffRole;
import com.gym.model.Trainer;
import com.gym.model.WorkoutProgram;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.SessionContext;
import com.gym.ui.UiKit;
import com.gym.util.PhoneUtil;
import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.M3Stylesheets;
import io.m3fx.controls.glass.GlassStyles;
import io.m3fx.controls.glass.M3GlassPane;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.controls.common.M3Tooltip;
import io.m3fx.controls.chart.M3RadarChart;
import io.m3fx.controls.common.M3Badge;
import io.m3fx.controls.data.M3StatCard;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.list.M3ListItem;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.controls.textfield.TextFieldVariant;
import javafx.scene.layout.GridPane;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CustomerProfileController implements ScreenController {

    private record ProfileSnapshot(Customer customer, Membership membership,
                                   List<ProgressRecord> progress, Trainer trainer,
                                   MedicalProfile medicalProfile, WorkoutProgram program,
                                   boolean medicalVisible, List<Trainer> trainers) {
    }

    @FXML private StackPane rootPane;
    @FXML private BorderPane mainLayout;
    @FXML private M3TopAppBar topAppBar;
    @FXML private M3IconButton btnBack;
    @FXML private M3Button btnSaveProfile;
    @FXML private StackPane identityPassHost;
    @FXML private javafx.scene.Node biometricCard;
    @FXML private M3Card biometricEmpty;
    @FXML private M3Button btnOpenRoster;
    @FXML private M3StatCard statWeight;
    @FXML private M3StatCard statBodyFat;
    @FXML private M3StatCard statTarget;
    @FXML private M3StatCard statVbt;
    @FXML private M3Button btnLogBiometric;
    @FXML private M3Card cardMedicalAlert;
    @FXML private Label lblMedicalSummary;
    @FXML private M3Button btnOpenMedical;
    @FXML private M3RadarChart radarAthleteCapacity;
    @FXML private Label lblCapacityEmpty;
    @FXML private M3Badge badgeProgramVersion;
    @FXML private Label lblProgramName;
    @FXML private Label lblProgramDetails;
    @FXML private M3Button btnViewProgram;
    @FXML private M3Button btnAssignProgram;
    @FXML private M3Badge badgeMembershipStatus;
    @FXML private Label lblPlanType;
    @FXML private Label lblPlanDates;
    @FXML private M3Button btnFreezePlan;
    @FXML private M3Button btnUnfreezePlan;
    @FXML private M3Button btnRenewPlan;
    @FXML private M3Button btnMemberStanding;
    @FXML private Label lblTrainerName;
    @FXML private Label lblTrainerSpecialization;
    @FXML private M3Button btnChangeTrainer;
    @FXML private M3TextField txtFullName;
    @FXML private M3TextField txtPhone;
    @FXML private M3TextField txtEmail;
    @FXML private M3TextField txtAddress;
    @FXML private M3TextField txtDateOfBirth;
    @FXML private M3TextField txtEmergencyName;
    @FXML private M3TextField txtEmergencyPhone;

    @FXML private BorderPane contentHost;
    @FXML private javafx.scene.layout.StackPane dossierStatus;
    @FXML private javafx.scene.Node cockpitDossier;
    @FXML private GridPane cockpitGrid;
    @FXML private VBox cockpitStack;
    private WindowSizeClass cockpitWidthClass = WindowSizeClass.EXPANDED;
    private Customer loadedCustomer;
    private MedicalProfile loadedMedical;
    private Membership loadedMembershipRef;
    private List<Trainer> trainerRoster = new ArrayList<>();

    private final M3Overlay overlay = new M3Overlay();
    private String currentMemberId = "M-\u2014";
    private final Tooltip saveDisabledHint = M3Tooltip.plain(I18n.tr("profile.tooltip.saveNeedsMember"));

    public CustomerProfileController() {
        rootPane = FxmlSupport.load(this, "customer-profile");
        wireView();
    }

    private void applyMemberPresence(boolean present) {
        biometricCard.setVisible(present);
        biometricCard.setManaged(present);
        biometricEmpty.setVisible(!present);
        biometricEmpty.setManaged(!present);
        com.gym.ui.PermissionGate.setDisabled(btnSaveProfile,
                com.gym.model.Permission.CUSTOMER_WRITE, !present);
        if (present) {
            Tooltip.uninstall(btnSaveProfile, saveDisabledHint);
        } else {
            Tooltip.install(btnSaveProfile, saveDisabledHint);
        }
    }

    private void wireView() {
        rootPane.setId("rootPane");
        mainLayout.setId("mainLayout");
        topAppBar.setId("topAppBar");
        btnBack.setId("btnBack");
        btnSaveProfile.setId("btnSaveProfile");
        btnMemberStanding.setId("btnMemberStanding");
        btnMemberStanding.setDisable(true);
        identityPassHost.setId("holographicPass");
        statWeight.setId("statWeight");
        statBodyFat.setId("statBodyFat");
        statTarget.setId("statTarget");
        statVbt.setId("statVbt");
        btnLogBiometric.setId("btnLogBiometric");
        cardMedicalAlert.setId("cardMedicalAlert");
        lblMedicalSummary.setId("lblMedicalSummary");
        btnOpenMedical.setId("btnOpenMedical");
        radarAthleteCapacity.setId("radarAthleteCapacity");
        badgeProgramVersion.setId("badgeProgramVersion");
        lblProgramName.setId("lblProgramName");
        lblProgramDetails.setId("lblProgramDetails");
        btnViewProgram.setId("btnViewProgram");
        btnAssignProgram.setId("btnAssignProgram");
        badgeMembershipStatus.setId("badgeMembershipStatus");
        lblPlanType.setId("lblPlanType");
        lblPlanDates.setId("lblPlanDates");
        btnFreezePlan.setId("btnFreezePlan");
        btnUnfreezePlan.setId("btnUnfreezePlan");
        btnRenewPlan.setId("btnRenewPlan");
        lblTrainerName.setId("lblTrainerName");
        lblTrainerSpecialization.setId("lblTrainerSpecialization");
        btnChangeTrainer.setId("btnChangeTrainer");
        txtFullName.setId("txtFullName");
        txtPhone.setId("txtPhone");
        txtEmail.setId("txtEmail");
        txtAddress.setId("txtAddress");
        txtDateOfBirth.setId("txtDateOfBirth");
        txtEmergencyName.setId("txtEmergencyName");
        txtEmergencyPhone.setId("txtEmergencyPhone");
        btnBack.setOnAction(e -> onNavigateBack());
        btnOpenRoster.setOnAction(e -> onNavigateBack());
        btnSaveProfile.setOnAction(e -> onSave());
        btnLogBiometric.setOnAction(e -> onLogBiometric());
        btnOpenMedical.setOnAction(e -> onOpenMedicalProfile());
        btnViewProgram.setOnAction(e -> onViewProgram());
        btnAssignProgram.setOnAction(e -> onAssignProgram());
        btnFreezePlan.setOnAction(e -> onFreezeMembership());
        btnUnfreezePlan.setOnAction(e -> onUnfreezeMembership());
        btnRenewPlan.setOnAction(e -> onRenewMembership());
        btnChangeTrainer.setOnAction(e -> onChangeTrainer());
        com.gym.ui.PermissionGate.apply(btnSaveProfile, com.gym.model.Permission.CUSTOMER_WRITE);
        com.gym.ui.PermissionGate.apply(btnChangeTrainer, com.gym.model.Permission.CUSTOMER_WRITE);
        com.gym.ui.PermissionGate.apply(btnLogBiometric, com.gym.model.Permission.PROGRESS_WRITE);
        com.gym.ui.PermissionGate.apply(btnAssignProgram, com.gym.model.Permission.WORKOUT_WRITE);
        com.gym.ui.PermissionGate.apply(btnFreezePlan, com.gym.model.Permission.MEMBERSHIP_WRITE);
        com.gym.ui.PermissionGate.apply(btnUnfreezePlan, com.gym.model.Permission.MEMBERSHIP_WRITE);
        com.gym.ui.PermissionGate.apply(btnRenewPlan, com.gym.model.Permission.MEMBERSHIP_WRITE);
        rootPane.getChildren().add(overlay);

        resetToEmptyState();
        populateCapacityRadar();
        renderIdentityPass();
        com.gym.ui.PermissionGate.setDisabled(btnUnfreezePlan,
                com.gym.model.Permission.MEMBERSHIP_WRITE, true);

        rootPane.widthProperty().addListener((obs, oldWidth, width) -> {
            double w = width.doubleValue();
            if (w <= 0) {
                return;
            }
            WindowSizeClass next = w < 1400 ? WindowSizeClass.COMPACT : WindowSizeClass.forWidth(w);
            if (next == cockpitWidthClass) {
                return;
            }
            cockpitWidthClass = next;
            javafx.application.Platform.runLater(this::applyCockpitLayout);
        });
    }

    private void applyCockpitLayout() {
        boolean compact = cockpitWidthClass == WindowSizeClass.COMPACT;
        javafx.scene.Node dossier = cockpitDossier;
        if (dossier instanceof ScrollPane scroll) {
            if (compact) {
                if (cockpitStack.getChildren().isEmpty()) {
                    cockpitStack.getChildren().setAll(
                            cockpitGrid.getChildren().get(0),
                            cockpitGrid.getChildren().get(1),
                            cockpitGrid.getChildren().get(2));
                }
                scroll.setContent(cockpitStack);
            } else {
                if (cockpitGrid.getChildren().isEmpty()) {
                    GridPane.setConstraints(cockpitStack.getChildren().get(0), 0, 0);
                    GridPane.setConstraints(cockpitStack.getChildren().get(1), 1, 0);
                    GridPane.setConstraints(cockpitStack.getChildren().get(2), 2, 0);
                    cockpitGrid.getChildren().setAll(cockpitStack.getChildren());
                }
                scroll.setContent(cockpitGrid);
            }
        }
    }

    @Override
    public Parent getRoot() {
        return rootPane;
    }

    public void onNavigateBack() {
        navigateViaShellRail("navCustomers",
                I18n.tr("profile.status.standaloneRoster"));
    }

    public void showMember(String memberName, String memberId) {
        int customerId = parseMemberId(memberId);
        if (customerId <= 0) {
            overlay.showStatus(I18n.tr("profile.status.badMemberId", memberId));
            return;
        }
        if (memberName != null && !memberName.isBlank()) {
            txtFullName.setText(memberName.trim());
        }
        currentMemberId = memberId.trim();
        renderIdentityPass();
        loadMember(customerId);
    }

    private static int parseMemberId(String memberId) {
        if (memberId == null) {
            return -1;
        }
        String digits = memberId.trim().replaceFirst("^M-?", "");
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void loadMember(int customerId) {
        showDossierStatus(UiKit.loadingState());
        Data.loadInPlace(contentHost,
            () -> {
                Data.ensureReady();
                StaffRole operator = SessionContext.role();
                boolean medicalVisible = MedicalProfileDao.operatorMayRead(operator);
                Customer customer = new CustomerDao().findById(customerId);
                if (customer == null) {
                    return new ProfileSnapshot(null, null, List.of(), null, null, null,
                            medicalVisible, List.of());
                }
                Membership membership = latestMembership(customerId);
                List<ProgressRecord> progress = new ProgressRecordDao().findByCustomerId(customerId);
                Trainer trainer = customer.getTrainerId() == null ? null
                        : new TrainerDao().findById(customer.getTrainerId());
                MedicalProfile medical = medicalVisible
                        ? new MedicalProfileDao().findByCustomerIdForOperator(customerId, operator)
                        : null;
                WorkoutProgram program = latestProgram(customerId);
                List<Trainer> trainers = new TrainerDao().findAll();
                return new ProfileSnapshot(customer, membership, progress, trainer, medical, program,
                        medicalVisible, trainers);
            },
            snapshot -> {
                hideDossierStatus();
                applyProfile(snapshot);
            },
            error -> showDossierStatus(UiKit.errorState(
                    error.getMessage() == null ? error.toString() : error.getMessage(),
                    () -> loadMember(customerId))));
    }

    private void showDossierStatus(javafx.scene.Node state) {
        dossierStatus.getChildren().setAll(state);
        dossierStatus.setManaged(true);
        dossierStatus.setVisible(true);
        contentHost.setMouseTransparent(true);
    }

    private void hideDossierStatus() {
        dossierStatus.getChildren().clear();
        dossierStatus.setVisible(false);
        dossierStatus.setManaged(false);
        contentHost.setMouseTransparent(false);
    }

    private static Membership latestMembership(int customerId) throws Exception {
        Membership latest = null;
        for (Membership membership : new MembershipDao().findByCustomerId(customerId)) {
            if (latest == null || isLaterEndDate(membership.getEndDate(), latest.getEndDate())) {
                latest = membership;
            }
        }
        return latest;
    }

    private static boolean isLaterEndDate(String candidate, String current) {
        if (candidate == null) {
            return false;
        }
        return current == null || candidate.compareTo(current) > 0;
    }

    private static WorkoutProgram latestProgram(int customerId) throws Exception {
        WorkoutProgram latest = null;
        for (WorkoutProgram program : new WorkoutProgramDao().findByCustomerId(customerId)) {
            if (latest == null || program.getVersion() > latest.getVersion()) {
                latest = program;
            }
        }
        return latest;
    }

    private void applyProfile(ProfileSnapshot snapshot) {
        loadedCustomer = snapshot.customer();
        loadedMedical = snapshot.medicalProfile();
        if (loadedCustomer == null) {
            resetToEmptyState();
            overlay.showStatus(I18n.tr("profile.status.noCustomer", currentMemberId));
            return;
        }
        trainerRoster = snapshot.trainers();

        txtFullName.setText(orEmpty(loadedCustomer.getFullName()));
        txtPhone.setText(orEmpty(loadedCustomer.getPhone()));
        txtEmail.setText(orEmpty(loadedCustomer.getEmail()));
        txtAddress.setText(orEmpty(loadedCustomer.getAddress()));
        txtDateOfBirth.setText(orEmpty(loadedCustomer.getDateOfBirth()));
        txtEmergencyName.setText(orEmpty(loadedCustomer.getEmergencyName()));
        txtEmergencyPhone.setText(orEmpty(loadedCustomer.getEmergencyPhone()));
        txtFullName.setError(false);
        txtPhone.setError(false);

        List<ProgressRecord> progress = snapshot.progress();
        if (progress.isEmpty()) {
            statWeight.setValue(I18n.tr("unit.kg.empty"));
            statBodyFat.setValue("-- %");
            statTarget.setValue(I18n.tr("unit.kg.empty"));
        } else {
            ProgressRecord latest = progress.stream()
                    .max(java.util.Comparator.comparing(ProgressRecord::getDate))
                    .orElse(progress.get(0));
            statWeight.setValue(I18n.tr("unit.kg", String.format("%.1f", latest.getWeightKg())));
            statBodyFat.setValue(String.format("%.1f %%", latest.getBodyFatPct()));
            statTarget.setValue(latest.getTargetWeightKg() == null
                    ? I18n.tr("unit.kg.empty") : I18n.tr("unit.kg", String.format("%.1f", latest.getTargetWeightKg())));
        }
        statVbt.setValue(I18n.tr("unit.kg.empty"));

        applyMembership(snapshot.membership());

        if (snapshot.trainer() != null) {
            lblTrainerName.setText(snapshot.trainer().getFullName());
            lblTrainerSpecialization.setText(orEmpty(snapshot.trainer().getSpecialization()));
        } else {
            lblTrainerName.setText(I18n.tr("profile.coach.unassigned"));
            lblTrainerSpecialization.setText(I18n.tr("profile.coach.none"));
        }

        MedicalProfile medical = snapshot.medicalProfile();
        if (medical == null) {
            lblMedicalSummary.setText(I18n.tr(snapshot.medicalVisible()
                    ? "profile.medical.none" : "profile.medical.restricted"));
        } else {
            lblMedicalSummary.setText(I18n.tr("profile.medical.summary",
                    I18n.bloodTypeForDisplay(medical.getBloodType()), orEmpty(medical.getConditions()),
                    orEmpty(medical.getAllergies())));
        }

        applyProgram(snapshot.program());

        applyMemberPresence(true);
        renderIdentityPass();
    }

    private void applyProgram(WorkoutProgram program) {
        if (program == null) {
            applyProgramPresence(false);
            badgeProgramVersion.setLabel("");
            lblProgramName.setText(I18n.tr("profile.program.none"));
            lblProgramDetails.setText(I18n.tr("profile.program.noneHint"));
            return;
        }
        badgeProgramVersion.setLabel("v" + program.getVersion());
        applyProgramPresence(true);
        lblProgramName.setText(program.getName());
        lblProgramDetails.setText(program.getCreatorTrainerId() > 0
                ? I18n.tr("profile.program.created", orEmpty(program.getCreatedDate()),
                        program.getCreatorTrainerId())
                : I18n.tr("profile.program.createdNoCoach", orEmpty(program.getCreatedDate())));
    }

    private void applyProgramPresence(boolean present) {
        badgeProgramVersion.setVisible(present);
        badgeProgramVersion.setManaged(present);
    }

    private void applyMembership(Membership membership) {
        refreshStandingButton();
        loadedMembershipRef = membership;
        if (membership == null) {
            badgeMembershipStatus.setText(I18n.tr("profile.plan.noPlan"));
            lblPlanType.setText(I18n.tr("profile.plan.none"));
            lblPlanDates.setText(I18n.tr("profile.plan.noneHint"));
            com.gym.ui.PermissionGate.setDisabled(btnFreezePlan,
                com.gym.model.Permission.MEMBERSHIP_WRITE, true);
            com.gym.ui.PermissionGate.setDisabled(btnUnfreezePlan,
                    com.gym.model.Permission.MEMBERSHIP_WRITE, true);
            com.gym.ui.PermissionGate.setDisabled(btnRenewPlan,
                    com.gym.model.Permission.MEMBERSHIP_WRITE, true);
            return;
        }
        MembershipStatus status = membership.getStatus() == null
                ? MembershipStatus.ACTIVE : membership.getStatus();
        badgeMembershipStatus.setText(I18n.tr("membership.status.name." + status.name()));
        lblPlanType.setText(I18n.tr("profile.plan.type", planLabel(membership.getPlan())
                + (status == MembershipStatus.FROZEN ? I18n.tr("profile.plan.frozenSuffix") : "")));
        lblPlanDates.setText(I18n.tr("profile.plan.dates", orEmpty(membership.getStartDate()),
                orEmpty(membership.getEndDate())));
        com.gym.ui.PermissionGate.setDisabled(btnFreezePlan,
                com.gym.model.Permission.MEMBERSHIP_WRITE, status != MembershipStatus.ACTIVE);
        com.gym.ui.PermissionGate.setDisabled(btnUnfreezePlan,
                com.gym.model.Permission.MEMBERSHIP_WRITE, status != MembershipStatus.FROZEN);
        com.gym.ui.PermissionGate.setDisabled(btnRenewPlan,
                com.gym.model.Permission.MEMBERSHIP_WRITE, false);
    }

    private static String planLabel(PlanType plan) {
        return switch (plan == null ? PlanType.MONTHLY : plan) {
            case MONTHLY -> I18n.tr("profile.plan.monthly");
            case QUARTERLY -> I18n.tr("profile.plan.quarterly");
            case YEARLY -> I18n.tr("profile.plan.yearly");
        };
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    private void resetToEmptyState() {
        loadedCustomer = null;
        loadedMembershipRef = null;
        txtFullName.setText("");
        txtPhone.setText("");
        txtEmail.setText("");
        txtAddress.setText("");
        txtDateOfBirth.setText("");
        txtEmergencyName.setText("");
        txtEmergencyPhone.setText("");
        statWeight.setValue(I18n.tr("unit.kg.empty"));
        statBodyFat.setValue("-- %");
        statTarget.setValue(I18n.tr("unit.kg.empty"));
        statVbt.setValue(I18n.tr("unit.kg.empty"));
        badgeMembershipStatus.setText(I18n.tr("profile.plan.noPlan"));
        lblPlanType.setText(I18n.tr("profile.plan.none"));
        lblPlanDates.setText(I18n.tr("profile.plan.emptyHint"));
        com.gym.ui.PermissionGate.setDisabled(btnFreezePlan,
                com.gym.model.Permission.MEMBERSHIP_WRITE, true);
        com.gym.ui.PermissionGate.setDisabled(btnUnfreezePlan,
                com.gym.model.Permission.MEMBERSHIP_WRITE, true);
        com.gym.ui.PermissionGate.setDisabled(btnRenewPlan,
                com.gym.model.Permission.MEMBERSHIP_WRITE, true);
        lblTrainerName.setText(I18n.tr("profile.coach.unassigned"));
        lblTrainerSpecialization.setText(I18n.tr("profile.coach.none"));
        lblMedicalSummary.setText(I18n.tr("profile.medical.none"));
        loadedMedical = null;
        applyProgram(null);
        applyMemberPresence(false);
        renderIdentityPass();
    }

    public void onSave() {
        if (loadedCustomer == null) {
            overlay.showStatus(I18n.tr("profile.status.noMember"));
            return;
        }
        String name = txtFullName.getText() == null ? "" : txtFullName.getText().trim();
        String phone = txtPhone.getText() == null ? "" : txtPhone.getText().trim();
        boolean nameOk = !name.isEmpty();
        boolean phoneOk = PhoneUtil.isValid(phone);
        txtFullName.setError(!nameOk);
        txtPhone.setError(!phoneOk);
        if (!nameOk || !phoneOk) {
            overlay.showStatus(I18n.tr("profile.status.fixFields"));
            return;
        }
        Customer toSave = loadedCustomer;
        toSave.setFullName(name);
        toSave.setPhone(phone);
        toSave.setEmail(txtEmail.getText() == null ? "" : txtEmail.getText().trim());
        toSave.setAddress(txtAddress.getText() == null ? "" : txtAddress.getText().trim());
        toSave.setDateOfBirth(txtDateOfBirth.getText() == null ? "" : txtDateOfBirth.getText().trim());
        toSave.setEmergencyName(txtEmergencyName.getText() == null ? "" : txtEmergencyName.getText().trim());
        toSave.setEmergencyPhone(txtEmergencyPhone.getText() == null ? "" : txtEmergencyPhone.getText().trim());
        Data.submit(
                () -> {
                    new CustomerDao().update(toSave);
                    return toSave;
                },
                saved -> {
                    overlay.showStatus(I18n.tr("profile.status.saved", saved.getFullName()));
                    renderIdentityPass();
                    loadMember(saved.getId());
                },
                error -> overlay.showStatus(I18n.tr("profile.status.saveFailed", error.getMessage())));
    }

    public void onLogBiometric() {
        if (loadedCustomer == null) {
            overlay.showStatus(I18n.tr("profile.status.noMember"));
            return;
        }
        M3TextField weightField = new M3TextField(I18n.tr("profile.dialog.biometric.weight"),
                TextFieldVariant.OUTLINED);
        weightField.setSupportingText(I18n.tr("profile.dialog.biometric.weightHelper"));
        M3TextField bodyFatField = new M3TextField(I18n.tr("profile.dialog.biometric.bodyFat"),
                TextFieldVariant.OUTLINED);
        bodyFatField.setSupportingText(I18n.tr("profile.dialog.biometric.bodyFatHelper"));

        M3Button cancel = M3Button.text(I18n.tr("profile.dialog.cancel"));
        M3Button save = M3Button.text(I18n.tr("profile.dialog.biometric.save"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("profile.dialog.biometric.title"),
                new VBox(12, weightField, bodyFatField), cancel, save);
        dialog.setDefaultAction(save::activate);
        save.setOnAction(e -> {
            Double weight = parseInRange(weightField, 30, 300);
            Double bodyFat = parseInRange(bodyFatField, 0, 70);
            if (weight == null || bodyFat == null) {
                return;
            }
            dialog.hide();
            Customer customer = loadedCustomer;
            Data.submit(
                    () -> {
                        List<ProgressRecord> existing =
                                new ProgressRecordDao().findByCustomerId(customer.getId());
                        ProgressRecord latest = existing.isEmpty()
                                ? null : existing.get(existing.size() - 1);
                        Double targetWeight = latest == null ? null : latest.getTargetWeightKg();
                        ProgressRecord record = new ProgressRecord(0, customer.getId(),
                                LocalDate.now().toString(), weight, bodyFat,
                                "Logged from the profile screen", targetWeight,
                                String.format("Profile log: %.1f kg at %.1f%% body fat.",
                                        weight, bodyFat));
                        new ProgressRecordDao().insert(record);
                        return record;
                    },
                    saved -> {
                        overlay.showStatus(I18n.tr("profile.status.readingSaved",
                                String.format("%.1f", saved.getWeightKg()),
                                String.format("%.1f", saved.getBodyFatPct())));
                        loadMember(customer.getId());
                    },
                    error -> overlay.showStatus(
                            I18n.tr("profile.status.readingFailed", error.getMessage())));
        });
        cancel.setOnAction(e -> dialog.hide());
        overlay.showDialog(dialog);
    }

    public void onOpenMedicalProfile() {
        M3Button close = M3Button.text(I18n.tr("profile.dialog.close"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("profile.dialog.medical.title"), medicalSummary(), close);
        close.setOnAction(e -> dialog.hide());
        dialog.setDefaultAction(close::activate);
        overlay.showDialog(dialog);
    }

    public void onViewProgram() {
        if (loadedCustomer == null) {
            overlay.showStatus(I18n.tr("profile.status.noMember"));
            return;
        }
        Customer customer = loadedCustomer;
        Data.submit(
                () -> latestProgram(customer.getId()),
                program -> {
                    if (program == null) {
                        overlay.showStatus(I18n.tr("profile.status.noProgram"));
                        return;
                    }
                    applyProgram(program);
                    M3Button close = M3Button.text(I18n.tr("profile.dialog.close"));
                    M3Dialog dialog = M3Dialog.basic(program.getName(),
                            programContent(program), close);
                    close.setOnAction(e2 -> dialog.hide());
                    dialog.setDefaultAction(close::activate);
                    overlay.showDialog(dialog);
                },
                error -> overlay.showStatus(I18n.tr("profile.status.programFailed", error.getMessage())));
    }

    public void onAssignProgram() {
        if (loadedCustomer == null) {
            overlay.showStatus(I18n.tr("profile.status.noMember"));
            return;
        }
        if (loadedCustomer.getTrainerId() == null) {
            overlay.showStatus(I18n.tr("profile.status.needCoach"));
            return;
        }
        M3Menu menu = new M3Menu();
        menu.item(I18n.tr("profile.program.template", I18n.tr("profile.program.hypertrophy")),
                () -> assignProgram(I18n.tr("profile.program.hypertrophy"),
                        I18n.tr("profile.program.hypertrophyDesc")));
        menu.item(I18n.tr("profile.program.template", I18n.tr("profile.program.vbt")),
                () -> assignProgram(I18n.tr("profile.program.vbt"),
                        I18n.tr("profile.program.vbtDesc")));
        menu.item(I18n.tr("profile.program.template", I18n.tr("profile.program.rehab")),
                () -> assignProgram(I18n.tr("profile.program.rehab"),
                        I18n.tr("profile.program.rehabDesc")));
        showMenuBelow(btnAssignProgram, menu, I18n.tr("profile.status.programWindow"));
    }

    private void assignProgram(String templateName, String templateDescription) {
        Customer customer = loadedCustomer;
        String name = I18n.tr("profile.program.template", templateName);
        String description = I18n.tr("profile.program.templateDesc", templateDescription);
        Data.submit(
                () -> {
                    List<WorkoutProgram> existing =
                            new WorkoutProgramDao().findByCustomerId(customer.getId());
                    int nextVersion = 1;
                    for (WorkoutProgram program : existing) {
                        nextVersion = Math.max(nextVersion, program.getVersion() + 1);
                    }
                    WorkoutProgram program = new WorkoutProgram(0, customer.getId(),
                            customer.getTrainerId(), name, description, nextVersion,
                            LocalDate.now().toString());
                    new WorkoutProgramDao().insert(program);
                    return program;
                },
                program -> {
                    applyProgram(program);
                    lblProgramDetails.setText(I18n.tr("profile.program.assignedTemplateNow"));
                    overlay.showStatus(I18n.tr("profile.status.assigned",
                            program.getName(), program.getVersion()));
                },
                error -> overlay.showStatus(I18n.tr("profile.status.assignFailed", error.getMessage())));
    }

    private com.gym.data.MemberStanding currentStanding = com.gym.data.MemberStanding.ACTIVE;

    private void refreshStandingButton() {
        if (btnMemberStanding == null || loadedCustomer == null) {
            return;
        }
        int customerId = loadedCustomer.getId();
        Data.submit(() -> com.gym.data.MemberLifecycle.standingOf(customerId),
                this::applyStandingButton,
                error -> {
                });
    }

    private void applyStandingButton(com.gym.data.MemberStanding standing) {
        if (btnMemberStanding == null) {
            return;
        }
        currentStanding = standing;
        btnMemberStanding.setId("btnMemberStanding");
        String action = switch (standing) {
            case INACTIVE -> "profile.action.reinstate";
            case SUSPENDED -> "profile.action.unsuspend";
            default -> "profile.action.suspend";
        };
        btnMemberStanding.setText(I18n.tr(action));
        btnMemberStanding.setOnAction(e -> onMemberStanding());
        com.gym.ui.PermissionGate.setDisabled(btnMemberStanding,
                com.gym.model.Permission.CUSTOMER_WRITE, false);
    }

    public void onMemberStanding() {
        if (loadedCustomer == null) {
            overlay.showStatus(I18n.tr("profile.status.noMember"));
            return;
        }
        int customerId = loadedCustomer.getId();
        boolean back = currentStanding == com.gym.data.MemberStanding.SUSPENDED
                || currentStanding == com.gym.data.MemberStanding.INACTIVE;
        if (back) {
            Data.submit(() -> {
                com.gym.data.MemberLifecycle.reinstate(customerId);
                return null;
            },
                    done -> {
                        overlay.showStatus(I18n.tr("profile.status.reinstated"));
                        loadMember(customerId);
                    },
                    error -> overlay.showStatus(I18n.tr("profile.status.reinstateFailed",
                            error.getMessage())));
            return;
        }
        Data.submit(() -> com.gym.data.MemberLifecycle.suspend(customerId),
                frozen -> {
                    overlay.showStatus(I18n.tr("profile.status.suspended", frozen));
                    loadMember(customerId);
                },
                error -> overlay.showStatus(I18n.tr("profile.status.suspendFailed",
                        error.getMessage())));
    }

    public void onFreezeMembership() {
        Membership membership = loadedMembershipRef;
        if (membership == null) {
            overlay.showStatus(I18n.tr("profile.status.noMembership"));
            return;
        }
        M3TextField daysField = new M3TextField(I18n.tr("profile.dialog.freeze.prompt"),
                TextFieldVariant.OUTLINED);
        daysField.setSupportingText(I18n.tr("profile.dialog.freeze.helper"));
        M3Button cancel = M3Button.text(I18n.tr("profile.dialog.freeze.cancel"));
        M3Button freeze = M3Button.text(I18n.tr("profile.dialog.freeze.confirm"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("profile.dialog.freeze.title"),
                new VBox(10,
                        new Label(I18n.tr("profile.dialog.freeze.body")),
                        daysField),
                cancel, freeze);
        dialog.setDefaultAction(freeze::activate);
        freeze.setOnAction(e -> {
            Double daysValue = parseInRange(daysField, 1, 365);
            if (daysValue == null) {
                return;
            }
            int days = daysValue.intValue();
            dialog.hide();
            Data.submit(
                    () -> {
                        Membership current = new MembershipDao().findById(membership.getId());
                        if (current == null) {
                            throw new com.gym.exception.ValidationException(
                                    I18n.tr("profile.error.membershipGone"));
                        }
                        current.setStatus(MembershipStatus.FROZEN);
                        current.setFrozenDays(days);
                        new MembershipDao().update(current);
                        return current;
                    },
                    frozen -> {
                        overlay.showStatus(I18n.tr("profile.status.frozen", days));
                        loadMember(loadedCustomer.getId());
                    },
                    error -> overlay.showStatus(I18n.tr("profile.status.freezeFailed", error.getMessage())));
        });
        cancel.setOnAction(e -> dialog.hide());
        overlay.showDialog(dialog);
    }

    public void onUnfreezeMembership() {
        Membership membership = loadedMembershipRef;
        if (membership == null) {
            overlay.showStatus(I18n.tr("profile.status.noMembership"));
            return;
        }
        Data.submit(
                () -> {
                    Membership current = new MembershipDao().findById(membership.getId());
                    if (current == null) {
                        throw new com.gym.exception.ValidationException(
                                I18n.tr("profile.error.membershipGone"));
                    }
                    if (current.getStatus() != MembershipStatus.FROZEN) {
                        throw new com.gym.exception.ValidationException(
                                I18n.tr("profile.error.unfreezeState"));
                    }
                    LocalDate newEnd = LocalDate.parse(current.getEndDate())
                            .plusDays(Math.min(current.getFrozenDays(), MembershipDao.MAX_FROZEN_DAYS));
                    current.setEndDate(newEnd.toString());
                    current.setFrozenDays(0);
                    current.setStatus(MembershipStatus.ACTIVE);
                    new MembershipDao().update(current);
                    return current;
                },
                unfrozen -> {
                    overlay.showStatus(I18n.tr("profile.status.unfrozen",
                            unfrozen.getEndDate()));
                    loadMember(loadedCustomer.getId());
                },
                error -> overlay.showStatus(I18n.tr("profile.status.unfreezeFailed", error.getMessage())));
    }

    public void onRenewMembership() {
        Membership membership = loadedMembershipRef;
        if (membership == null) {
            overlay.showStatus(I18n.tr("profile.status.noMembership"));
            return;
        }
        M3Button cancel = M3Button.text(I18n.tr("profile.dialog.renew.cancel"));
        M3Button renew = M3Button.text(I18n.tr("profile.dialog.renew.confirm",
                planLabel(membership.getPlan())));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("profile.dialog.renew.title",
                        planLabel(membership.getPlan()).toLowerCase(Locale.ROOT)),
                new Label(I18n.tr("profile.dialog.renew.body")),
                cancel, renew);
        dialog.setDefaultAction(renew::activate);
        renew.setOnAction(e -> {
            dialog.hide();
            Data.submit(
                    () -> {
                        Membership current = new MembershipDao().findById(membership.getId());
                        if (current == null) {
                            throw new com.gym.exception.ValidationException(
                                    I18n.tr("profile.error.membershipGone"));
                        }
                        if (current.getStatus() == MembershipStatus.CANCELLED) {
                            throw new com.gym.exception.ValidationException(
                                    I18n.tr("profile.error.renewCancelled"));
                        }
                        LocalDate baseDate = MembershipDao.termBase(
                                LocalDate.parse(current.getEndDate()), LocalDate.now());
                        current.setEndDate(baseDate.plusDays(planDays(current.getPlan()))
                                .toString());
                        current.setStatus(MembershipStatus.ACTIVE);
                        new MembershipDao().update(current);
                        return current;
                    },
                    renewed -> {
                        overlay.showStatus(I18n.tr("profile.status.renewed",
                                renewed.getEndDate()));
                        loadMember(loadedCustomer.getId());
                    },
                    error -> overlay.showStatus(I18n.tr("profile.status.renewFailed", error.getMessage())));
        });
        cancel.setOnAction(e -> dialog.hide());
        overlay.showDialog(dialog);
    }

    private static int planDays(PlanType plan) {
        return switch (plan == null ? PlanType.MONTHLY : plan) {
            case MONTHLY -> 30;
            case QUARTERLY -> 90;
            case YEARLY -> 365;
        };
    }

    public void onChangeTrainer() {
        if (loadedCustomer == null) {
            overlay.showStatus(I18n.tr("profile.status.noMember"));
            return;
        }
        M3Menu menu = new M3Menu();
        for (Trainer trainer : trainerRoster) {
            menu.item(trainer.getFullName() + " — " + orEmpty(trainer.getSpecialization()),
                    () -> assignTrainer(trainer));
        }
        if (loadedCustomer.getTrainerId() != null) {
            menu.divider();
            menu.item(I18n.tr("profile.menu.unassignCoach"), this::unassignTrainer);
        }
        showMenuBelow(btnChangeTrainer, menu, I18n.tr("profile.status.coachWindow"));
    }

    private void assignTrainer(Trainer trainer) {
        Customer customer = loadedCustomer;
        Data.submit(
                () -> {
                    customer.setTrainerId(trainer.getId());
                    new CustomerDao().update(customer);
                    return trainer;
                },
                assigned -> {
                    overlay.showStatus(I18n.tr("profile.status.coachAssigned",
                            assigned.getFullName()));
                    loadMember(customer.getId());
                },
                error -> overlay.showStatus(I18n.tr("profile.status.coachAssignFailed", error.getMessage())));
    }

    private void unassignTrainer() {
        Customer customer = loadedCustomer;
        Data.submit(
                () -> {
                    customer.setTrainerId(null);
                    new CustomerDao().update(customer);
                    return customer;
                },
                updated -> {
                    overlay.showStatus(I18n.tr("profile.status.coachUnassigned", updated.getFullName()));
                    loadMember(updated.getId());
                },
                error -> overlay.showStatus(I18n.tr("profile.status.coachUnassignFailed", error.getMessage())));
    }

    private void populateCapacityRadar() {
        radarAthleteCapacity.getAxes().addAll(
                I18n.tr("profile.axis.strength"), I18n.tr("profile.axis.endurance"),
                I18n.tr("profile.axis.mobility"), I18n.tr("profile.axis.power"),
                I18n.tr("profile.axis.core"), I18n.tr("profile.axis.balance"));
        radarAthleteCapacity.setMaxValue(100);
        boolean hasSeries = !radarAthleteCapacity.getSeriesList().isEmpty();
        radarAthleteCapacity.setVisible(hasSeries);
        radarAthleteCapacity.setManaged(hasSeries);
        lblCapacityEmpty.setVisible(!hasSeries);
        lblCapacityEmpty.setManaged(!hasSeries);
    }

    private static M3GlassPane glassCard(javafx.scene.Node content) {
        return GlassStyles.defaultSurface(content,
                M3Stylesheets.getLatestTheme().get(ColorRole.SURFACE_CONTAINER));
    }

    private void renderIdentityPass() {
        String name = txtFullName.getText() == null || txtFullName.getText().isBlank()
                ? (loadedCustomer == null ? I18n.tr("profile.pass.noMember")
                    : loadedCustomer.getFullName())
                : txtFullName.getText().trim();
        Label nameLabel = new Label(name);
        nameLabel.getStyleClass().addAll("m3-list-headline", "title-large");
        String membershipCopy = loadedMembershipRef == null ? I18n.tr("profile.plan.none")
                : I18n.tr("profile.pass.membership", badgeMembershipStatus.getText(),
                        planLabel(loadedMembershipRef.getPlan()));
        Label meta = new Label(loadedCustomer == null
                ? I18n.tr("profile.pass.metaNone")
                : I18n.tr("profile.pass.meta", currentMemberId, membershipCopy));
        meta.getStyleClass().add("m3-list-supporting");
        meta.setWrapText(true);
        meta.prefWidthProperty().bind(javafx.beans.binding.Bindings.max(120.0,
                identityPassHost.widthProperty().subtract(48)));
        VBox passBody = new VBox(6, nameLabel, meta);
        passBody.setPadding(new javafx.geometry.Insets(14, 24, 16, 24));
        passBody.setAlignment(javafx.geometry.Pos.TOP_LEFT);
        identityPassHost.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        identityPassHost.getChildren().setAll(glassCard(passBody));
    }

    private VBox programContent(WorkoutProgram program) {
        VBox box = new VBox(10);
        box.setPrefWidth(380);
        box.getChildren().add(listItem("stats", I18n.tr("profile.program.version"),
                I18n.tr("profile.program.versionDetail", program.getVersion(),
                        orEmpty(program.getCreatedDate()))));
        box.getChildren().add(listItem("event", I18n.tr("profile.program.sessions"),
                orEmpty(program.getExercises())));
        box.getChildren().add(listItem("person", I18n.tr("profile.program.creator"),
                I18n.tr("profile.program.creatorDetail", program.getCreatorTrainerId())));
        return box;
    }

    private VBox medicalSummary() {
        VBox box = new VBox(10);
        box.setPrefWidth(380);
        StaffRole operator = SessionContext.role();
        if (!MedicalProfileDao.operatorMayRead(operator)) {
            box.getChildren().add(listItem("lock", I18n.tr("profile.medical.restrictedTitle"),
                    I18n.tr("profile.medical.restricted")));
            return box;
        }
        MedicalProfile medical = loadedMedical;
        if (medical == null) {
            box.getChildren().add(listItem("favorite", I18n.tr("profile.medical.noneTitle"),
                    I18n.tr("profile.medical.noneDetail")));
            return box;
        }
        box.getChildren().addAll(
                listItem("favorite", I18n.tr("profile.medical.conditions"),
                        orEmpty(medical.getConditions())),
                listItem("info", I18n.tr("profile.medical.allergies"),
                        orEmpty(medical.getAllergies())),
                listItem("person", I18n.tr("profile.medical.physician"),
                        orEmpty(medical.getDoctorName()) + " · " + orEmpty(medical.getDoctorPhone())),
                listItem("stats", I18n.tr("profile.medical.notes"), orEmpty(medical.getNotes())));
        return box;
    }

    private M3ListItem listItem(String symbol, String headline, String supporting) {
        M3ListItem item = new M3ListItem(headline, supporting, M3ListItem.TWO_LINES);
        item.setLeading(M3Icon.symbol(symbol));
        return item;
    }

    private void showMenuBelow(Node anchor, M3Menu menu, String fallback) {
        if (anchor.getScene() == null || anchor.getScene().getWindow() == null) {
            overlay.showStatus(fallback);
            return;
        }
        menu.showBelow(anchor);
    }

    private Double parseInRange(M3TextField field, double min, double max) {
        try {
            double value = Double.parseDouble(field.getText().trim());
            if (value >= min && value <= max) {
                field.setError(false);
                return value;
            }
        } catch (NumberFormatException ignored) {
        }
        field.setError(true);
        return null;
    }

    private void navigateViaShellRail(String railButtonId, String fallbackText) {
        Node railButton = findInScene(railButtonId);
        if (railButton instanceof javafx.scene.control.ToggleButton button && !button.isDisabled()) {
            boolean wasSelected = button.isSelected();
            button.fire();
            if (wasSelected) {
                button.setSelected(true);
            }
            return;
        }
        overlay.showStatus(fallbackText);
    }

    private Node findInScene(String id) {
        if (rootPane.getScene() == null) {
            return null;
        }
        Parent sceneRoot = rootPane.getScene().getRoot();
        return sceneRoot == null ? null : findById(sceneRoot, id);
    }

    private Node findById(Parent parent, String id) {
        if (id.equals(parent.getId())) {
            return parent;
        }
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (id.equals(child.getId())) {
                return child;
            }
            if (child instanceof Parent childParent) {
                Node found = findById(childParent, id);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

}
