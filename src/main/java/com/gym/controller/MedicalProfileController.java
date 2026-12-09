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
import com.gym.ui.Dialogs;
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

public class MedicalProfileController implements ScreenController {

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
    @FXML private M3Overlay overlay;

    @FXML private StackPane mainStateHost;
    private List<Customer> customers = List.of();
    private static final double COLUMN_STACK_BREAKPOINT = 1200;

    private Map<Integer, MedicalProfile> profileByCustomer = new HashMap<>();
    private final List<Node> designedEmptyState = new ArrayList<>();
    private Customer selectedCustomer;
    private MedicalProfile currentProfile;

    public MedicalProfileController() {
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
        stepperClearance.setCurrentStep(3);
        labelClearanceStepper();
        makeAllergyChipsRemovable();
        if (!MedicalProfileDao.operatorMayRead(SessionContext.role())) {
            showRestricted();
            return;
        }
        if (!MedicalProfileDao.operatorMayDelete(SessionContext.role())) {
            btnDeleteProfile.setVisible(false);
            btnDeleteProfile.setManaged(false);
        }
        loadMedical();
    }

    private void wireDataDirection() {
        for (M3TextField field : List.of(txtDoctorName, txtConditions, txtAllergies,
                txtMedications, txtInjuries)) {
            BidiText.apply(field.getInput(), field.getText());
            field.getInput().textProperty().addListener(
                    (obs, oldText, newText) -> BidiText.apply(field.getInput(), newText));
        }
        BidiText.apply(txtNotes, txtNotes.getText());
        txtNotes.textProperty().addListener(
                (obs, oldText, newText) -> BidiText.apply(txtNotes, newText));
    }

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

    private void wireView() {
        btnBack.setOnAction(e -> onNavigateBack());
        btnDeleteProfile.setOnAction(e -> onDelete());
        com.gym.ui.PermissionGate.apply(btnDeleteProfile, com.gym.model.Permission.MEDICAL_DELETE);
        btnSaveProfile.setOnAction(e -> onSave());
        com.gym.ui.PermissionGate.apply(btnSaveProfile, com.gym.model.Permission.MEDICAL_WRITE);
        btnAddAllergy.setOnAction(e -> onAddAllergyTag());
        btnResetCamera.setOnAction(e -> onReset3DCamera());
        btnCreateProfile.setOnAction(e -> onCreateOnDemand());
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
        txtBloodType.setNodeOrientation(javafx.geometry.NodeOrientation.LEFT_TO_RIGHT);
        txtAllergies.getInput().setOnAction(e -> onAddAllergyTag());
    }

    @Override
    public Parent getRoot() {
        return rootPane;
    }


    public void onNavigateBack() {
        navigateViaShellRail("navCustomers",
                I18n.tr("medical.status.standaloneBack"));
    }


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
                    Customer defaultCustomer = customers.isEmpty()
                            ? null : customers.get(customers.size() - 1);
                    selectCustomer(defaultCustomer);
                },
                error -> showState(UiKit.errorState(causeOf(error), this::loadMedical)));
    }

    private record MedicalSnapshot(List<Customer> customers,
                                   Map<Integer, MedicalProfile> profiles) {
    }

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

    private void resetEmergencyCards() {
        statBloodType.setValue("—");
        statBloodType.setDeltaText(I18n.tr("medical.stat.notRecorded"));
        statPhysician.setValue("—");
        statPhysician.setDeltaText("");
        beaconAllergyAlert.setStatus(M3PulseBeacon.BeaconStatus.ONLINE);
        beaconAllergyAlert.setAccessibleText(I18n.tr("medical.a11y.allergyNormal"));
        lblActiveInjuryDetail.setText(I18n.tr("medical.anatomy.noInjury"));
    }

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
        Dialogs.show(overlay, dialog, Dialogs.Dismiss.EXPLICIT);
    }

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

    public void onReset3DCamera() {
        anatomyViewer.resetCamera();
        overlay.showStatus(I18n.tr("medical.status.cameraReset"));
    }

    public void onCreateOnDemand() {
        clearDossierFields();
        resetEmergencyCards();
        restoreConsole();
        overlay.showStatus(I18n.tr("medical.status.initialized", memberLabel()));
    }


    private void labelClearanceStepper() {
        stepperClearance.getStepTitles().addAll(
                I18n.tr("medical.step.screening"), I18n.tr("medical.step.assessment"),
                I18n.tr("medical.step.rehabPlan"), I18n.tr("medical.step.returnToPlay"));
    }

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

    private void showDesignedEmptyState() {
        swapToEmptyState();
        emptyStateContainer.getChildren().setAll(designedEmptyState);
    }

    private void showState(Node state) {
        swapToEmptyState();
        emptyStateContainer.getChildren().setAll(state);
    }

    private void showNoMembers() {
        showState(UiKit.emptyState(I18n.tr("medical.empty.noMembers"), null, null));
    }

    private static String causeOf(Throwable error) {
        String message = com.gym.ui.PermissionGate.message(error);
        return message == null || message.isBlank()
                ? error.getClass().getSimpleName() : message;
    }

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
