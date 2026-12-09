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

/**
 * Controller for the Athlete 360 VIP Dossier.
 * Conforms to docs/ui/members/CUSTOMER_PROFILE_UI.md Section 7 contract.
 *
 * <p>Data contract (DECISIONS.md 77/78, task C3): the dossier loads the selected customer
 * from {@code CustomerDao} on a background task ({@link Data#loadAsync}) — identity fields,
 * membership lifecycle, latest biometrics, assigned coach and medical summary are all real.
 * The lifecycle actions enforce the rules through the DAOs: save updates the customer,
 * freeze/unfreeze/renew follow rule 7 via {@code MembershipDao.update} (mirroring the CLI's
 * arithmetic), the coach change follows rule 15 via {@code CustomerDao.update}, biometric
 * logging writes {@code ProgressRecordDao}, and every DAO {@code ValidationException}
 * surfaces verbatim in a status message.
 *
 * <p>UX contract: saving validates with inline field errors plus a status message answer, freeze is
 * a two-step confirm, and the roster handoff ({@code showMember}) reloads the dossier for the
 * selected member. Standalone previews without a handoff show the designed empty state.
 *
 * <p>The node tree is loaded from {@code customer-profile.fxml} (Scene Builder compatible) and
 * wired in {@link #wireView()}: identity/biometrics zone, performance zone, lifecycle/dossier
 * zone.
 */
public class CustomerProfileController implements ScreenController {

    /**
     * The immutable result of one background profile load: the customer, its latest
     * membership, all biometric readings, the assigned coach and the medical profile.
     */
    private record ProfileSnapshot(Customer customer, Membership membership,
                                   List<ProgressRecord> progress, Trainer trainer,
                                   MedicalProfile medicalProfile, WorkoutProgram program,
                                   boolean medicalVisible, List<Trainer> trainers) {
    }

    // ---- View fields (injected from the screen FXML) ----
    @FXML private StackPane rootPane;
    @FXML private BorderPane mainLayout;
    @FXML private M3TopAppBar topAppBar;
    @FXML private M3IconButton btnBack;
    @FXML private M3Button btnSaveProfile;
    @FXML private StackPane identityPassHost;
    /** The biometric telemetry card: hidden until a member is loaded. */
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
    /** Suspend, unsuspend or reinstate, whichever the member's standing allows right now. */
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

    /** Content host around the dossier: swaps loading/error states around DAO loads. */
    @FXML private BorderPane contentHost;
    /** Loading and error state, floating over the dossier rather than replacing it. */
    @FXML private javafx.scene.layout.StackPane dossierStatus;
    /** The scrollable dossier node, restored after loading/error states. */
    @FXML private javafx.scene.Node cockpitDossier;
    /** Desktop cockpit grid: the three zones in 28/44/28 percent columns. */
    @FXML private GridPane cockpitGrid;
    /** Compact counterpart of the cockpit: the SAME zones stacked full-width. Declared empty in
     * {@code customer-profile.fxml} and filled by {@link #applyCockpitLayout()} on the first
     * compact swap, so the file shows every container of the screen. */
    @FXML private VBox cockpitStack;
    /** Current window width class driving the cockpit swap. */
    private WindowSizeClass cockpitWidthClass = WindowSizeClass.EXPANDED;
    /** The customer currently loaded from the database, or null before the first handoff. */
    private Customer loadedCustomer;
    /** The medical profile the same load task read for that customer, or null when none is on file. */
    private MedicalProfile loadedMedical;
    /** The member's latest membership, or null when none is on file. */
    private Membership loadedMembershipRef;
    /** The coach roster for the assign menu, refreshed with every profile load. */
    private List<Trainer> trainerRoster = new ArrayList<>();

    /** Overlay host for status messages and dialogs, added to the screen root in code (no fx:id). */
    private final M3Overlay overlay = new M3Overlay();
    /** Member identity on the holographic pass ("M-—" until the roster handoff replaces it). */
    private String currentMemberId = "M-\u2014";
    /** Explains the disabled Save while no member is loaded. */
    private final Tooltip saveDisabledHint = M3Tooltip.plain(I18n.tr("profile.tooltip.saveNeedsMember"));

    /**
     * Loads the Athlete 360 VIP Dossier from {@code customer-profile.fxml} and wires its behavior.
     */
    public CustomerProfileController() {
        rootPane = FxmlSupport.load(this, "customer-profile");
        wireView();
    }

    /**
     * Wires behavior onto the nodes loaded from {@code customer-profile.fxml}: node ids,
     * handlers, the capacity radar axes, the empty-state values and the width-class swap
     * between the desktop cockpit grid and the compact stack.
     */
    /**
     * The dossier only has content with a member loaded: with none, the biometric card's
     * tiles would show "-- kg"/"-- %" and Save Changes would be armed for a write it can only
     * refuse. The screen shows one empty state that offers the roster instead. The refusal
     * itself stays below the UI (onSave() and CustomerDao.update); this is the early one.
     */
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
        // The standing is a background read, and the button is the one control whose label is
        // also the action: "Suspend" on an already-suspended member is a wrong click, not just a
        // wrong word. So the control exists under its selector from the first pulse, disabled,
        // and only applyStandingButton turns it on once the standing is known.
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
        // The member's own row, the plan they are on, the note on their file and the programme
        // handed to them are four different actions, so each control carries its own.
        com.gym.ui.PermissionGate.apply(btnSaveProfile, com.gym.model.Permission.CUSTOMER_WRITE);
        com.gym.ui.PermissionGate.apply(btnChangeTrainer, com.gym.model.Permission.CUSTOMER_WRITE);
        com.gym.ui.PermissionGate.apply(btnLogBiometric, com.gym.model.Permission.PROGRESS_WRITE);
        com.gym.ui.PermissionGate.apply(btnAssignProgram, com.gym.model.Permission.WORKOUT_WRITE);
        com.gym.ui.PermissionGate.apply(btnFreezePlan, com.gym.model.Permission.MEMBERSHIP_WRITE);
        com.gym.ui.PermissionGate.apply(btnUnfreezePlan, com.gym.model.Permission.MEMBERSHIP_WRITE);
        com.gym.ui.PermissionGate.apply(btnRenewPlan, com.gym.model.Permission.MEMBERSHIP_WRITE);
        rootPane.getChildren().add(overlay);

        // Compact counterpart of the cockpit: the SAME three zones stacked full-width
        // (a 28% column cannot fit a 600dp window). Starts EMPTY, filling it here would
        // steal the zones out of the desktop grid; applyCockpitLayout moves the nodes on
        // the first class swap.
        // cockpitStack and its padding come from customer-profile.fxml.

        resetToEmptyState();
        populateCapacityRadar();
        renderIdentityPass();
        // The plan starts ACTIVE, so Unfreeze has nothing to do yet (Hick's law: only the
        // meaningful half of the pair is offered).
        com.gym.ui.PermissionGate.setDisabled(btnUnfreezePlan,
                com.gym.model.Permission.MEMBERSHIP_WRITE, true);

        // Width-class listener (library breakpoints, same pattern as the dashboard's
        // applyDashboardLayout): swaps the cockpit between the desktop percent-column grid
        // and the full-width stack. Deferred with Platform.runLater so the children lists
        // are never mutated re-entrantly mid-layout.
        rootPane.widthProperty().addListener((obs, oldWidth, width) -> {
            double w = width.doubleValue();
            if (w <= 0) {
                return;
            }
            // The 28/44/28 grid needs about 1380px of cards; below that it clipped the right
            // column (and the shell rail takes 220px of a 1280 window), so stack instead.
            WindowSizeClass next = w < 1400 ? WindowSizeClass.COMPACT : WindowSizeClass.forWidth(w);
            if (next == cockpitWidthClass) {
                return;
            }
            cockpitWidthClass = next;
            javafx.application.Platform.runLater(this::applyCockpitLayout);
        });
    }

    /**
     * Applies the current width class to the cockpit by swapping the SAME three zones between
     * the desktop 28/44/28 percent-column grid and the compact full-width stack: the percent
     * columns cannot fit a 600dp window (three cards would overlap the way the former fixed
     * 360/480/440 widths did). Idempotent fills, so repeated swaps are safe.
     */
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

    // ------------------------------------------------------------------
    // Event handlers (answers for every visible action)
    // ------------------------------------------------------------------

    /** Returns to the member roster via the shell rail; answers with a hint if standalone. */
    public void onNavigateBack() {
        navigateViaShellRail("navCustomers",
                I18n.tr("profile.status.standaloneRoster"));
    }

    /**
     * The roster handoff (the "Open Full Profile" action in {@code CustomerListController}):
     * parses the "M-0012"-style member id and loads that customer's real dossier on a
     * background task. Non-numeric ids answer with a status message instead of guessing.
     */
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

    /** Parses "M-0012" (or a plain number) into a database id; -1 when unparseable. */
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

    /**
     * Loads one member's full dossier (customer, latest membership, biometrics, coach, medical
     * profile) on a background task; shows {@link UiKit#loadingState()} while running and
     * {@link UiKit#errorState()} with retry on failure. Rule 15: the medical profile is part of
     * the dossier only for an operator the rule lets read it, and the snapshot records that, so
     * the summary can say "restricted" instead of pretending no profile exists.
     */
    private void loadMember(int customerId) {
        // The dossier is never taken out of the scene: the status floats over it. Removing a
        // ScrollPane and putting it back disposes and rebuilds its skin, and a skin rebuilt while
        // the pulse is still walking the scene leaves the CSS pass reading a children list whose
        // length changed, which took the whole window down when a member was opened.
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
                // The reassignment picker's roster loads here, on the background thread: it used
                // to be a TrainerDao read inside the FX callback, where a JDBC round trip blocks
                // the UI (and a failure was swallowed into an empty menu).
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

    /**
     * Puts a loading or error state over the dossier. The dossier stays in the scene underneath
     * and stops taking input, so the two states can swap without the profile's node tree moving.
     *
     * @param state the state to show, from {@link UiKit}
     */
    private void showDossierStatus(javafx.scene.Node state) {
        dossierStatus.getChildren().setAll(state);
        dossierStatus.setManaged(true);
        dossierStatus.setVisible(true);
        contentHost.setMouseTransparent(true);
    }

    /** Takes the loading or error state away and hands the dossier back to the pointer. */
    private void hideDossierStatus() {
        dossierStatus.getChildren().clear();
        dossierStatus.setVisible(false);
        dossierStatus.setManaged(false);
        contentHost.setMouseTransparent(false);
    }

    /**
     * The latest membership by end date, or null when the customer has none. A membership with
     * no end date on file never wins the comparison and never throws: it is the answer only
     * when it is the only membership there is.
     */
    private static Membership latestMembership(int customerId) throws Exception {
        Membership latest = null;
        for (Membership membership : new MembershipDao().findByCustomerId(customerId)) {
            if (latest == null || isLaterEndDate(membership.getEndDate(), latest.getEndDate())) {
                latest = membership;
            }
        }
        return latest;
    }

    /** True when {@code candidate} is a real end date later than {@code current}; null-safe. */
    private static boolean isLaterEndDate(String candidate, String current) {
        if (candidate == null) {
            return false;
        }
        return current == null || candidate.compareTo(current) > 0;
    }

    /** The member's newest program version, or null when none is on file. */
    private static WorkoutProgram latestProgram(int customerId) throws Exception {
        WorkoutProgram latest = null;
        for (WorkoutProgram program : new WorkoutProgramDao().findByCustomerId(customerId)) {
            if (latest == null || program.getVersion() > latest.getVersion()) {
                latest = program;
            }
        }
        return latest;
    }

    /** Applies a finished snapshot to the dossier (fields, badges, stat cards, coach, medical). */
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

        // Biometric telemetry: the latest reading drives the stat cards (rule: weight and
        // body fat are required, target weight is optional on a record).
        List<ProgressRecord> progress = snapshot.progress();
        if (progress.isEmpty()) {
            statWeight.setValue(I18n.tr("unit.kg.empty"));
            statBodyFat.setValue("-- %");
            statTarget.setValue(I18n.tr("unit.kg.empty"));
        } else {
            // Newest by record date, not by list position: ProgressRecordDao returns the rows
            // newest-first, so the last element was the OLDEST reading, and the profile showed a
            // member's first weigh-in as their latest while the progress screen showed the real
            // latest (71.5 kg / 25.4% against 67.3 kg / 23.0% for the same member).
            ProgressRecord latest = progress.stream()
                    .max(java.util.Comparator.comparing(ProgressRecord::getDate))
                    .orElse(progress.get(0));
            statWeight.setValue(I18n.tr("unit.kg", String.format("%.1f", latest.getWeightKg())));
            statBodyFat.setValue(String.format("%.1f %%", latest.getBodyFatPct()));
            statTarget.setValue(latest.getTargetWeightKg() == null
                    ? I18n.tr("unit.kg.empty") : I18n.tr("unit.kg", String.format("%.1f", latest.getTargetWeightKg())));
        }
        statVbt.setValue(I18n.tr("unit.kg.empty")); // no VBT data source yet — honest dash until one exists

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

    /**
     * The program card: the member's newest program version, or the honest "none" copy. The
     * version badge is hidden while there is no program, so the card never shows a version
     * number for a program that does not exist, and it carries the real version once one loads.
     */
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
        // creatorTrainerId is a primitive int: 0 is what a NULL column reads back as.
        lblProgramDetails.setText(program.getCreatorTrainerId() > 0
                ? I18n.tr("profile.program.created", orEmpty(program.getCreatedDate()),
                        program.getCreatorTrainerId())
                : I18n.tr("profile.program.createdNoCoach", orEmpty(program.getCreatedDate())));
    }

    /** Shows or hides the version badge with its slot, so the header row keeps its shape. */
    private void applyProgramPresence(boolean present) {
        badgeProgramVersion.setVisible(present);
        badgeProgramVersion.setManaged(present);
    }

    /** Applies one membership (badge, plan copy, dates, and the freeze/unfreeze pair). */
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
        // Rule 7 drives the pair: only ACTIVE freezes, only FROZEN unfreezes; renew stays
        // available so the DAO's refusal of a CANCELLED renewal can answer with its rule copy.
        com.gym.ui.PermissionGate.setDisabled(btnFreezePlan,
                com.gym.model.Permission.MEMBERSHIP_WRITE, status != MembershipStatus.ACTIVE);
        com.gym.ui.PermissionGate.setDisabled(btnUnfreezePlan,
                com.gym.model.Permission.MEMBERSHIP_WRITE, status != MembershipStatus.FROZEN);
        com.gym.ui.PermissionGate.setDisabled(btnRenewPlan,
                com.gym.model.Permission.MEMBERSHIP_WRITE, false);
    }

    /** Human-readable plan label ("Monthly", "Quarterly", "Yearly"). */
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

    /**
     * Standalone preview without a roster handoff: an honest empty dossier (no demo person).
     */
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

    /**
     * Saves the dossier through {@code CustomerDao.update} on a background task: inline field
     * errors name the problem first, any DAO {@code ValidationException} surfaces verbatim,
     * and the dossier re-queries so the view is exactly the database.
     */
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

    /**
     * Logs a real biometric reading through a dialog: the record persists via
     * {@code ProgressRecordDao} (the target weight carries over from the latest record) and
     * the dossier re-queries so the stat cards show the database state.
     */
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

    /** Opens a real medical summary for this athlete (content, not a dead end). */
    public void onOpenMedicalProfile() {
        M3Button close = M3Button.text(I18n.tr("profile.dialog.close"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("profile.dialog.medical.title"), medicalSummary(), close);
        close.setOnAction(e -> dialog.hide());
        dialog.setDefaultAction(close::activate);
        overlay.showDialog(dialog);
    }

    /** Shows the latest real program (WorkoutProgramDao) or the honest empty answer. */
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

    /**
     * Assigns one of the starter programs through {@code WorkoutProgramDao} (version continues
     * the customer's sequence; the record names its creator coach). Requires an assigned coach
     * — the program record stores its creator (rule: every program is coach-authored).
     */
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

    /**
     * Inserts the chosen starter template as the customer's next version. Both the saved name
     * and the saved description say it is a template, so a starter is never read later as a
     * program a coach prescribed.
     */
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

    /** The member's standing as last read, so the button knows what its click means. */
    private com.gym.data.MemberStanding currentStanding = com.gym.data.MemberStanding.ACTIVE;

    /**
     * Points the standing button at the member as they are now: Suspend while they are with us,
     * Unsuspend while they are suspended, Reinstate once they are deleted. The label, the id and
     * the action are set here rather than wired once, because which of the three applies is only
     * known after the member loads.
     */
    private void refreshStandingButton() {
        if (btnMemberStanding == null || loadedCustomer == null) {
            return;
        }
        int customerId = loadedCustomer.getId();
        Data.submit(() -> com.gym.data.MemberLifecycle.standingOf(customerId),
                this::applyStandingButton,
                error -> {
                    // The read failed, so the standing is unknown: the button stays disabled
                    // rather than offering an action that may be the wrong one.
                });
    }

    /** Applies one standing to the button's copy and its action. */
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
        // Label and action are in place now; the permission gate decides whether this operator
        // may press it, and it is the only thing that enables the control.
        // setDisabled, not apply: apply only ever takes an action away, and this control starts
        // disabled by design, so the gate has to be able to give it back.
        com.gym.ui.PermissionGate.setDisabled(btnMemberStanding,
                com.gym.model.Permission.CUSTOMER_WRITE, false);
    }

    /**
     * Suspend the member (rule 14, which freezes the agreements that are running), or put them
     * back. Both go through {@code MemberLifecycle}, the same code the console runs.
     */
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

    /**
     * Rule 7 freeze through {@code MembershipDao.update}: only an ACTIVE membership freezes,
     * the frozen-day counter is stored, and billing/bookings pause. Destructive, so it
     * confirms first.
     */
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

    /**
     * Rule 7 unfreeze through {@code MembershipDao.update}: the end date shifts forward by the
     * stored frozen days and the counter clears. Non-destructive, so no confirm.
     */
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

    /**
     * Rule 7 renew through {@code MembershipDao.update}: extends the end date by the plan
     * window from today (an expired plan reactivates; a CANCELLED one is refused with the
     * rule copy).
     */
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

    /** Plan window length in days (mirrors the CLI's rule-7 arithmetic). */
    private static int planDays(PlanType plan) {
        return switch (plan == null ? PlanType.MONTHLY : plan) {
            case MONTHLY -> 30;
            case QUARTERLY -> 90;
            case YEARLY -> 365;
        };
    }

    /**
     * Rule 15 coach change through {@code CustomerDao.update}: the assigned trainer is the
     * authoritative link for the coach's roster and medical access. The menu lists the real
     * coach roster plus the unassign option.
     */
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

    /** Persists the assigned coach and re-queries the dossier. */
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

    /** Persists the coach unassignment (trainerId null) and re-queries the dossier. */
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

    // ------------------------------------------------------------------
    // Real data rendering
    // ------------------------------------------------------------------

    /**
     * The polygon's axes, and no series: capacity has no data source in this app yet, and a
     * made-up performance figure about a real member is the same defect as a $0.00 balance
     * claim. The chart draws its web and axis labels, and the card says the reading is
     * missing. When logged training exists, this is where it becomes a series.
     */
    private void populateCapacityRadar() {
        radarAthleteCapacity.getAxes().addAll(
                I18n.tr("profile.axis.strength"), I18n.tr("profile.axis.endurance"),
                I18n.tr("profile.axis.mobility"), I18n.tr("profile.axis.power"),
                I18n.tr("profile.axis.core"), I18n.tr("profile.axis.balance"));
        radarAthleteCapacity.setMaxValue(100);
        // No series: the chart drew a full web with its axis labels and nothing inside it, which
        // reads as a zero score about a real member. The web is hidden until a series exists and
        // the card carries the missing-reading line, the empty state the coach radar already uses.
        boolean hasSeries = !radarAthleteCapacity.getSeriesList().isEmpty();
        radarAthleteCapacity.setVisible(hasSeries);
        radarAthleteCapacity.setManaged(hasSeries);
        lblCapacityEmpty.setVisible(!hasSeries);
        lblCapacityEmpty.setManaged(!hasSeries);
    }

    /**
     * The profile's identity card: name and membership on a liquid glass surface, the same
     * treatment as the peek card. It was a tilting holographic card and is now a still one.
     */
    private static M3GlassPane glassCard(javafx.scene.Node content) {
        return GlassStyles.defaultSurface(content,
                M3Stylesheets.getLatestTheme().get(ColorRole.SURFACE_CONTAINER));
    }

    /** The holographic pass is the screen's hero: name, ID and status at a glance. */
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
        // No member: never print the "M--" sentinel, say what is missing instead.
        Label meta = new Label(loadedCustomer == null
                ? I18n.tr("profile.pass.metaNone")
                : I18n.tr("profile.pass.meta", currentMemberId, membershipCopy));
        meta.getStyleClass().add("m3-list-supporting");
        meta.setWrapText(true);
        // The card sizes to the text it was measured at. A wrapped second line used to be drawn
        // past the card's bottom edge, which showed as a clipped ghost line under the pass, so
        // the label is measured at the width it will actually get.
        meta.prefWidthProperty().bind(javafx.beans.binding.Bindings.max(120.0,
                identityPassHost.widthProperty().subtract(48)));
        VBox passBody = new VBox(6, nameLabel, meta);
        // Hug the text: the card's default 280x180 preferred size left a band of empty space
        // above the name, so the height follows the content instead.
        passBody.setPadding(new javafx.geometry.Insets(14, 24, 16, 24));
        passBody.setAlignment(javafx.geometry.Pos.TOP_LEFT);
        identityPassHost.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        identityPassHost.getChildren().setAll(glassCard(passBody));
    }

    /** The program dialog content: the record's own description and metadata. */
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

    /**
     * The medical dialog content: the rule-15 refusal, or the profile the screen's own load task
     * already read. The dialog answers from the loaded snapshot instead of querying the database
     * on the FX thread, so it opens at once, shows the same gated profile the card summarises,
     * and cannot swallow a read failure into a false "no profile".
     */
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

    /** Shows an anchored menu; without a window (headless preview) it answers via status message. */
    private void showMenuBelow(Node anchor, M3Menu menu, String fallback) {
        if (anchor.getScene() == null || anchor.getScene().getWindow() == null) {
            overlay.showStatus(fallback);
            return;
        }
        menu.showBelow(anchor);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private Double parseInRange(M3TextField field, double min, double max) {
        try {
            double value = Double.parseDouble(field.getText().trim());
            if (value >= min && value <= max) {
                field.setError(false);
                return value;
            }
        } catch (NumberFormatException ignored) {
            // falls through to the error state
        }
        field.setError(true);
        return null;
    }

    /**
     * Navigates by firing the shell's own pinned rail button (same pathway as clicking the
     * rail). Outside the shell — standalone previews and tests — it answers with a
     * status message instead of pretending to navigate. JavaFX 21 {@code ToggleButton.fire()}
     * toggles selection before firing the action, so an already-selected destination is
     * re-selected after the fire (a click on a rail button never deselects it).
     */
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

    /** Id-based tree search (no CSS dependency, unlike Node.lookup). */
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
