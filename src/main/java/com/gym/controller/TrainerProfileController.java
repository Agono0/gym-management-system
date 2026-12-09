package com.gym.controller;

import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chart.M3GaugeChart;
import io.m3fx.controls.chart.M3Heatmap;
import io.m3fx.controls.chart.M3RadarChart;
import io.m3fx.controls.data.M3DataTable;
import io.m3fx.controls.data.M3Timeline;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.scene3d.M3AnatomyViewer3D;
import io.m3fx.controls.sheet.M3SideSheet;
import io.m3fx.controls.tabs.M3Tabs;
import io.m3fx.controls.textfield.M3TextField;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import com.gym.dao.CustomerDao;
import com.gym.dao.MedicalProfileDao;
import com.gym.dao.SessionDao;
import com.gym.dao.TrainerAvailabilityDao;
import com.gym.dao.TrainerDao;
import com.gym.dao.TrainerSubscriptionDao;
import com.gym.dao.WorkoutProgramDao;
import com.gym.model.AvailabilityStatus;
import com.gym.model.Customer;
import com.gym.model.MedicalProfile;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.StaffRole;
import com.gym.model.Trainer;
import com.gym.model.TrainerAvailability;
import com.gym.model.TrainerSubscription;
import com.gym.model.WorkoutProgram;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.Money;
import com.gym.ui.SessionContext;
import com.gym.ui.UiKit;
import javafx.scene.control.Tab;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Controller for the Trainer Profile screen.
 *
 * <p>Data contract (DECISIONS.md 77/78, task C8): the dossier follows the SELECTED coach —
 * {@code showTrainer} (the roster handoff) loads the coach's real data on a background task:
 * rule-15 assigned athletes (CustomerDao trainerId), the rule-11 subscriptions, the latest
 * programs (WorkoutProgramDao), the weekly CONFIRMED sessions (rule 17), the rule-8 capacity
 * (athletes vs the sum of the coach's slot caps) and the per-athlete medical profiles
 * (rule 15 access) for the clinical sheet. Save persists the hourly rate through
 * {@code TrainerDao.update}. The capacity gauge is COMPUTED — never a hardcoded percent.
 * Opened directly (no handoff) the screen shows the honest empty state.
 *
 * <p>The node tree is declared in {@code trainer-profile.fxml} and loaded by {@link FxmlSupport}: glass hero banner, three navigation tabs, command footer,
 * clinical side sheet.
 */
public class TrainerProfileController implements ScreenController {

    /**
     * Immutable per-coach payload handed over from the trainer roster (static-free passing, no
     * backend): exactly the fields the roster row carries — id, name, specialization, years of
     * experience, hourly rate, assigned athletes, saturation percent and email.
     */
    public record TrainerSnapshot(int trainerId, String name, String specialization, int yearsExperience,
                                  double hourlyRate, int assignedAthletes, int saturationPercent, String email) {
    }

    // ---- View fields (injected from trainer-profile.fxml) ----
    @FXML private StackPane viewRoot;
    @FXML private M3TopAppBar topAppBar;
    @FXML private javafx.scene.layout.StackPane heroCard;
    @FXML private VBox heroStack;
    @FXML private HBox heroRow;
    @FXML private VBox overviewHost;
    @FXML private HBox overviewRow;
    @FXML private VBox heroSide;
    @FXML private StackPane avatarPane;
    @FXML private Label lblAvatarInitials;
    @FXML private VBox gaugeEmptyHint;
    @FXML private VBox heroEmpty;
    @FXML private VBox coachDetails;
    @FXML private M3Button btnOpenRoster;
    @FXML private javafx.scene.layout.StackPane footerBar;
    @FXML private Label lblCoachName;
    @FXML private Label lblSpecialization;
    @FXML private Label lblEmail;
    @FXML private Label lblPhone;
    @FXML private Label lblExperience;
    /** Rate field and the footer's Save button (and Enter in the field) both land here. */
    @FXML private M3TextField txtHourlyRate;
    @FXML private M3IconButton btnBack;
    @FXML private M3GaugeChart gaugeCapacity;
    @FXML private Label lblCapacityText;
    @FXML private M3Tabs profileTabs;
    @FXML private Tab tabOverview;
    @FXML private M3Card cardRadar;
    @FXML private M3RadarChart chartCompetency;
    /** Says the competency reading is missing instead of drawing an empty six-axis web. */
    @FXML private Label lblRadarEmpty;
    @FXML private M3Card cardScheduleDensity;
    @FXML private M3Heatmap heatmapWeeklySchedule;
    @FXML private Tab tabAthletes;
    @FXML private M3DataTable<String> tableAssignedAthletes;
    private TableColumn<String, ?> colAthleteId;
    private TableColumn<String, ?> colAthleteName;
    private TableColumn<String, ?> colAthleteStatus;
    private TableColumn<String, ?> colAthleteSubscription;
    private TableColumn<String, ?> colAthleteProgram;
    private TableColumn<String, ?> colAthleteMedicalAction;
    @FXML private Tab tabCertifications;
    @FXML private M3Card cardTimeline;
    @FXML private M3Timeline timelineCertifications;
    @FXML private Label lblValidationStatus;
    @FXML private Label lblSavePermission;
    @FXML private M3Button btnCancel;
    @FXML private M3Button btnSave;
    @FXML private M3SideSheet sideSheetMedicalProfile;
    @FXML private M3IconButton btnCloseMedicalFlyout;
    @FXML private Label lblMedAthleteName;
    @FXML private Label lblMedBloodType;
    @FXML private Label lblMedDoctor;
    @FXML private M3AnatomyViewer3D anatomyViewer;
    @FXML private TextArea txtConditions;
    @FXML private TextArea txtAllergies;
    @FXML private M3Button btnPrintMedical;

    /** Hosts M3 status messages and dialogs for this screen (attached to the scene root at runtime). */
    private final M3Overlay feedback = new M3Overlay();

    /** Content host around the workspace: swaps loading/error states around DAO loads. */
    @FXML private StackPane contentHost;
    /** The workspace node, restored after loading/error states. */
    @FXML private Node workspaceView;
    /** The coach currently loaded from the database, or null before the first handoff. */
    private Trainer loadedTrainer;
    /** Trainer id of the currently rendered coach (-1 before the first handoff). */
    private int currentTrainerId = -1;
    /** The cohort tab's header label, updated with the real rule-15 count. */
    @FXML private Label cohortHeaderLabel;

    /**
     * Builds the complete Trainer Dossier view and initializes all behavior. Same ordering
     * semantics the FXMLLoader used to provide: the node tree exists and every field is
     * assigned before the former {@code initialize()} work runs.
     */
    public TrainerProfileController() {
        // Column declarations wired onto tableAssignedAthletes in wireCohortColumns()
        // (M3DataTable.Column is not declarable in markup).
        colAthleteId = column(I18n.tr("coach.col.id"), 70, true);
        colAthleteName = column(I18n.tr("coach.col.name"), 200, true);
        colAthleteStatus = column(I18n.tr("coach.col.status"), 110, true);
        colAthleteSubscription = column(I18n.tr("coach.col.subscription"), 160, true);
        colAthleteProgram = column(I18n.tr("coach.col.program"), 200, true);
        colAthleteMedicalAction = column(I18n.tr("coach.col.clinical"), 160, false);

        viewRoot = FxmlSupport.load(this, "trainer-profile");
        wireView();
        wireResponsiveHero();

        installFeedbackLayer(viewRoot);
        wireCohortColumns();
        populateOverviewChartAxes();

    // fx:id parity: every node the markup used to tag with fx:id keeps its JavaFX id, so
    // CSS #id selectors, Node.lookup("#..."), the cross-screen rail navigation
    // (findById("navCustomers") and friends) and the interaction tests keep working unchanged.
        // Tabs, cards, charts and the cohort table now come from trainer-profile.fxml and carry
        // their fx:id as node id. Only the table columns (not declarable in markup) get theirs here.
        colAthleteId.setId("colAthleteId");
        colAthleteName.setId("colAthleteName");
        colAthleteStatus.setId("colAthleteStatus");
        colAthleteSubscription.setId("colAthleteSubscription");
        colAthleteProgram.setId("colAthleteProgram");
        colAthleteMedicalAction.setId("colAthleteMedicalAction");
    }

    /** Below this hero width the rate and capacity column drops under the name block. */
    private static final double HERO_STACK_BREAKPOINT = 760;
    private static final double OVERVIEW_STACK_BREAKPOINT = 760;

    /** Moves the rate and capacity column under the name block when the hero is too narrow. */
    private void wireResponsiveHero() {
        lblCoachName.textProperty().addListener((o, a, t) -> updateNameWrap());
        lblSpecialization.textProperty().addListener((o, a, t) -> wrapForNarrowHero(lblSpecialization));
        heroStack.widthProperty().addListener((o, a, w) -> {
            boolean narrow = w.doubleValue() < OVERVIEW_STACK_BREAKPOINT;
            boolean stacked = overviewHost.getChildren().contains(cardRadar);
            if (narrow && !stacked) {
                overviewRow.getChildren().clear();
                overviewHost.getChildren().setAll(cardRadar, cardScheduleDensity);
            } else if (!narrow && stacked) {
                overviewHost.getChildren().clear();
                overviewRow.getChildren().setAll(cardRadar, cardScheduleDensity);
                overviewHost.getChildren().add(overviewRow);
            }
        });
        heroStack.widthProperty().addListener((o, a, w) -> {
            boolean narrow = w.doubleValue() < HERO_STACK_BREAKPOINT;
            heroStack.setPadding(narrow ? new javafx.geometry.Insets(0, 20, 20, 20) : javafx.geometry.Insets.EMPTY);
            updateNameWrap();
            boolean stacked = heroSide.getParent() == heroStack;
            if (narrow && !stacked) {
                heroRow.getChildren().remove(heroSide);
                heroSide.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                heroStack.getChildren().add(heroSide);
            } else if (!narrow && stacked) {
                heroStack.getChildren().remove(heroSide);
                heroSide.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
                heroRow.getChildren().add(heroSide);
            }
        });
    }

    /**
     * A wrapping label inside an HBox computes its height unwrapped, so while the hero is narrow
     * the name gets an explicit wrap width and the height that width needs.
     */
    private String heroNameFull = "";
    private String heroNameShort = "";

    /**
     * Narrow heroes show the name alone: the certifications suffix is already on the Experience
     * line, and JavaFX mis-wraps the mixed Latin/Arabic-comma line in RTL (it overflows the pane).
     */
    private void applyHeroName() {
        boolean narrow = heroStack.getWidth() > 0 && heroStack.getWidth() < HERO_STACK_BREAKPOINT;
        String text = narrow && heroNameShort != null && !heroNameShort.isBlank() ? heroNameShort : heroNameFull;
        if (!text.equals(lblCoachName.getText())) {
            lblCoachName.setText(text);
        }
    }

    private void updateNameWrap() {
        applyHeroName();
        for (javafx.scene.control.Label l : new javafx.scene.control.Label[] {lblCoachName, lblSpecialization}) {
            wrapForNarrowHero(l);
        }
    }

    private void wrapForNarrowHero(javafx.scene.control.Label r) {
        double w = heroStack.getWidth();
        if (w <= 0 || w >= HERO_STACK_BREAKPOINT) {
            r.setPrefWidth(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
            r.setPrefHeight(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
            r.setMinHeight(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
            r.setMaxWidth(Double.MAX_VALUE);
            r.setMinWidth(0);
            return;
        }
        double width = Math.max(120, w - 190);
        r.setPrefWidth(width);
        r.setMaxWidth(width);
        r.setMinWidth(width);
        r.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        r.setPrefHeight(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
        r.setPrefHeight(r.prefHeight(width));
    }

    /** One cohort table column definition (header text + preferred width). */
    private static TableColumn<String, ?> column(String text, double prefWidth, boolean sortable) {
        TableColumn<String, ?> col = new TableColumn<>(text);
        col.setPrefWidth(prefWidth);
        col.setSortable(sortable);
        return col;
    }

    /**
     * Wires behavior onto the nodes loaded from {@code trainer-profile.fxml}: handlers and
     * runtime placeholder text.
     */
    private void wireView() {
        btnCancel.setOnAction(e -> onCancel());
        btnSave.setOnAction(e -> onSave());
        // The back arrow returns to the roster this dossier was opened from, the same navigation
        // the page's "open roster" affordance performs; before this it was a bare icon with no
        // handler at all, so a click did nothing.
        btnBack.setOnAction(e -> onOpenRoster());
        // Enter in the rate field commits it, so a rate typed at the top of the page can be saved
        // without scrolling to the footer.
        txtHourlyRate.getInput().setOnAction(e -> onSave());
        btnCloseMedicalFlyout.setOnAction(e -> onCloseMedical());
        btnPrintMedical.setOnAction(e -> onPrintMedical());
        btnOpenRoster.setOnAction(e -> onOpenRoster());

        lblSpecialization.setText(I18n.tr("coach.specialization", "-"));
        lblEmail.setText(I18n.tr("coach.email", "-"));
        lblPhone.setText(I18n.tr("coach.phone", "-"));
        lblExperience.setText(I18n.tr("coach.experience", "-"));
        lblMedAthleteName.setText(I18n.tr("coach.clinical.athlete", "Maya Lin", 312));
        lblMedBloodType.setText(I18n.tr("coach.clinical.bloodType", I18n.bloodTypeForDisplay("O+")));
        lblMedDoctor.setText(I18n.tr("coach.clinical.physician", "Dr. Robert Chen", "555-0199"));

        // The supporting text rides the field's width and used to truncate at compact widths
        // ("USD per session h…"): wrap it under the field instead.
        // The unit label carries the currency, which lives in Money rather than in the bundle.
        txtHourlyRate.setLabelText(I18n.tr("coach.rateLabel", Money.currency()));

        // The rate lands on receipts, so editing coach data is a manager's call.
        com.gym.ui.PermissionGate.apply(txtHourlyRate, com.gym.model.Permission.TRAINER_EDIT);
        boolean mayEditCoach = com.gym.ui.PermissionGate.apply(btnSave,
                com.gym.model.Permission.TRAINER_EDIT);
        lblSavePermission.setVisible(!mayEditCoach);
        lblSavePermission.setManaged(!mayEditCoach);
        if (!mayEditCoach) {
            lblSavePermission.setText(com.gym.ui.PermissionGate.line(
                    com.gym.model.Permission.TRAINER_EDIT,
                    com.gym.model.Permission.TRAINER_EDIT.minimumRole(),
                    com.gym.ui.SessionContext.role()));
        }
        if (txtHourlyRate.lookup(".m3-text-field-support") instanceof Label rateSupport) {
            rateSupport.setWrapText(true);
        }
        showGaugeEmptyState(true);
        // Opening the screen directly (no roster handoff) starts in the empty state, so the
        // dossier is never drawn once with a placeholder in every field before the data arrives.
        showDossierEmptyState(true);
    }

    /**
     * Shows the dossier as one empty state, or as the populated dossier.
     *
     * <p>With no coach handed over there is nothing to fill, and a populated card drawn with a
     * dash in every field reads as disabled rather than empty: the avatar, the contact rows, the
     * rate field, the capacity gauge and the cohort tabs are all scaffolding for data that does
     * not exist. The empty state replaces the whole dossier with one statement and one way
     * forward, and none of that scaffolding is drawn.
     */
    private void showDossierEmptyState(boolean empty) {
        heroEmpty.setVisible(empty);
        heroEmpty.setManaged(empty);
        heroCard.setVisible(!empty);
        heroCard.setManaged(!empty);
        profileTabs.setVisible(!empty);
        profileTabs.setManaged(!empty);
        // The save/cancel bar is scaffolding for a profile that does not exist yet.
        footerBar.setVisible(!empty);
        footerBar.setManaged(!empty);
    }

    /** Opens the roster this dossier is reached from; standalone previews answer in a status message. */
    public void onOpenRoster() {
        AppShellController shell = shellFromScene();
        if (shell == null) {
            feedback.showStatus(I18n.tr("coach.emptyBody"));
            return;
        }
        shell.openScreenViaRail("navTrainers", Screen.TRAINER_LIST, null);
    }

    /** The owning shell, published in the scene-root properties by {@link AppShellController}. */
    private AppShellController shellFromScene() {
        if (topAppBar.getScene() == null
                || !(topAppBar.getScene().getRoot() instanceof javafx.scene.Parent sceneRoot)) {
            return null;
        }
        Object shell = sceneRoot.getProperties().get(AppShellController.SHELL_CONTROLLER_KEY);
        return shell instanceof AppShellController controller ? controller : null;
    }

    /** Swaps the capacity gauge for the honest no-coach placeholder (and back). */
    private void showGaugeEmptyState(boolean empty) {
        gaugeCapacity.setVisible(!empty);
        gaugeCapacity.setManaged(!empty);
        gaugeEmptyHint.setVisible(empty);
        gaugeEmptyHint.setManaged(empty);
    }

    /**
     * The caption under the empty gauge's dash. The markup carries "No coach loaded" for the
     * standalone screen; a loaded coach with no published week says the reading is missing.
     */
    private void setGaugeEmptyCaption(String text) {
        if (gaugeEmptyHint.getChildren().size() > 1
                && gaugeEmptyHint.getChildren().get(1) instanceof Label caption) {
            caption.setText(text);
        }
    }

    /** Shows or hides the hero avatar; initials are derived from the loaded coach's name. */
    private void showAvatar(String fullName) {
        String initials = initialsOf(fullName);
        lblAvatarInitials.setText(initials);
        boolean show = !initials.isEmpty();
        avatarPane.setVisible(show);
        avatarPane.setManaged(show);
    }

    /** Up to two leading initials of a person name ("Rami Nassar" → "RN"). */
    private static String initialsOf(String fullName) {
        String trimmed = fullName == null ? "" : fullName.trim();
        StringBuilder initials = new StringBuilder();
        for (String part : trimmed.split("\\s+")) {
            if (!part.isEmpty() && Character.isLetter(part.charAt(0))) {
                initials.append(Character.toUpperCase(part.charAt(0)));
            }
            if (initials.length() == 2) {
                break;
            }
        }
        return initials.toString();
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }

    /**
     * Maps the column definitions (header text + preferred width) onto the M3DataTable:
     * its own {@code Column} model is code-only, so without this wiring the athlete cohort
     * table renders with no header row. Extractors are pipe-index based so each column shows
     * its own field and header sorting works; the Clinical Records column carries a blank
     * extractor (the table requires one once rows exist) and renders an Open button per row
     * via its cell factory instead.
     */
    private void wireCohortColumns() {
        javafx.collections.ObservableList<M3DataTable.Column<String>> columns = tableAssignedAthletes.getColumns();
        columns.add(new M3DataTable.Column<>(I18n.tr("coach.col.id"), r -> field(r, 0), colAthleteId.getPrefWidth()));
        columns.add(new M3DataTable.Column<>(colAthleteName.getText(), r -> field(r, 1), colAthleteName.getPrefWidth()));
        columns.add(new M3DataTable.Column<>(colAthleteStatus.getText(), r -> localizedStatus(field(r, 2)), colAthleteStatus.getPrefWidth()));
        columns.add(new M3DataTable.Column<>(colAthleteSubscription.getText(), r -> field(r, 3), colAthleteSubscription.getPrefWidth()));
        columns.add(new M3DataTable.Column<>(colAthleteProgram.getText(), r -> field(r, 4), colAthleteProgram.getPrefWidth()));
        columns.add(new M3DataTable.Column<String>(colAthleteMedicalAction.getText(), r -> "", colAthleteMedicalAction.getPrefWidth())
                .withCellFactory((row, s) -> {
                    M3Button open = M3Button.text(I18n.tr("coach.action.open"));
                    open.setOnAction(e -> showMedicalProfile(Integer.parseInt(field(row, 0))));
                    return open;
                }));
        tableAssignedAthletes.setOnRowAction(this::openMedicalForRow);
    }

    /** Wires the competency radar axes and the weekly heatmap grid (values per coach load). */
    private void populateOverviewChartAxes() {
        chartCompetency.getAxes().addAll(I18n.tr("coach.axis.strength"), I18n.tr("coach.axis.endurance"),
                I18n.tr("coach.axis.agility"), I18n.tr("coach.axis.flexibility"),
                I18n.tr("coach.axis.speed"), I18n.tr("coach.axis.recovery"));
        heatmapWeeklySchedule.setDimensions(7, 16);
        heatmapWeeklySchedule.setRowLabels(List.of(I18n.tr("coach.day.mon"), I18n.tr("coach.day.tue"),
                I18n.tr("coach.day.wed"), I18n.tr("coach.day.thu"), I18n.tr("coach.day.fri"),
                I18n.tr("coach.day.sat"), I18n.tr("coach.day.sun")));
    }

    /**
     * The immutable result of one background profile load for the selected coach: the coach
     * row, the rule-15 assigned customers with their subscription/program/medical context, the
     * weekly CONFIRMED sessions (rule 17) and the rule-8 capacity sum.
     */
    private record ProfileSnapshot(Trainer trainer, List<AssignedAthlete> athletes,
                                   int[][] confirmedByDayHour, int weeklyCap) {
    }

    /** One rule-15 assigned athlete with the resolved dossier context. */
    private record AssignedAthlete(Customer customer, TrainerSubscription subscription,
                                   WorkoutProgram program, MedicalProfile medical) {
    }

    /**
     * Loads the selected coach's real dossier on a background task: rule-15 assigned athletes,
     * their subscriptions/programs/medical profiles (rule 15 access: the medical context loads
     * only for an operator the rule lets read it), the weekly CONFIRMED sessions and the rule-8
     * capacity sum. Shows loading/error states around the dossier.
     */
    private void loadProfile(int trainerId) {
        Data.loadAsync(contentHost,
            () -> {
                Data.ensureReady();
                Trainer trainer = new TrainerDao().findById(trainerId);
                if (trainer == null) {
                    return new ProfileSnapshot(null, List.of(), new int[7][16], 0);
                }
                StaffRole operator = SessionContext.role();
                boolean medicalVisible = MedicalProfileDao.operatorMayRead(operator);
                List<AssignedAthlete> athletes = new ArrayList<>();
                for (Customer customer : new CustomerDao().findAll()) {
                    if (customer.getTrainerId() == null
                            || customer.getTrainerId() != trainerId) {
                        continue;
                    }
                    List<TrainerSubscription> subs =
                            new TrainerSubscriptionDao().findByCustomerId(customer.getId());
                    TrainerSubscription subscription = subs.isEmpty() ? null
                            : subs.get(subs.size() - 1);
                    List<WorkoutProgram> programs =
                            new WorkoutProgramDao().findByCustomerId(customer.getId());
                    WorkoutProgram program = programs.isEmpty() ? null
                            : programs.get(programs.size() - 1);
                    MedicalProfile medical = medicalVisible
                            ? new MedicalProfileDao()
                                    .findByCustomerIdForOperator(customer.getId(), operator)
                            : null;
                    athletes.add(new AssignedAthlete(customer, subscription, program, medical));
                }
                int[][] confirmed = new int[7][16];
                LocalDate monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY);
                int weeklyCap = weeklyCapacity(
                        new TrainerAvailabilityDao().findByTrainerId(trainerId), LocalDate.now());
                for (Session session : new SessionDao().findByTrainerId(trainerId)) {
                    if (session.getStatus() != SessionStatus.CONFIRMED
                            || session.getDate() == null || session.getStartTime() == null) {
                        continue;
                    }
                    LocalDate date = LocalDate.parse(session.getDate());
                    long offset = java.time.temporal.ChronoUnit.DAYS.between(monday, date);
                    int hour;
                    try {
                        hour = Integer.parseInt(session.getStartTime().substring(0, 2)) - 6;
                    } catch (RuntimeException e) {
                        continue;
                    }
                    if (offset >= 0 && offset <= 6 && hour >= 0 && hour < 16) {
                        confirmed[(int) offset][hour]++;
                    }
                }
                return new ProfileSnapshot(trainer, athletes, confirmed, weeklyCap);
            },
            snapshot -> {
                contentHost.getChildren().set(0, workspaceView);
                applyProfile(snapshot);
            },
            error -> contentHost.getChildren().setAll(UiKit.errorState(
                    com.gym.ui.PermissionGate.message(error) == null ? error.toString() : com.gym.ui.PermissionGate.message(error),
                    () -> loadProfile(trainerId))));
    }

    /** Applies a finished profile snapshot to the hero, gauge, cohort table and heatmap. */
    private void applyProfile(ProfileSnapshot snapshot) {
        Trainer trainer = snapshot.trainer();
        if (trainer == null) {
            resetToEmptyState();
            feedback.showStatus(I18n.tr("coach.status.gone", currentTrainerId));
            return;
        }
        loadedTrainer = trainer;
        showDossierEmptyState(false);
        showCertifications(trainer);
        showAvatar(trainer.getFullName());
        showGaugeEmptyState(false);
        txtHourlyRate.setText(trainer.getHourlyRate() == null ? "-"
                : String.format(java.util.Locale.ROOT, "%.2f",
                        trainer.getHourlyRate().doubleValue()));
        txtHourlyRate.setError(false);
        txtHourlyRate.setSupportingText(I18n.tr("coach.rateHelper"));
        topAppBar.setTitle(I18n.tr("coach.titleDetail", trainer.getFullName()));
        heroNameFull = I18n.tr("coach.nameWithCerts", trainer.getFullName(),
                orEmpty(trainer.getCertifications()));
        heroNameShort = trainer.getFullName();
        applyHeroName();
        lblSpecialization.setText(I18n.tr("coach.specialization",
                trainer.getSpecialization() == null || trainer.getSpecialization().isBlank()
                        ? I18n.tr("coach.generalCoach") : trainer.getSpecialization()));
        lblEmail.setText(trainer.getEmail() == null || trainer.getEmail().isBlank()
                ? I18n.tr("coach.email", I18n.tr("coach.notOnFile"))
                : I18n.tr("coach.email", trainer.getEmail()));
        lblPhone.setText(trainer.getPhone() == null || trainer.getPhone().isBlank()
                ? I18n.tr("coach.phone", I18n.tr("coach.notOnFile"))
                : I18n.tr("coach.phone", trainer.getPhone()));
        lblExperience.setText(I18n.tr("coach.experienceDetail", trainer.getExperienceYears(),
                orEmpty(trainer.getCertifications())));
        lblValidationStatus.setText(I18n.tr("coach.status.verifiedFor", trainer.getFullName()));

        // Rule-8 capacity: COMPUTED from the assigned athletes vs the slot-cap sum (rule 15
        // vs rule 8) - never a hardcoded percent. With nothing published for the rest of this
        // week the gauge has no denominator: it shows its empty state instead of claiming 0%
        // saturation.
        int athletes = snapshot.athletes().size();
        int cap = snapshot.weeklyCap();
        if (cap == 0) {
            showGaugeEmptyState(true);
            setGaugeEmptyCaption(I18n.tr("chart.a11y.noData"));
            // No denominator, so no percentage line either: the empty gauge says why.
            lblCapacityText.setVisible(false);
            lblCapacityText.setManaged(false);
        } else {
            showGaugeEmptyState(false);
            lblCapacityText.setVisible(true);
            lblCapacityText.setManaged(true);
            int percent = Math.min(100, athletes * 100 / cap);
            gaugeCapacity.setValue(percent);
            lblCapacityText.setText(I18n.tr("coach.capacityDetail", athletes, athletes, cap,
                    I18n.isolate(percent + "%")));
        }

        // Rule-15 cohort table with real subscription/program/medical context.
        List<String> rows = new ArrayList<>();
        for (AssignedAthlete athlete : snapshot.athletes()) {
            Customer customer = athlete.customer();
            String subscription = athlete.subscription() == null
                    ? I18n.tr("coach.cohort.noSubscription")
                    : localizedStatus(String.valueOf(athlete.subscription().getStatus())) + " · "
                            + orEmpty(athlete.subscription().getRatePerPeriod() == null
                                    ? "" : athlete.subscription().getRatePerPeriod()
                                            .toPlainString());
            String program = athlete.program() == null
                    ? I18n.tr("coach.cohort.noProgram") : athlete.program().getName() + " (v"
                            + athlete.program().getVersion() + ")";
            rows.add(customer.getId() + "|" + orEmpty(customer.getFullName()) + "|"
                    + customer.getStatus() + "|" + subscription + "|" + program);
        }
        tableAssignedAthletes.getItems().setAll(rows);
        cohortHeaderLabel.setText(I18n.tr("coach.cohort.count", snapshot.athletes().size()));

        // Weekly heatmap from real CONFIRMED sessions (rule 17).
        int[][] confirmed = snapshot.confirmedByDayHour();
        int peak = 1;
        for (int day = 0; day < 7; day++) {
            for (int hour = 0; hour < 16; hour++) {
                peak = Math.max(peak, confirmed[day][hour]);
            }
        }
        for (int day = 0; day < 7; day++) {
            for (int hour = 0; hour < 16; hour++) {
                heatmapWeeklySchedule.setValue(day, hour, confirmed[day][hour] * 1.0 / peak);
            }
        }

        // The competency radar keeps its axes and carries no series: nothing in this app measures
        // a coach's strength, endurance, agility, flexibility, speed or recovery, and the six
        // fixed scores this used to plot (82/70/78/66/80/74) were invented and identical for
        // every coach, shown under the coach's own name. Same treatment as the athlete capacity
        // polygon: the instrument is drawn, the reading is absent.
        chartCompetency.getSeriesList().clear();
        // An empty web with six axes reads as a real, all-zero score. The card says the reading
        // is missing instead, the same way the VBT card does on the member progress screen.
        boolean hasCompetencyData = !chartCompetency.getSeriesList().isEmpty();
        chartCompetency.setVisible(hasCompetencyData);
        chartCompetency.setManaged(hasCompetencyData);
        lblRadarEmpty.setVisible(!hasCompetencyData);
        lblRadarEmpty.setManaged(!hasCompetencyData);
    }

    /**
     * Rule-8 capacity for the capacity gauge: the places the coach still has published from today
     * to the end of this week, closed slots excluded. It used to sum every slot the coach had ever
     * published, so the denominator grew with each published week and a coach with a full book
     * drifted towards 0% saturation. This is the window the roster screen's own saturation uses,
     * so the two screens agree about one coach.
     *
     * @param slots every slot the coach has on file
     * @param today the first day measured
     * @return the remaining week's published capacity in customer places
     */
    static int weeklyCapacity(List<TrainerAvailability> slots, LocalDate today) {
        if (slots == null) {
            return 0;
        }
        LocalDate monday = today.with(java.time.DayOfWeek.MONDAY);
        LocalDate sunday = monday.plusDays(6);
        int capacity = 0;
        for (TrainerAvailability slot : slots) {
            if (slot == null || slot.getDate() == null || slot.getDate().isBlank()
                    || slot.getStatus() == AvailabilityStatus.CLOSED) {
                continue;
            }
            LocalDate date;
            try {
                date = LocalDate.parse(slot.getDate().trim());
            } catch (RuntimeException malformedDate) {
                continue;
            }
            if (date.isBefore(today) || date.isAfter(sunday)) {
                continue;
            }
            capacity += slot.getMaxCustomers();
        }
        return capacity;
    }

    /** The honest standalone state: no coach handoff has happened yet. */
    private void resetToEmptyState() {
        loadedTrainer = null;
        showDossierEmptyState(true);
        showCertifications(null);
        txtHourlyRate.setText("-");
        showAvatar(null);
        showGaugeEmptyState(true);
        setGaugeEmptyCaption(I18n.tr("coach.empty"));
        lblCapacityText.setVisible(true);
        lblCapacityText.setManaged(true);
        heroNameFull = I18n.tr("coach.empty");
        heroNameShort = heroNameFull;
        applyHeroName();
        lblSpecialization.setText(I18n.tr("coach.specialization", "-"));
        lblEmail.setText(I18n.tr("coach.email", "-"));
        lblPhone.setText(I18n.tr("coach.phone", "-"));
        lblExperience.setText(I18n.tr("coach.experience", "-"));
        gaugeCapacity.setValue(0);
        lblCapacityText.setText(I18n.tr("coach.capacityHint"));
        tableAssignedAthletes.getItems().clear();
        cohortHeaderLabel.setText(I18n.tr("coach.cohort.empty"));
        lblValidationStatus.setText(I18n.tr("coach.status.noCoach"));
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    /**
     * Fills the certification timeline from the loaded coach's real certification list (the
     * comma-separated {@code certifications} column). The earlier hard-coded demo rows were
     * never shown (the method had no caller); an empty list shows one honest placeholder.
     */
    private void showCertifications(Trainer trainer) {
        timelineCertifications.getItems().clear();
        String raw = trainer == null ? "" : orEmpty(trainer.getCertifications());
        boolean any = false;
        for (String cert : raw.split(",")) {
            String name = cert.trim();
            if (!name.isEmpty()) {
                timelineCertifications.addItem("", name, I18n.tr("coach.cert.onFile"),
                        M3Timeline.Status.COMPLETED);
                any = true;
            }
        }
        if (!any && trainer != null) {
            timelineCertifications.addItem("", I18n.tr("coach.cert.none"), "",
                    M3Timeline.Status.PENDING);
        }
    }

    /** UI-only label for a stored status code; unknown values pass through unchanged. */
    static String localizedStatus(String raw) {
        if (raw == null) {
            return "";
        }
        String key = switch (raw.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "ACTIVE" -> "roster.status.active";
            case "EXPIRING" -> "roster.status.expiring";
            case "INACTIVE" -> "roster.status.inactive";
            case "SUSPENDED" -> "roster.status.suspended";
            case "EXPIRED" -> "membership.status.expired";
            case "CANCELLED", "CANCELED" -> "membership.status.cancelled";
            case "FROZEN" -> "membership.status.frozen";
            default -> null;
        };
        return key == null ? raw : I18n.tr(key);
    }

    /** Returns the requested pipe field of a demo row, or an empty string when missing. */
    private static String field(String row, int index) {
        String[] parts = row.split("\\|");
        return index < parts.length ? parts[index] : "";
    }

    /** Row-activation entry point shared by the row click and the per-row Open button. */
    private void openMedicalForRow(String row) {
        showMedicalProfile(Integer.parseInt(field(row, 0)));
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

    /**
     * Validates the hourly rate and SAVES it through {@code TrainerDao.update}: the dossier's
     * Save writes the row it is showing instead of announcing a change it never made. The write
     * runs off the FX thread ({@link Data#submit}); the DAO owns the rule that the rate is
     * positive and that the row still exists, and its refusal surfaces verbatim in the status message.
     */
    private void saveProfile() {
        if (loadedTrainer == null) {
            feedback.showStatus(I18n.tr("coach.status.noCoach"));
            return;
        }
        String raw = txtHourlyRate.getText() == null ? "" : txtHourlyRate.getText().trim();
        double parsed;
        try {
            parsed = Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            parsed = -1;
        }
        if (parsed <= 0) {
            txtHourlyRate.setError(true);
            txtHourlyRate.setSupportingText(I18n.tr("coach.rateError"));
            lblValidationStatus.setText(I18n.tr("coach.status.rateInvalid"));
            return;
        }
        final java.math.BigDecimal rate =
                java.math.BigDecimal.valueOf(parsed).setScale(2, java.math.RoundingMode.HALF_UP);
        final int trainerId = loadedTrainer.getId();
        txtHourlyRate.setError(false);
        txtHourlyRate.setSupportingText(I18n.tr("coach.rateHelper"));
        Data.submit(
                () -> {
                    Trainer current = new TrainerDao().findById(trainerId);
                    if (current == null) {
                        throw new com.gym.exception.ValidationException(
                                I18n.tr("coach.status.gone", trainerId));
                    }
                    current.setHourlyRate(rate);
                    new TrainerDao().update(current);
                    return current;
                },
                saved -> {
                    loadedTrainer = saved;
                    txtHourlyRate.setText(String.format(java.util.Locale.ROOT, "%.2f",
                            saved.getHourlyRate().doubleValue()));
                    lblValidationStatus.setText(I18n.tr("coach.status.saved"));
                    feedback.showStatus(I18n.tr("coach.status.saved"));
                },
                error -> feedback.showStatus(I18n.tr("coach.status.saveFailed",
                        com.gym.ui.PermissionGate.message(error))));
    }

    /** Restores the selected coach's stored rate and clears validation feedback. */
    private void discardChanges() {
        txtHourlyRate.setText(loadedTrainer != null && loadedTrainer.getHourlyRate() != null
                ? String.format(java.util.Locale.ROOT, "%.2f",
                        loadedTrainer.getHourlyRate().doubleValue()) : "-");
        txtHourlyRate.setError(false);
        txtHourlyRate.setSupportingText(I18n.tr("coach.rateHelper"));
        lblValidationStatus.setText(I18n.tr("coach.status.verified"));
        feedback.showStatus(I18n.tr("coach.status.discarded"));
    }

    public void onSave() {
        saveProfile();
    }

    public void onCancel() {
        discardChanges();
    }

    public void onCloseMedical() {
        sideSheetMedicalProfile.setVisible(false);
    }

    /** Confirms the print action with a visible answer instead of a silent stub. */
    public void onPrintMedical() {
        feedback.showStatus(I18n.tr("coach.status.printed"));
    }

    /**
     * Fills the dossier with the chosen coach (handed over from the roster via
     * {@code TrainerListController#onOpenProfile}): hero labels, demo hourly rate, capacity
     * gauge, cohort-free capacity text and the competency radar series name. Fields the roster
     * does not carry (phone) get honest placeholder text instead of the previous coach's data.
     */
    /**
     * The roster handoff: parses the trainer id from the snapshot and loads the coach's
     * real dossier on a background task (see {@link #loadProfile}).
     */
    public void showTrainer(TrainerSnapshot trainer) {
        if (trainer == null) {
            return;
        }
        currentTrainerId = trainer.trainerId();
        loadProfile(trainer.trainerId());
    }

    /**
     * Opens the clinical-dossier side sheet for an athlete (Rules 3 and 15): fills the demo
     * medical fields and the anatomy viewer, then makes the sheet visible.
     */
    /**
     * Opens the clinical-dossier side sheet for an assigned athlete (rule 15 access): the
     * medical profile loads from {@code MedicalProfileDao} (rule 3: zero or one per customer),
     * and only for an operator the rule lets read medical data — anyone else gets the rule-15
     * refusal and the sheet never opens, so no clinical value reaches a denied viewer.
     */
    public void showMedicalProfile(int customerId) {
        StaffRole operator = SessionContext.role();
        if (!MedicalProfileDao.operatorMayRead(operator)) {
            feedback.showStatus(I18n.tr("coach.status.medicalRestricted"));
            return;
        }
        Data.submit(
                () -> {
                    Data.ensureReady();
                    Customer customer = new CustomerDao().findById(customerId);
                    MedicalProfile medical = new MedicalProfileDao()
                            .findByCustomerIdForOperator(customerId, operator);
                    return new Object[] {customer, medical};
                },
                read -> {
                    Customer customer = (Customer) read[0];
                    MedicalProfile medical = (MedicalProfile) read[1];
                    lblMedAthleteName.setText(I18n.tr("coach.clinical.athlete",
                            customer == null
                                    ? I18n.tr("coach.clinical.customerFallback", customerId)
                                    : customer.getFullName(),
                            customerId));
                    if (medical == null) {
                        lblMedBloodType.setText(I18n.tr("coach.clinical.bloodType",
                                I18n.tr("coach.clinical.noneOnFile")));
                        lblMedDoctor.setText(I18n.tr("coach.clinical.physicianNone"));
                        txtConditions.setText(I18n.tr("coach.clinical.noProfile"));
                        txtAllergies.setText("-");
                        anatomyViewer.setActiveMuscle(M3AnatomyViewer3D.MuscleGroup.SHOULDERS);
                    } else {
                        lblMedBloodType.setText(I18n.tr("coach.clinical.bloodType",
                                I18n.bloodTypeForDisplay(medical.getBloodType())));
                        lblMedDoctor.setText(I18n.tr("coach.clinical.physicianDetail",
                                orEmpty(medical.getDoctorName()),
                                orEmpty(medical.getDoctorPhone())));
                        txtConditions.setText(orEmpty(medical.getConditions()) + "\n"
                                + orEmpty(medical.getInjuries()));
                        txtAllergies.setText(orEmpty(medical.getAllergies()));
                        anatomyViewer.setActiveMuscle(M3AnatomyViewer3D.MuscleGroup.SHOULDERS);
                    }
                    sideSheetMedicalProfile.setVisible(true);
                },
                error -> feedback.showStatus(I18n.tr("coach.status.medicalError",
                        com.gym.ui.PermissionGate.message(error))));
    }

}
