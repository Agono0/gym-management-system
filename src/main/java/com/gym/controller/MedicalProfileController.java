package com.gym.controller;

import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chip.ChipVariant;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.data.M3StatCard;
import io.m3fx.controls.data.M3Stepper;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.effect.M3PulseBeacon;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.scene3d.M3AnatomyViewer3D;
import io.m3fx.controls.textfield.M3TextField;
import javafx.fxml.FXML;
import javafx.scene.Node;
import com.gym.dao.CustomerDao;
import com.gym.dao.MedicalProfileDao;
import com.gym.model.Customer;
import com.gym.model.MedicalProfile;
import com.gym.model.StaffRole;
import com.gym.ui.BidiText;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.SessionContext;
import com.gym.ui.UiKit;
import com.gym.util.PhoneUtil;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.StackPane;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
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
 * <p>Rules 15 and 16: the console loads only for an operator the rule lets read medical data, and a
 * refused viewer gets the restricted state with no profile read at all; Save and Delete Record pass
 * the signed-in role to the DAO, which owns the gate; Delete Record is absent for a MANAGER because
 * rule 16 makes deletion an ADMIN action.
 *
 * <p>The node tree lives in {@code /fxml/medical-profile.fxml} (standard FXML: it loads with a
 * plain {@link javafx.fxml.FXMLLoader}); loading it injects every {@code @FXML} field below,
 * and {@link #wireView()} adds what markup cannot express — handlers, the stepper titles and
 * the removable-chip callbacks.
 */
public class MedicalProfileController implements ScreenController {

    // ---- View fields (injected from medical-profile.fxml) ----
    @FXML private StackPane rootPane;
    @FXML private BorderPane mainLayout;
    @FXML private M3TopAppBar topAppBar;
    @FXML private M3IconButton btnBack;
    @FXML private M3Button btnDeleteProfile;
    @FXML private M3Button btnSaveProfile;
    @FXML private M3StatCard statBloodType;
    @FXML private M3StatCard statPhysician;
    @FXML private M3Card cardAllergiesAlert;
    @FXML private M3PulseBeacon beaconAllergyAlert;
    @FXML private FlowPane paneAllergyChips;
    @FXML private M3Button btnAddAllergy;
    @FXML private M3Stepper stepperClearance;
    @FXML private M3IconButton btnResetCamera;
    @FXML private M3AnatomyViewer3D anatomyViewer;
    @FXML private Label lblActiveInjuryDetail;
    /** The three console columns and the hosts that re-flow them at a narrow width. */
    @FXML private javafx.scene.layout.VBox columnsStack;
    @FXML private javafx.scene.layout.HBox topRow;
    @FXML private javafx.scene.layout.VBox bottomSlot;
    @FXML private javafx.scene.layout.VBox columnRight;
    @FXML private M3TextField txtBloodType;
    @FXML private M3TextField txtConditions;
    @FXML private M3TextField txtAllergies;
    @FXML private M3TextField txtMedications;
    @FXML private M3TextField txtInjuries;
    @FXML private M3TextField txtDoctorName;
    @FXML private M3TextField txtDoctorPhone;
    @FXML private TextArea txtNotes;
    @FXML private VBox emptyStateContainer;
    @FXML private M3Button btnCreateProfile;
    @FXML private M3Button btnCustomerPicker;
    /** Overlay host for status messages and dialogs (declared as the last child in the FXML). */
    @FXML private M3Overlay overlay;

    // ---- Loaded state (C9) ----
    @FXML private StackPane mainStateHost;
    private List<Customer> customers = List.of();
    /**
     * The loaded records by member id. A delete removes its entry, so the console cannot show a
     * record that no longer exists and Save cannot update a row that is gone.
     */
    /**
     * Below this width the three console columns cannot sit side by side: the form column is
     * 380, the anatomy column needs 420 for its 3D viewer and the right column is 420, so the
     * row needs about 1260 plus the 20 px gaps. At 1100 the row used to overflow the scroll
     * body and cut the left card, in both languages. Under the breakpoint the right column
     * drops below the other two and takes the full width instead of being clipped.
     */
    private static final double COLUMN_STACK_BREAKPOINT = 1200;

    private Map<Integer, MedicalProfile> profileByCustomer = new HashMap<>();
    /**
     * The designed rule-3 empty state exactly as the FXML built it. The container is also the
     * host for the error, restricted and no-members states, so the designed children are kept
     * here and put back whenever a member with no record is selected again.
     */
    private final List<Node> designedEmptyState = new ArrayList<>();
    private Customer selectedCustomer;
    /** The loaded record for the selected customer; {@code null} = rule-3 empty. */
    private MedicalProfile currentProfile;

    /**
     * Creates the screen: loads the FXML tree (which injects every field, overlay included),
     * wires behavior and starts the first real load. Same ordering semantics the FXMLLoader
     * used to provide: the node tree exists before the former {@code initialize()} work runs.
     */
    public MedicalProfileController() {
        // The node tree lives in /fxml/medical-profile.fxml; loading it injects every @FXML field.
        rootPane = FxmlSupport.load(this, "medical-profile");
        designedEmptyState.addAll(emptyStateContainer.getChildren());
        wireView();
        wireDataDirection();
        columnsStack.widthProperty().addListener((obs, oldWidth, newWidth) -> {
            double w = newWidth.doubleValue();
            if (w <= 0) {
                return;
            }
            javafx.application.Platform.runLater(() -> applyColumnLayout(w));
        });
        // Former build order, kept for parity: the step index clamps to 0 while the stepper
        // has no titles, so the titles must be added after this call.
        stepperClearance.setCurrentStep(3);
        labelClearanceStepper();
        makeAllergyChipsRemovable();
        // Rule 15: the console loads only for an operator the rule lets read medical data. A
        // denied viewer gets the restricted state and no profile is read from the database.
        if (!MedicalProfileDao.operatorMayRead(SessionContext.role())) {
            showRestricted();
            return;
        }
        // Rule 16: only an ADMIN deletes a medical record, so the action is absent for a MANAGER
        // rather than present and refusing; onDelete enforces the same rule if it is called anyway.
        if (!MedicalProfileDao.operatorMayDelete(SessionContext.role())) {
            btnDeleteProfile.setVisible(false);
            btnDeleteProfile.setManaged(false);
        }
        loadMedical();
    }

    /**
     * Makes the console's free-text fields follow the script of the data they hold. A member's
     * doctor may be recorded in Arabic and read in an English session, or the other way round;
     * the field then takes the direction of its own value instead of the page's. Only the input
     * node is re-pointed, so the field's own Arabic label keeps the page direction. The code
     * fields (blood type, phone) are fixed-shape Latin and keep their direction.
     */
    private void wireDataDirection() {
        for (M3TextField field : List.of(txtDoctorName, txtConditions, txtAllergies,
                txtMedications, txtInjuries)) {
            BidiText.apply(field.getInput(), field.getText());
            field.getInput().textProperty().addListener(
                    (obs, oldText, newText) -> BidiText.apply(field.getInput(), newText));
        }
        // The notes box is a plain TextArea: it takes the direction itself.
        BidiText.apply(txtNotes, txtNotes.getText());
        txtNotes.textProperty().addListener(
                (obs, oldText, newText) -> BidiText.apply(txtNotes, newText));
    }

    /**
     * Re-flows the three console columns for the current width. Wide keeps the single row; narrow
     * moves the right column under the other two so no card is cut. The move is guarded because a
     * node that is already a child of the target cannot be added again.
     */
    private void applyColumnLayout(double width) {
        boolean stacked = width > 0 && width < COLUMN_STACK_BREAKPOINT;
        if (stacked) {
            if (topRow.getChildren().contains(columnRight)) {
                topRow.getChildren().remove(columnRight);
            }
            if (!bottomSlot.getChildren().contains(columnRight)) {
                bottomSlot.getChildren().add(columnRight);
            }
            columnRight.setPrefWidth(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
            columnRight.setMaxWidth(Double.MAX_VALUE);
        } else {
            if (bottomSlot.getChildren().contains(columnRight)) {
                bottomSlot.getChildren().remove(columnRight);
            }
            if (!topRow.getChildren().contains(columnRight)) {
                topRow.getChildren().add(columnRight);
            }
            columnRight.setPrefWidth(420);
            columnRight.setMaxWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        }
        bottomSlot.setManaged(stacked);
        bottomSlot.setVisible(stacked);
    }

    /**
     * Wires behavior onto the nodes loaded from {@code medical-profile.fxml}: every button
     * handler and the customer-picker menu (markup cannot express them).
     */
    private void wireView() {
        btnBack.setOnAction(e -> onNavigateBack());
        btnDeleteProfile.setOnAction(e -> onDelete());
        // Staff write and read medical notes (rule 15); deleting one is an admin's call.
        com.gym.ui.PermissionGate.apply(btnDeleteProfile, com.gym.model.Permission.MEDICAL_DELETE);
        btnSaveProfile.setOnAction(e -> onSave());
        // Writing a medical record is a manager's call under rule 15, so the button says so before
        // the operator fills a form the DAO would refuse.
        com.gym.ui.PermissionGate.apply(btnSaveProfile, com.gym.model.Permission.MEDICAL_WRITE);
        btnAddAllergy.setOnAction(e -> onAddAllergyTag());
        btnResetCamera.setOnAction(e -> onReset3DCamera());
        btnCreateProfile.setOnAction(e -> onCreateOnDemand());
        // The customer selector: a button opening an M3Menu over the loaded members.
        btnCustomerPicker.setOnAction(e -> {
            M3Menu menu = new M3Menu();
            for (Customer customer : customers) {
                menu.item(customer.getFullName(), () -> selectCustomer(customer));
            }
            if (customers.isEmpty()) {
                menu.item(I18n.tr("medical.picker.empty"), () -> { });
            }
            menu.showBelow(btnCustomerPicker);
        });
        // The blood type is a Latin token with a trailing neutral sign, so in the RTL paragraph
        // the "+" detaches and draws to the left of the letter ("+O" for the stored "O+"). The
        // field keeps its own LTR direction, the same fix the typeahead rows use for Latin data.
        txtBloodType.setNodeOrientation(javafx.geometry.NodeOrientation.LEFT_TO_RIGHT);
        // Pressing Enter in the allergies field tags the chip (no mouse detour needed).
        txtAllergies.getInput().setOnAction(e -> onAddAllergyTag());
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
                I18n.tr("medical.status.standaloneBack"));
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
        if (!MedicalProfileDao.operatorMayRead(SessionContext.role())) {
            showRestricted();
            return;
        }
        Data.loadAsync(mainStateHost,
                () -> {
                    Data.ensureReady();
                    List<Customer> loadedCustomers = new CustomerDao().findAll();
                    Map<Integer, MedicalProfile> profiles =
                            new MedicalProfileDao().findAllForOperator(SessionContext.role())
                                    .stream().collect(Collectors.toMap(
                                            MedicalProfile::getCustomerId, Function.identity()));
                    return new MedicalSnapshot(loadedCustomers, profiles);
                },
                snapshot -> {
                    customers = snapshot.customers();
                    profileByCustomer = new HashMap<>(snapshot.profiles());
                    if (customers.isEmpty()) {
                        // Rule 3 needs a member: with an empty roster there is no profile to
                        // create, so the screen says so instead of offering Create.
                        selectedCustomer = null;
                        currentProfile = null;
                        btnCustomerPicker.setText(I18n.tr("medical.picker.empty"));
                        resetEmergencyCards();
                        showNoMembers();
                        return;
                    }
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
                error -> showState(UiKit.errorState(causeOf(error), this::loadMedical)));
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
            resetEmergencyCards();
            showDesignedEmptyState();
            return;
        }
        currentProfile = profileByCustomer.get(customer.getId());
        if (currentProfile == null) {
            clearDossierFields();
            resetEmergencyCards();
            showDesignedEmptyState();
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
        statPhysician.setAutoValueDirection(true);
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

    /**
     * The neutral HUD for a member with no record, or for no member at all: no blood type, no
     * physician, an ONLINE beacon and the "no injury notes" line. Nothing here is a guess and
     * nothing is carried over from the member selected before.
     */
    private void resetEmergencyCards() {
        statBloodType.setValue("—");
        statBloodType.setDeltaText(I18n.tr("medical.stat.notRecorded"));
        statPhysician.setValue("—");
        statPhysician.setDeltaText("");
        beaconAllergyAlert.setStatus(M3PulseBeacon.BeaconStatus.ONLINE);
        beaconAllergyAlert.setAccessibleText(I18n.tr("medical.a11y.allergyNormal"));
        lblActiveInjuryDetail.setText(I18n.tr("medical.anatomy.noInjury"));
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
     * status message offers a real Undo (the captured record is re-inserted through the DAO).
     */
    public void onDelete() {
        StaffRole operator = SessionContext.role();
        if (!MedicalProfileDao.operatorMayDelete(operator)) {
            overlay.showStatus(I18n.tr("medical.status.deleteAdminOnly"));
            return;
        }
        if (currentProfile == null || selectedCustomer == null) {
            overlay.showStatus(I18n.tr("medical.status.noRecord"));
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
                        dao.delete(doomed.getId(), operator);
                        return doomed;
                    },
                    deleted -> {
                        profileByCustomer.remove(deleted.getCustomerId());
                        currentProfile = null;
                        resetEmergencyCards();
                        showDesignedEmptyState();
                        overlay.showStatus(
                                I18n.tr("medical.status.deleted"),
                                I18n.tr("medical.action.undo"), () -> {
                                    MedicalProfileDao restoreDao = new MedicalProfileDao();
                                    Data.submit(
                                            () -> restoreDao.insert(deleted, operator),
                                            restored -> {
                                                profileByCustomer.put(
                                                        restored.getCustomerId(), restored);
                                                selectCustomer(selectedCustomer);
                                                overlay.showStatus(
                                                        I18n.tr("medical.status.undone"));
                                            },
                                            error -> overlay.showStatus(
                                                    I18n.tr("medical.status.undoError",
                                                            com.gym.ui.PermissionGate.message(error))));
                                });
                    },
                    error -> overlay.showStatus(
                            I18n.tr("medical.status.deleteError", com.gym.ui.PermissionGate.message(error))));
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
            overlay.showStatus(I18n.tr("medical.status.selectFirst"));
            return;
        }
        String bloodType = txtBloodType.getText() == null ? "" : txtBloodType.getText().trim();
        String doctor = txtDoctorName.getText() == null ? "" : txtDoctorName.getText().trim();
        String doctorPhone = txtDoctorPhone.getText() == null
                ? "" : txtDoctorPhone.getText().trim();
        boolean bloodOk = bloodType.matches("(A|B|AB|O)[+-]");
        // The physician is optional, as MedicalProfileDao.validate says: a member with a
        // condition but no doctor is a real member. The number is checked only when given.
        boolean phoneOk = doctorPhone.isEmpty() || PhoneUtil.isValid(doctorPhone);
        txtBloodType.setError(!bloodOk);
        txtDoctorName.setError(false);
        txtDoctorPhone.setError(!phoneOk);
        if (!bloodOk || !phoneOk) {
            overlay.showStatus(I18n.tr("medical.status.fixFields"));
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
        StaffRole operator = SessionContext.role();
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
                        return dao.insert(target, operator);
                    }
                    dao.update(target, operator);
                    return target;
                },
                saved -> {
                    currentProfile = saved;
                    profileByCustomer.put(selectedCustomer.getId(), saved);
                    refreshEmergencyCards(saved);
                    overlay.showStatus(I18n.tr("medical.status.saved", memberLabel()));
                },
                error -> overlay.showStatus(
                        I18n.tr("medical.status.saveError", com.gym.ui.PermissionGate.message(error))));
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
            overlay.showStatus(I18n.tr("medical.status.typeAllergy"));
            return;
        }
        String cleaned = tag.trim();
        if (containsTag(cleaned)) {
            overlay.showStatus(I18n.tr("medical.status.alreadyTagged", cleaned));
            return;
        }
        paneAllergyChips.getChildren().add(createAllergyChip(cleaned));
        txtAllergies.setError(false);
        txtAllergies.setText("");
    }

    /** Resets the 3D camera pose via the viewer's own API. */
    public void onReset3DCamera() {
        anatomyViewer.resetCamera();
        overlay.showStatus(I18n.tr("medical.status.cameraReset"));
    }

    /** Rule 3: profile is created on demand — swap the empty state for the console. */
    public void onCreateOnDemand() {
        clearDossierFields();
        // A profile that does not exist yet has no blood type, no physician and no allergy
        // alert, so the HUD starts neutral instead of keeping the last member's values.
        resetEmergencyCards();
        restoreConsole();
        overlay.showStatus(I18n.tr("medical.status.initialized", memberLabel()));
    }

    // ------------------------------------------------------------------
    // Chips, stepper copy and layout swaps
    // ------------------------------------------------------------------

    /** Localizes the clearance stepper titles. */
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

    /** Puts the designed rule-3 empty state back into the state host. */
    private void showDesignedEmptyState() {
        swapToEmptyState();
        emptyStateContainer.getChildren().setAll(designedEmptyState);
    }

    /** Replaces the state host's content with a built state: an error, a refusal, no members. */
    private void showState(Node state) {
        swapToEmptyState();
        emptyStateContainer.getChildren().setAll(state);
    }

    /**
     * No members on file. A medical profile belongs to a member (rule 3), so there is nothing to
     * create from here and no Create action to offer: the roster is where a member is added.
     */
    private void showNoMembers() {
        showState(UiKit.emptyState(I18n.tr("medical.empty.noMembers"), null, null));
    }

    /** The failure text for the error state; a null message would render as an empty line. */
    private static String causeOf(Throwable error) {
        String message = com.gym.ui.PermissionGate.message(error);
        return message == null || message.isBlank()
                ? error.getClass().getSimpleName() : message;
    }

    /**
     * Rule 15: answers a denied viewer with the restricted state instead of the console. Nothing
     * is loaded — the profiles never leave the database — and the dossier, the picker and the
     * save/delete actions stay inside the hidden main layout.
     */
    private void showRestricted() {
        StaffRole operator = SessionContext.role();
        showState(UiKit.restrictedState(
                I18n.tr("medical.restricted.title"),
                I18n.tr("medical.restricted.body", operator == null
                        ? I18n.tr("medical.restricted.noSession") : operator.toString())));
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
     * status message instead of pretending to navigate.
     */
    private void navigateViaShellRail(String railButtonId, String fallbackText) {
        Node railButton = findInScene(railButtonId);
        if (railButton instanceof ButtonBase button && !button.isDisabled()) {
            button.fire();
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
