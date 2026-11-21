package com.gym.controller;

import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chip.ChipVariant;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.common.M3Divider;
import io.m3fx.controls.data.M3StatCard;
import io.m3fx.controls.data.M3Stepper;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.effect.M3PulseBeacon;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.IconButtonVariant;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.scene3d.M3AnatomyViewer3D;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.controls.textfield.TextFieldVariant;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import com.gym.dao.CustomerDao;
import com.gym.dao.MedicalProfileDao;
import com.gym.model.Customer;
import com.gym.model.MedicalProfile;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.UiKit;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import javafx.scene.layout.VBox;

/**
 * Controller for the Clinical Medical &amp; Safety Console on real data (C9).
 * Conforms to docs/ui/members/MEDICAL_PROFILE_UI.md Section 7 and the com.gym.ui foundation
 * contracts (app-ui-foundation.md section 11).
 *
 * <p>Rule 3: zero-or-one medical profile per customer, created on demand. A customer picker
 * (default: the most recently joined member) loads their record or the designed empty state;
 * Save maps the dossier fields onto {@code MedicalProfileDao.insert/update} (the DAO's
 * ValidationException surfaces verbatim, rule 3 duplicates included); allergy tags are
 * closable chips rendered from the record's comma-separated allergies field and persisted
 * back on save; the CRITICAL beacon reflects real allergy data; Delete Record confirms and
 * calls the DAO delete with a real Undo (the captured record is re-inserted).
 * The 3D anatomy viewer stays presentational and carries the record's injury notes.
 *
 * <p>The node tree is built in {@link #buildView()} — the programmatic replacement for the
 * former medical-profile.fxml: emergency HUD, allergy alert card, clearance stepper, 3D
 * anatomy viewer, clinical dossier, on-demand empty state.
 */
public class MedicalProfileController implements ScreenController {

    // ---- View fields (the former fx:id injections, now built by buildView) ----
    private StackPane rootPane;
    private BorderPane mainLayout;
    private M3TopAppBar topAppBar;
    private M3IconButton btnBack;
    private M3Button btnDeleteProfile;
    private M3Button btnSaveProfile;
    private M3StatCard statBloodType;
    private M3StatCard statPhysician;
    private M3Card cardAllergiesAlert;
    private M3PulseBeacon beaconAllergyAlert;
    private FlowPane paneAllergyChips;
    private M3Button btnAddAllergy;
    private M3Stepper stepperClearance;
    private M3IconButton btnResetCamera;
    private M3AnatomyViewer3D anatomyViewer;
    private Label lblActiveInjuryDetail;
    private M3TextField txtBloodType;
    private M3TextField txtConditions;
    private M3TextField txtAllergies;
    private M3TextField txtMedications;
    private M3TextField txtInjuries;
    private M3TextField txtDoctorName;
    private M3TextField txtDoctorPhone;
    private TextArea txtNotes;
    private VBox emptyStateContainer;
    private M3Button btnCreateProfile;
    private M3Button btnCustomerPicker;

    /** Overlay host for snackbars and dialogs, added to the screen root in code (no fx:id). */
    private final M3Overlay overlay = new M3Overlay();

    // ---- Loaded state (C9) ----
    private StackPane mainStateHost;
    private List<Customer> customers = List.of();
    private Map<Integer, MedicalProfile> profileByCustomer = Map.of();
    private Customer selectedCustomer;
    /** The loaded record for the selected customer; {@code null} = rule-3 empty. */
    private MedicalProfile currentProfile;

    /**
     * Builds the complete Clinical Medical &amp; Safety Console and initializes all behavior.
     * Same ordering semantics the FXMLLoader used to provide: the node tree exists and every
     * field is assigned before the former {@code initialize()} work runs.
     */
    public MedicalProfileController() {
        buildView();
        rootPane.getChildren().add(overlay);

        labelClearanceStepper();
        makeAllergyChipsRemovable();
        loadMedical();
        // Pressing Enter in the allergies field tags the chip (no mouse detour needed).

    // fx:id parity: every node the markup used to tag with fx:id keeps its JavaFX id, so
    // CSS #id selectors, Node.lookup("#..."), the cross-screen rail navigation
    // (findById("navCustomers") and friends) and the interaction tests keep working unchanged.
        rootPane.setId("rootPane");
        mainLayout.setId("mainLayout");
        topAppBar.setId("topAppBar");
        btnBack.setId("btnBack");
        btnDeleteProfile.setId("btnDeleteProfile");
        btnSaveProfile.setId("btnSaveProfile");
        statBloodType.setId("statBloodType");
        statPhysician.setId("statPhysician");
        cardAllergiesAlert.setId("cardAllergiesAlert");
        beaconAllergyAlert.setId("beaconAllergyAlert");
        paneAllergyChips.setId("paneAllergyChips");
        btnAddAllergy.setId("btnAddAllergy");
        stepperClearance.setId("stepperClearance");
        btnResetCamera.setId("btnResetCamera");
        anatomyViewer.setId("anatomyViewer");
        lblActiveInjuryDetail.setId("lblActiveInjuryDetail");
        txtBloodType.setId("txtBloodType");
        txtConditions.setId("txtConditions");
        txtAllergies.setId("txtAllergies");
        txtMedications.setId("txtMedications");
        txtInjuries.setId("txtInjuries");
        txtDoctorName.setId("txtDoctorName");
        txtDoctorPhone.setId("txtDoctorPhone");
        txtNotes.setId("txtNotes");
        emptyStateContainer.setId("emptyStateContainer");
        btnCreateProfile.setId("btnCreateProfile");
        txtAllergies.getInput().setOnAction(e -> onAddAllergyTag());
    }

    /**
     * Constructs the whole node tree (the programmatic replacement for medical-profile.fxml)
     * and wires every handler.
     */
    private void buildView() {
        mainLayout = new BorderPane();

        // Top app bar.
        topAppBar = new M3TopAppBar(I18n.tr("medical.title"),
                io.m3fx.controls.appbar.TopAppBarVariant.CENTER_ALIGNED);
        HBox.setHgrow(topAppBar, Priority.ALWAYS);
        btnBack = new M3IconButton(M3Icon.symbol("arrow_back"), IconButtonVariant.STANDARD);
        btnBack.setOnAction(e -> onNavigateBack());
        btnBack.setAccessibleText(I18n.tr("medical.a11y.back"));
        topAppBar.setNavigationIcon(btnBack);

        HBox appActions = new HBox(8);
        appActions.setAlignment(Pos.CENTER_RIGHT);
        appActions.setPadding(new Insets(0, 16, 0, 0));
        btnDeleteProfile = new M3Button(I18n.tr("medical.action.delete"), ButtonVariant.TEXT);
        btnDeleteProfile.setGraphic(M3Icon.symbol("delete"));
        btnDeleteProfile.setOnAction(e -> onDelete());
        btnSaveProfile = new M3Button(I18n.tr("medical.action.save"), ButtonVariant.FILLED);
        btnSaveProfile.setGraphic(M3Icon.symbol("check"));
        btnSaveProfile.setOnAction(e -> onSave());
        btnCustomerPicker = customerPickerButton();
        appActions.getChildren().addAll(btnCustomerPicker, btnDeleteProfile, btnSaveProfile);

        HBox appBarRow = new HBox();
        appBarRow.setAlignment(Pos.CENTER_LEFT);
        appBarRow.getStyleClass().add("app-bar-container");
        appBarRow.getChildren().addAll(topAppBar, appActions);
        mainLayout.setTop(appBarRow);

        // Center scrollable console.
        HBox consoleRow = new HBox(20);
        consoleRow.setPadding(new Insets(20, 24, 64, 24));

        // Zone A: emergency HUD & allergies.
        VBox emergencyZone = new VBox(16);
        emergencyZone.setPrefWidth(380);
        emergencyZone.setMinWidth(360);

        M3Card biometricsCard = new M3Card(CardVariant.ELEVATED);
        VBox biometricsContent = new VBox(12);
        biometricsContent.setPadding(new Insets(16));
        biometricsContent.getChildren().add(
                styledLabel(I18n.tr("medical.biometrics.title"), "title-small"));
        HBox biometricsRow = new HBox(12);
        statBloodType = new M3StatCard(I18n.tr("medical.stat.bloodType"), "O+",
                I18n.tr("medical.stat.rhPositive"));
        statPhysician = new M3StatCard(I18n.tr("medical.stat.physician"), "Dr. Vance", "01055443322");
        HBox.setHgrow(statBloodType, Priority.ALWAYS);
        HBox.setHgrow(statPhysician, Priority.ALWAYS);
        biometricsRow.getChildren().addAll(statBloodType, statPhysician);
        biometricsContent.getChildren().add(biometricsRow);
        biometricsCard.setContent(biometricsContent);

        // Critical allergies & warnings alert card.
        cardAllergiesAlert = new M3Card(CardVariant.OUTLINED);
        cardAllergiesAlert.getStyleClass().add("allergy-alert-card");
        VBox allergyContent = new VBox(12);
        allergyContent.setPadding(new Insets(16));
        HBox allergyHeader = new HBox(8);
        allergyHeader.setAlignment(Pos.CENTER_LEFT);
        beaconAllergyAlert = new M3PulseBeacon();
        beaconAllergyAlert.setStatus(M3PulseBeacon.BeaconStatus.CRITICAL);
        beaconAllergyAlert.setAccessibleText(I18n.tr("medical.a11y.allergyCritical"));
        allergyHeader.getChildren().addAll(
                beaconAllergyAlert,
                styledLabel(I18n.tr("medical.allergies.title"), "title-small"));
        paneAllergyChips = new FlowPane(8, 8);
        paneAllergyChips.getChildren().addAll(
                new M3Chip("Penicillin", ChipVariant.INPUT),
                new M3Chip("NSAIDs (Mild)", ChipVariant.INPUT));
        btnAddAllergy = new M3Button(I18n.tr("medical.action.addAllergy"), ButtonVariant.TONAL);
        btnAddAllergy.setOnAction(e -> onAddAllergyTag());
        allergyContent.getChildren().addAll(allergyHeader, paneAllergyChips, btnAddAllergy);
        cardAllergiesAlert.setContent(allergyContent);

        // Exercise clearance stepper card.
        M3Card clearanceCard = new M3Card(CardVariant.OUTLINED);
        VBox clearanceContent = new VBox(12);
        clearanceContent.setPadding(new Insets(16));
        clearanceContent.getChildren().add(
                styledLabel(I18n.tr("medical.clearance.title"), "title-small"));
        stepperClearance = new M3Stepper();
        stepperClearance.setCurrentStep(3);
        clearanceContent.getChildren().add(stepperClearance);
        clearanceCard.setContent(clearanceContent);

        emergencyZone.getChildren().addAll(biometricsCard, cardAllergiesAlert, clearanceCard);

        // Zone B: 3D anatomy viewer.
        VBox anatomyZone = new VBox(16);
        anatomyZone.setPrefWidth(460);
        HBox.setHgrow(anatomyZone, Priority.ALWAYS);
        M3Card anatomyCard = new M3Card(CardVariant.ELEVATED);
        VBox anatomyContent = new VBox(12);
        anatomyContent.setAlignment(Pos.CENTER);
        anatomyContent.setPadding(new Insets(16));
        HBox anatomyHeader = new HBox();
        anatomyHeader.setAlignment(Pos.CENTER_LEFT);
        btnResetCamera = new M3IconButton(M3Icon.symbol("refresh"), IconButtonVariant.STANDARD);
        btnResetCamera.setOnAction(e -> onReset3DCamera());
        btnResetCamera.setAccessibleText(I18n.tr("medical.a11y.resetCamera"));
        Region anatomySpacer = new Region();
        HBox.setHgrow(anatomySpacer, Priority.ALWAYS);
        anatomyHeader.getChildren().addAll(
                styledLabel(I18n.tr("medical.anatomy.title"), "title-small"),
                anatomySpacer,
                btnResetCamera);
        anatomyViewer = new M3AnatomyViewer3D();
        anatomyViewer.setPrefSize(420, 480);
        lblActiveInjuryDetail = new Label(I18n.tr("medical.anatomy.activeHotspot",
                "Right Patellar Tendinitis"));
        lblActiveInjuryDetail.getStyleClass().add("body-small");
        anatomyContent.getChildren().addAll(anatomyHeader, anatomyViewer, lblActiveInjuryDetail);
        anatomyCard.setContent(anatomyContent);
        anatomyZone.getChildren().add(anatomyCard);

        // Zone C: clinical dossier.
        VBox dossierZone = new VBox(16);
        dossierZone.setPrefWidth(420);
        dossierZone.setMinWidth(380);
        M3Card dossierCard = new M3Card(CardVariant.OUTLINED);
        VBox dossierContent = new VBox(14);
        dossierContent.setPadding(new Insets(16));
        dossierContent.getChildren().add(
                styledLabel(I18n.tr("medical.dossier.title"), "title-small"));
        txtBloodType = outlinedField(I18n.tr("medical.field.bloodType"),
                I18n.tr("medical.field.bloodTypeHint"));
        txtConditions = outlinedField(I18n.tr("medical.field.conditions"),
                I18n.tr("medical.field.conditionsHint"));
        txtAllergies = outlinedField(I18n.tr("medical.field.allergies"),
                I18n.tr("medical.field.allergiesHint"));
        txtMedications = outlinedField(I18n.tr("medical.field.medications"),
                I18n.tr("medical.field.medicationsHint"));
        txtInjuries = outlinedField(I18n.tr("medical.field.injuries"),
                I18n.tr("medical.field.injuriesHint"));
        txtDoctorName = outlinedField(I18n.tr("medical.field.doctor"),
                I18n.tr("medical.field.doctorHint"));
        txtDoctorPhone = outlinedField(I18n.tr("medical.field.doctorPhone"),
                I18n.tr("medical.field.doctorPhoneHint"));
        txtNotes = new TextArea();
        txtNotes.setPrefRowCount(4);
        txtNotes.setWrapText(true);
        txtNotes.setPromptText(I18n.tr("medical.field.notesPrompt"));
        dossierContent.getChildren().addAll(
                txtBloodType, txtConditions, txtAllergies, txtMedications, txtInjuries,
                new M3Divider(),
                styledLabel(I18n.tr("medical.dossier.physicianSection"), "label-large"),
                txtDoctorName, txtDoctorPhone,
                new M3Divider(),
                styledLabel(I18n.tr("medical.dossier.notesSection"), "label-large"),
                txtNotes);
        dossierCard.setContent(dossierContent);
        dossierZone.getChildren().add(dossierCard);

        consoleRow.getChildren().addAll(emergencyZone, anatomyZone, dossierZone);
        ScrollPane consoleScroll = new ScrollPane(consoleRow);
        consoleScroll.setFitToWidth(true);
        consoleScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        consoleScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        mainLayout.setCenter(consoleScroll);

        // On-demand empty state overlay pane (Rule 3). Side margins keep the pane off the
        // window edges and the helper label wraps instead of clipping ("…Create one on dema…"
        // in the medical-profile 600px shots); the button keeps its preferred width.
        emptyStateContainer = new VBox(16);
        emptyStateContainer.setAlignment(Pos.CENTER);
        emptyStateContainer.getStyleClass().add("empty-state-pane");
        emptyStateContainer.setPadding(new Insets(24));
        M3Icon emptyHeroIcon = M3Icon.symbol("favorite");
        emptyHeroIcon.getStyleClass().add("large-hero-icon");
        Label emptyHelperLabel = styledLabel(I18n.tr("medical.empty.helper"), "body-large");
        emptyHelperLabel.setWrapText(true);
        emptyHelperLabel.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        emptyHelperLabel.setMaxWidth(460);
        btnCreateProfile = new M3Button(I18n.tr("medical.action.create"), ButtonVariant.FILLED);
        btnCreateProfile.setMaxWidth(Region.USE_PREF_SIZE);
        btnCreateProfile.setOnAction(e -> onCreateOnDemand());
        emptyStateContainer.getChildren().addAll(
                emptyHeroIcon,
                styledLabel(I18n.tr("medical.empty.title"), "headline-medium"),
                emptyHelperLabel,
                btnCreateProfile);
        emptyStateContainer.setVisible(false);

        // The console stays mounted through every load (loadAsync swaps inside this host);
        // the rule-3 empty state overlays it.
        mainStateHost = new StackPane(mainLayout);

        rootPane = new StackPane();
        rootPane.getStyleClass().add("medical-profile-root");
        rootPane.getChildren().addAll(mainStateHost, emptyStateContainer);
    }

    /** The customer selector: a button opening an M3Menu over the loaded members. */
    private M3Button customerPickerButton() {
        M3Button picker = new M3Button(I18n.tr("medical.picker.select"), ButtonVariant.OUTLINED);
        picker.getStyleClass().add("customer-picker-btn");
        picker.setOnAction(e -> {
            M3Menu menu = new M3Menu();
            for (Customer customer : customers) {
                menu.item(customer.getFullName(), () -> selectCustomer(customer));
            }
            if (customers.isEmpty()) {
                menu.item(I18n.tr("medical.picker.empty"), () -> { });
            }
            menu.showBelow(picker);
        });
        return picker;
    }

    /** One M3TextField with an outlined variant, label and supporting text. */
    private static M3TextField outlinedField(String labelText, String supportingText) {
        M3TextField field = new M3TextField(labelText, TextFieldVariant.OUTLINED);
        field.setSupportingText(supportingText);
        return field;
    }

    /** Small label with one style class. */
    private static Label styledLabel(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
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
                I18n.tr("medical.snackbar.standaloneBack"));
    }

    // ------------------------------------------------------------------
    // Data loading (CustomerDao + MedicalProfileDao)
    // ------------------------------------------------------------------

    /**
     * Loads members and their medical profiles on a background task; defaults the selection to
     * the most recently joined member (highest id) and renders the record or the rule-3 empty
     * state for them.
     */
    public void loadMedical() {
        Data.loadAsync(mainStateHost,
                () -> {
                    Data.ensureReady();
                    List<Customer> loadedCustomers = new CustomerDao().findAll();
                    Map<Integer, MedicalProfile> profiles = new MedicalProfileDao().findAll()
                            .stream().collect(Collectors.toMap(
                                    MedicalProfile::getCustomerId, Function.identity()));
                    return new MedicalSnapshot(loadedCustomers, profiles);
                },
                snapshot -> {
                    customers = snapshot.customers();
                    profileByCustomer = snapshot.profiles();
                    if (selectedCustomer != null) {
                        Customer kept = customers.stream()
                                .filter(c -> c.getId() == selectedCustomer.getId())
                                .findFirst().orElse(null);
                        selectCustomer(kept);
                        return;
                    }
                    // Default: the most recently joined member (highest id).
                    Customer defaultCustomer = customers.isEmpty()
                            ? null : customers.get(customers.size() - 1);
                    selectCustomer(defaultCustomer);
                },
                error -> {
                    swapToEmptyState();
                    emptyStateContainer.getChildren().setAll(
                            UiKit.errorState(error.getMessage(), this::loadMedical));
                });
    }

    /** One load's worth of DAO data. */
    private record MedicalSnapshot(List<Customer> customers,
                                   Map<Integer, MedicalProfile> profiles) {
    }

    /** Selects a member and renders their record or the rule-3 empty state. */
    private void selectCustomer(Customer customer) {
        selectedCustomer = customer;
        btnCustomerPicker.setText(customer == null
                ? I18n.tr("medical.picker.select")
                : I18n.tr("medical.picker.selected", customer.getFullName()));
        if (customer == null) {
            swapToEmptyState();
            return;
        }
        currentProfile = profileByCustomer.get(customer.getId());
        if (currentProfile == null) {
            clearDossierFields();
            swapToEmptyState();
            return;
        }
        restoreConsole();
        applyProfileToFields(currentProfile);
        refreshEmergencyCards(currentProfile);
    }

    /** Clears the dossier fields for a fresh rule-3 profile. */
    private void clearDossierFields() {
        txtBloodType.setText("");
        txtConditions.setText("");
        txtAllergies.setText("");
        paneAllergyChips.getChildren().clear();
        txtMedications.setText("");
        txtInjuries.setText("");
        txtDoctorName.setText("");
        txtDoctorPhone.setText("");
        txtNotes.setText("");
    }

    /** Maps a loaded record onto the dossier fields, allergy chips and emergency cards. */
    private void applyProfileToFields(MedicalProfile profile) {
        txtBloodType.setText(profile.getBloodType() == null ? "" : profile.getBloodType());
        txtConditions.setText(nvl(profile.getConditions()));
        txtAllergies.setText("");
        paneAllergyChips.getChildren().clear();
        for (String tag : splitAllergies(profile.getAllergies())) {
            paneAllergyChips.getChildren().add(createAllergyChip(tag));
        }
        txtMedications.setText(nvl(profile.getMedications()));
        txtInjuries.setText(nvl(profile.getInjuries()));
        txtDoctorName.setText(nvl(profile.getDoctorName()));
        txtDoctorPhone.setText(nvl(profile.getDoctorPhone()));
        txtNotes.setText(nvl(profile.getNotes()));
    }

    /** Syncs the emergency HUD cards and the allergy beacon from real record data. */
    private void refreshEmergencyCards(MedicalProfile profile) {
        String bloodType = profile.getBloodType() == null ? "" : profile.getBloodType();
        statBloodType.setValue(bloodType.isEmpty() ? "—" : bloodType);
        statBloodType.setDeltaText(bloodType.endsWith("+") ? I18n.tr("medical.stat.rhPositive")
                : bloodType.endsWith("-") ? I18n.tr("medical.stat.rhNegative")
                        : I18n.tr("medical.stat.notRecorded"));
        String doctor = nvl(profile.getDoctorName());
        statPhysician.setValue(doctor.isEmpty() ? "—" : doctor);
        statPhysician.setDeltaText(nvl(profile.getDoctorPhone()));

        List<String> allergies = splitAllergies(profile.getAllergies());
        if (allergies.isEmpty() || (allergies.size() == 1
                && allergies.get(0).equalsIgnoreCase("None"))) {
            beaconAllergyAlert.setStatus(M3PulseBeacon.BeaconStatus.ONLINE);
            beaconAllergyAlert.setAccessibleText(I18n.tr("medical.a11y.allergyNormal"));
            lblActiveInjuryDetail.setText(profile.getInjuries() == null
                    || profile.getInjuries().isBlank()
                    || "None".equalsIgnoreCase(profile.getInjuries())
                    ? I18n.tr("medical.anatomy.noInjury")
                    : I18n.tr("medical.anatomy.injuryNotes", profile.getInjuries()));
        } else {
            beaconAllergyAlert.setStatus(M3PulseBeacon.BeaconStatus.CRITICAL);
            beaconAllergyAlert.setAccessibleText(
                    I18n.tr("medical.a11y.allergyCount", allergies.size()));
            lblActiveInjuryDetail.setText(nvl(profile.getInjuries()));
        }
    }

    /** Splits the record's comma-separated allergy field into clean tag strings. */
    private static List<String> splitAllergies(String allergies) {
        if (allergies == null || allergies.isBlank()
                || "None".equalsIgnoreCase(allergies.trim())) {
            return List.of();
        }
        return List.of(allergies.split(",\s*"));
    }

    private static String nvl(String value) {
        return value == null ? "" : value;
    }

    // ------------------------------------------------------------------
    // Actions
    // ------------------------------------------------------------------

    /**
     * Delete Record: destructive, so it confirms first and then calls the DAO delete; the
     * snackbar offers a real Undo (the captured record is re-inserted through the DAO).
     */
    public void onDelete() {
        if (currentProfile == null || selectedCustomer == null) {
            overlay.showSnackbar(I18n.tr("medical.snackbar.noRecord"));
            return;
        }
        MedicalProfile doomed = currentProfile;
        String memberName = selectedCustomer.getFullName();
        M3Button cancel = M3Button.text(I18n.tr("medical.dialog.keep"));
        M3Button delete = M3Button.text(I18n.tr("medical.action.delete"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("medical.dialog.title"),
                new Label(I18n.tr("medical.dialog.body", memberName)),
                cancel, delete);
        dialog.setDefaultAction(delete::activate);
        delete.setOnAction(e -> {
            dialog.hide();
            MedicalProfileDao dao = new MedicalProfileDao();
            Data.submit(
                    () -> {
                        dao.delete(doomed.getId());
                        return doomed;
                    },
                    deleted -> {
                        swapToEmptyState();
                        overlay.showSnackbar(
                                I18n.tr("medical.snackbar.deleted"),
                                I18n.tr("medical.action.undo"), () -> {
                                    MedicalProfileDao restoreDao = new MedicalProfileDao();
                                    Data.submit(
                                            () -> restoreDao.insert(deleted),
                                            restored -> {
                                                selectCustomer(selectedCustomer);
                                                overlay.showSnackbar(
                                                        I18n.tr("medical.snackbar.undone"));
                                            },
                                            error -> overlay.showSnackbar(
                                                    I18n.tr("medical.snackbar.undoError",
                                                            error.getMessage())));
                                });
                    },
                    error -> overlay.showSnackbar(
                            I18n.tr("medical.snackbar.deleteError", error.getMessage())));
        });
        cancel.setOnAction(e -> dialog.hide());
        overlay.showDialog(dialog);
    }

    /**
     * Saves the clinical dossier as a real record: field errors name the problem, the DAO's
     * verdict (rule 3 duplicates, phone format) surfaces verbatim, and success syncs the
     * emergency cards from the freshly written row.
     */
    public void onSave() {
        if (selectedCustomer == null) {
            overlay.showSnackbar(I18n.tr("medical.snackbar.selectFirst"));
            return;
        }
        String bloodType = txtBloodType.getText() == null ? "" : txtBloodType.getText().trim();
        String doctor = txtDoctorName.getText() == null ? "" : txtDoctorName.getText().trim();
        String doctorPhone = txtDoctorPhone.getText() == null
                ? "" : txtDoctorPhone.getText().trim();
        boolean bloodOk = bloodType.matches("(A|B|AB|O)[+-]");
        boolean doctorOk = !doctor.isEmpty();
        boolean phoneOk = !doctorPhone.isEmpty();
        txtBloodType.setError(!bloodOk);
        txtDoctorName.setError(!doctorOk);
        txtDoctorPhone.setError(!phoneOk);
        if (!bloodOk || !doctorOk || !phoneOk) {
            overlay.showSnackbar(I18n.tr("medical.snackbar.fixFields"));
            return;
        }
        List<String> allergies = new java.util.ArrayList<>();
        for (Node node : paneAllergyChips.getChildren()) {
            if (node instanceof M3Chip chip) {
                allergies.add(chip.getText());
            }
        }
        boolean inserting = currentProfile == null;
        MedicalProfileDao dao = new MedicalProfileDao();
        MedicalProfile target = inserting
                ? new MedicalProfile(0, selectedCustomer.getId(), bloodType,
                        txtConditions.getText().trim(), String.join(", ", allergies),
                        txtMedications.getText().trim(), txtInjuries.getText().trim(),
                        doctor, doctorPhone, txtNotes.getText().trim(),
                        LocalDate.now().toString())
                : currentProfile;
        if (!inserting) {
            target.setBloodType(bloodType);
            target.setConditions(txtConditions.getText().trim());
            target.setAllergies(String.join(", ", allergies));
            target.setMedications(txtMedications.getText().trim());
            target.setInjuries(txtInjuries.getText().trim());
            target.setDoctorName(doctor);
            target.setDoctorPhone(doctorPhone);
            target.setNotes(txtNotes.getText().trim());
            target.setUpdatedDate(LocalDate.now().toString());
        }
        Data.submit(
                () -> {
                    if (inserting) {
                        return dao.insert(target);
                    }
                    dao.update(target);
                    return target;
                },
                saved -> {
                    currentProfile = saved;
                    profileByCustomer.put(selectedCustomer.getId(), saved);
                    refreshEmergencyCards(saved);
                    overlay.showSnackbar(I18n.tr("medical.snackbar.saved", memberLabel()));
                },
                error -> overlay.showSnackbar(
                        I18n.tr("medical.snackbar.saveError", error.getMessage())));
    }

    private String memberLabel() {
        return selectedCustomer == null ? I18n.tr("medical.picker.memberFallback")
                : selectedCustomer.getFullName();
    }

    /** Adds an allergy tag chip from the field; duplicates and blanks are called out. */
    public void onAddAllergyTag() {
        String tag = txtAllergies.getText();
        if (tag == null || tag.isBlank()) {
            txtAllergies.setError(true);
            overlay.showSnackbar(I18n.tr("medical.snackbar.typeAllergy"));
            return;
        }
        String cleaned = tag.trim();
        if (containsTag(cleaned)) {
            overlay.showSnackbar(I18n.tr("medical.snackbar.alreadyTagged", cleaned));
            return;
        }
        paneAllergyChips.getChildren().add(createAllergyChip(cleaned));
        txtAllergies.setError(false);
        txtAllergies.setText("");
    }

    /** Resets the 3D camera pose via the viewer's own API. */
    public void onReset3DCamera() {
        anatomyViewer.resetCamera();
        overlay.showSnackbar(I18n.tr("medical.snackbar.cameraReset"));
    }

    /** Rule 3: profile is created on demand — swap the empty state for the console. */
    public void onCreateOnDemand() {
        clearDossierFields();
        restoreConsole();
        overlay.showSnackbar(I18n.tr("medical.snackbar.initialized", memberLabel()));
    }

    // ------------------------------------------------------------------
    // Demo record, chips and layout swaps
    // ------------------------------------------------------------------

    private void labelClearanceStepper() {
        stepperClearance.getStepTitles().addAll(
                I18n.tr("medical.step.screening"), I18n.tr("medical.step.assessment"),
                I18n.tr("medical.step.rehabPlan"), I18n.tr("medical.step.returnToPlay"));
    }

    /** Allergy chips become closable with a working remove callback. */
    private void makeAllergyChipsRemovable() {
        for (Node node : paneAllergyChips.getChildren()) {
            if (node instanceof M3Chip chip) {
                chip.setOnClose(() -> paneAllergyChips.getChildren().remove(chip));
            }
        }
    }

    private boolean containsTag(String tag) {
        for (Node node : paneAllergyChips.getChildren()) {
            if (node instanceof M3Chip chip && tag.equalsIgnoreCase(chip.getText())) {
                return true;
            }
        }
        return false;
    }

    private M3Chip createAllergyChip(String tag) {
        M3Chip chip = new M3Chip(tag, ChipVariant.INPUT);
        chip.setClosable(true);
        chip.setOnClose(() -> paneAllergyChips.getChildren().remove(chip));
        return chip;
    }

    private void swapToEmptyState() {
        emptyStateContainer.setVisible(true);
        emptyStateContainer.setManaged(true);
        mainLayout.setVisible(false);
        mainLayout.setManaged(false);
    }

    private void restoreConsole() {
        emptyStateContainer.setVisible(false);
        emptyStateContainer.setManaged(false);
        mainLayout.setVisible(true);
        mainLayout.setManaged(true);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Navigates by firing the shell's own pinned rail button (same pathway as clicking the
     * rail). Outside the shell — standalone previews and tests — it answers with a
     * snackbar instead of pretending to navigate.
     */
    private void navigateViaShellRail(String railButtonId, String fallbackText) {
        Node railButton = findInScene(railButtonId);
        if (railButton instanceof ButtonBase button && !button.isDisabled()) {
            button.fire();
            return;
        }
        overlay.showSnackbar(fallbackText);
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
