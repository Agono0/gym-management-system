package com.gym.controller;

import com.gym.model.Equipment;
import com.gym.model.EquipmentCondition;
import com.gym.model.EquipmentStatus;
import com.gym.dao.EquipmentDao;
import com.gym.exception.ValidationException;
import com.gym.ui.Data;
import com.gym.ui.Dialogs;
import com.gym.ui.I18n;
import com.gym.ui.UiKit;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.common.M3Tooltip;
import io.m3fx.controls.data.M3DataTable;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.scene3d.M3ModelViewer3D;
import io.m3fx.controls.scene3d.M3ModelViewer3D.ModelType;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.sheet.M3SideSheet;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.controls.textfield.TextFieldVariant;
import io.m3fx.controls.layout.WindowSizeClass;
import javafx.animation.AnimationTimer;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class EquipmentController implements ScreenController {

    private static final int STATUS_COLUMN_INDEX = 4;

    @FXML private StackPane viewRoot;
    @FXML private BorderPane layout;
    @FXML private SplitPane workspaceSplit;
    @FXML private VBox ledgerPane;
    @FXML private VBox inspectorPane;
    @FXML private StackPane ledgerStateHost;
    @FXML private StackPane stateOverlay;
    @FXML private M3DataTable<Equipment> equipmentTableView;
    @FXML private Label viewerEmptyHint;
    @FXML private Label selectedModelTitleLabel;
    @FXML private M3ModelViewer3D modelViewer3D;
    @FXML private M3Chip conditionNewChip;
    @FXML private M3Chip conditionGoodChip;
    @FXML private M3Chip conditionFairChip;
    @FXML private M3Chip conditionPoorChip;
    @FXML private M3Chip statusAvailChip;
    @FXML private M3Chip statusMaintChip;
    @FXML private M3Chip statusRetireChip;
    @FXML private M3Chip allAssetsChip;
    @FXML private M3Chip cardioChip;
    @FXML private M3Chip strengthChip;
    @FXML private M3Chip freeWeightsChip;
    @FXML private M3Chip recoveryChip;
    @FXML private M3Button addBtn;
    @FXML private M3Button resetCamBtn;
    @FXML private M3Button exportBtn;
    @FXML private M3Button refreshBtn;
    @FXML private M3Button logMaintenanceBtn;
    @FXML private javafx.scene.layout.FlowPane conditionPane;
    @FXML private javafx.scene.layout.FlowPane statusPane;
    @FXML private javafx.scene.layout.HBox actionRow;
    @FXML private javafx.scene.control.Label inspectorEmptyLabel;
    @FXML private M3Button deleteBtn;
    @FXML private M3SideSheet maintenanceSideSheet;
    @FXML private M3DataTable<String> maintenanceHistoryTable;
    @FXML private M3Overlay overlay;

    @FXML private VBox compactWorkspace;
    private WindowSizeClass equipmentWidthClass = WindowSizeClass.EXPANDED;

    private final ObjectProperty<Equipment> selected = new SimpleObjectProperty<>(this, "selected");
    private boolean applyingSelection;
    private List<Equipment> loaded = List.of();
    private String activeCategory;

    static final String[] EQUIPMENT_CATEGORIES = {"CARDIO", "STRENGTH", "FREE WEIGHTS", "RECOVERY"};

    public EquipmentController() {
        viewRoot = FxmlSupport.load(this, "equipment");
        populateEquipmentColumns();
        wireView();
        viewRoot.widthProperty().addListener((obs, oldWidth, width) -> {
            double w = width.doubleValue();
            if (w <= 0) {
                return;
            }
            WindowSizeClass next = WindowSizeClass.forWidth(w);
            if (next == equipmentWidthClass) {
                return;
            }
            equipmentWidthClass = next;
            javafx.application.Platform.runLater(this::applyEquipmentLayout);
        });

        loadEquipment();
        applyInspectorPresence(false);
    }

    private void wireView() {
        addBtn.setOnAction(e -> onAdd());
        exportBtn.setOnAction(e -> onExportCsv());
        refreshBtn.setOnAction(e -> onRefresh());
        resetCamBtn.setOnAction(e -> onResetCamera());
        logMaintenanceBtn.setOnAction(e -> handleLogMaintenanceToday());
        deleteBtn.setOnAction(e -> handleDeleteSelected());
        equipmentTableView.setOnRowAction(this::selectEquipment);

        ToggleGroup categoryGroup = new ToggleGroup();
        categoryGroup.getToggles().addAll(
                allAssetsChip, cardioChip, strengthChip, freeWeightsChip, recoveryChip);
        wireCategoryChip(allAssetsChip, categoryGroup, null);
        wireCategoryChip(cardioChip, categoryGroup, "CARDIO");
        wireCategoryChip(strengthChip, categoryGroup, "STRENGTH");
        wireCategoryChip(freeWeightsChip, categoryGroup, "FREE WEIGHTS");
        wireCategoryChip(recoveryChip, categoryGroup, "RECOVERY");

        ToggleGroup conditionGroup = new ToggleGroup();
        ToggleGroup statusGroup = new ToggleGroup();
        wireSelectionChip(conditionNewChip, conditionGroup, () -> applyCondition(EquipmentCondition.NEW));
        wireSelectionChip(conditionGoodChip, conditionGroup, () -> applyCondition(EquipmentCondition.GOOD));
        wireSelectionChip(conditionFairChip, conditionGroup, () -> applyCondition(EquipmentCondition.FAIR));
        wireSelectionChip(conditionPoorChip, conditionGroup, () -> applyCondition(EquipmentCondition.POOR));
        wireSelectionChip(statusAvailChip, statusGroup, () -> applyStatus(EquipmentStatus.AVAILABLE));
        wireSelectionChip(statusMaintChip, statusGroup, () -> applyStatus(EquipmentStatus.IN_MAINTENANCE));
        wireSelectionChip(statusRetireChip, statusGroup, () -> applyStatus(EquipmentStatus.RETIRED));

        for (M3Chip inspectorChip : List.of(conditionNewChip, conditionGoodChip,
                conditionFairChip, conditionPoorChip, statusAvailChip, statusMaintChip,
                statusRetireChip)) {
            Tooltip.install(inspectorChip, M3Tooltip.plain(
                    I18n.tr("equipment.tooltip.selectFirst")));
        }
        Tooltip.install(logMaintenanceBtn, M3Tooltip.plain(I18n.tr("equipment.tooltip.selectRow")));
        Tooltip.install(deleteBtn, M3Tooltip.plain(I18n.tr("equipment.tooltip.selectRow")));
    }

    private void populateEquipmentColumns() {
        if (!equipmentTableView.getColumns().isEmpty()) {
            return;
        }
        equipmentTableView.getColumns().setAll(
                new M3DataTable.Column<Equipment>(I18n.tr("equipment.column.id"), e -> String.valueOf(e.getId()), 38)
                        .withMinWidth(36),
                new M3DataTable.Column<Equipment>(I18n.tr("equipment.column.name"), e -> nvl(e.getName()), 166)
                        .withMinWidth(154),
                new M3DataTable.Column<Equipment>(I18n.tr("equipment.column.category"), e -> categoryLabel(e.getCategory()), 110)
                        .withMinWidth(104),
                new M3DataTable.Column<Equipment>(I18n.tr("equipment.column.condition"), e -> labelOf(e.getCondition()), 82)
                        .withMinWidth(78),
                new M3DataTable.Column<Equipment>(I18n.tr("equipment.column.status"), e -> labelOf(e.getStatus()), 112)
                        .withMinWidth(106),
                new M3DataTable.Column<Equipment>(I18n.tr("equipment.column.lastMaint"), e -> nvl(e.getLastMaintenance()), 90)
                        .withMinWidth(86));
    }

    private void wireCategoryChip(M3Chip chip, ToggleGroup group, String category) {
        chip.setToggleGroup(group);
        chip.setOnAction(e -> {
            enforceSingleSelection(chip);
            onCategoryChanged(category);
        });
    }

    private void wireSelectionChip(M3Chip chip, ToggleGroup group, Runnable apply) {
        chip.setToggleGroup(group);
        chip.setOnAction(e -> {
            if (!chip.isSelected()) {
                chip.setSelected(true);
            }
            apply.run();
        });
    }

    private void enforceSingleSelection(M3Chip chip) {
        if (!chip.isSelected()) {
            chip.setSelected(true);
        }
    }

    private void applyEquipmentLayout() {
        boolean compact = equipmentWidthClass != WindowSizeClass.EXPANDED;
        if (compact) {
            compactWorkspace.getChildren().setAll(ledgerPane, inspectorPane);
            layout.setCenter(compactWorkspace);
            return;
        }
        boolean stacked = compactWorkspace.getChildren().contains(ledgerPane)
                || compactWorkspace.getChildren().contains(inspectorPane);
        if (stacked) {
            compactWorkspace.getChildren().clear();
        }
        if (stacked || workspaceSplit.getItems().isEmpty()) {
            workspaceSplit.getItems().setAll(ledgerPane, inspectorPane);
            workspaceSplit.setDividerPositions(0.56);
        }
        layout.setCenter(workspaceSplit);
    }

    private static String nvl(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }

    private static String labelOf(EquipmentCondition condition) {
        if (condition == null) {
            return "—";
        }
        return switch (condition) {
            case NEW -> I18n.tr("equipment.condition.new");
            case GOOD -> I18n.tr("equipment.condition.good");
            case FAIR -> I18n.tr("equipment.condition.fair");
            case POOR -> I18n.tr("equipment.condition.poor");
        };
    }

    private static String labelOf(EquipmentStatus status) {
        if (status == null) {
            return "—";
        }
        return switch (status) {
            case AVAILABLE -> I18n.tr("equipment.status.available");
            case IN_MAINTENANCE -> I18n.tr("equipment.status.maintenance");
            case RETIRED -> I18n.tr("equipment.status.retired");
        };
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }


    public void loadEquipment() {
        stateOverlay.getChildren().clear();
        stateOverlay.setVisible(false);
        Data.loadAsync(ledgerStateHost,
                () -> {
                    Data.ensureReady();
                    return new ArrayList<>(new EquipmentDao().findAll());
                },
                equipment -> {
                    loaded = equipment;
                    onCategoryChanged(activeCategory);
                    if (equipment.isEmpty()) {
                        stateOverlay.getChildren().setAll(UiKit.emptyState(
                                I18n.tr("equipment.empty.title"),
                                I18n.tr("equipment.action.addDialog"), this::onAdd));
                        stateOverlay.setVisible(true);
                    }
                    Equipment current = selected.get();
                    if (current != null) {
                        Equipment refreshed = equipment.stream()
                                .filter(e -> e.getId() == current.getId())
                                .findFirst().orElse(null);
                        selectEquipment(refreshed);
                    }
                },
                error -> {
                    stateOverlay.getChildren().setAll(
                            UiKit.errorState(error.getMessage(), this::loadEquipment));
                    stateOverlay.setVisible(true);
                });
    }

    static String categoryLabel(String category) {
        String value = nvl(category);
        String key = "equipment.category." + value.trim().toUpperCase();
        String text = I18n.tr(key);
        return text.equals(key) ? value : text;
    }

    private void onCategoryChanged(String category) {
        activeCategory = category;
        List<Equipment> filtered = new ArrayList<>();
        for (Equipment item : loaded) {
            if (category == null || category.equalsIgnoreCase(
                    item.getCategory() == null ? "" : item.getCategory().trim())) {
                filtered.add(item);
            }
        }
        equipmentTableView.getItems().setAll(filtered);
        if (selected.get() != null
                && filtered.stream().noneMatch(e -> e.getId() == selected.get().getId())) {
            selectEquipment(null);
        }
    }


    public void selectEquipment(Equipment item) {
        selected.set(item);
        applyingSelection = true;
        try {
            EquipmentCondition condition = item == null ? null : item.getCondition();
            EquipmentStatus status = item == null ? null : item.getStatus();
            conditionNewChip.setSelected(condition == EquipmentCondition.NEW);
            conditionGoodChip.setSelected(condition == EquipmentCondition.GOOD);
            conditionFairChip.setSelected(condition == EquipmentCondition.FAIR);
            conditionPoorChip.setSelected(condition == EquipmentCondition.POOR);
            statusAvailChip.setSelected(status == EquipmentStatus.AVAILABLE);
            statusMaintChip.setSelected(status == EquipmentStatus.IN_MAINTENANCE);
            statusRetireChip.setSelected(status == EquipmentStatus.RETIRED);
        } finally {
            applyingSelection = false;
        }
        boolean hasSelection = item != null;
        for (M3Chip inspectorChip : List.of(conditionNewChip, conditionGoodChip,
                conditionFairChip, conditionPoorChip, statusAvailChip, statusMaintChip,
                statusRetireChip)) {
            inspectorChip.setDisable(!hasSelection);
        }
        logMaintenanceBtn.setDisable(!hasSelection);
        deleteBtn.setDisable(!hasSelection);
        applyInspectorPresence(hasSelection);
        if (item == null) {
            selectedModelTitleLabel.setText(I18n.tr("equipment.inspector.none"));
            modelViewer3D.setCurrentModel(ModelType.WORKOUT_BENCH);
            viewerEmptyHint.setVisible(true);
            viewerEmptyHint.setManaged(true);
            return;
        }
        selectedModelTitleLabel.setText(item.getName());
        modelViewer3D.setCurrentModel(modelForCategory(item.getCategory()));
        viewerEmptyHint.setVisible(false);
        viewerEmptyHint.setManaged(false);
    }

    static ModelType modelForCategory(String category) {
        String value = category == null ? "" : category.trim().toUpperCase();
        return switch (value) {
            case "CARDIO" -> ModelType.TREADMILL;
            case "STRENGTH" -> ModelType.SQUAT_RACK;
            case "FREE WEIGHTS" -> ModelType.DUMBBELL;
            case "RECOVERY" -> ModelType.KETTLEBELL;
            default -> ModelType.WORKOUT_BENCH;
        };
    }

    public void applyCondition(EquipmentCondition condition) {
        Equipment item = selected.get();
        EquipmentCondition previous = item == null ? null : item.getCondition();
        applyInspectorChange(I18n.tr("equipment.noun.condition"),
                row -> row.setCondition(condition),
                row -> row.setCondition(previous));
    }

    public void applyStatus(EquipmentStatus status) {
        Equipment item = selected.get();
        EquipmentStatus previous = item == null ? null : item.getStatus();
        applyInspectorChange(I18n.tr("equipment.noun.status"),
                row -> row.setStatus(status),
                row -> row.setStatus(previous));
    }


    private void applyInspectorPresence(boolean hasSelection) {
        conditionPane.setVisible(hasSelection);
        conditionPane.setManaged(hasSelection);
        statusPane.setVisible(hasSelection);
        statusPane.setManaged(hasSelection);
        actionRow.setVisible(hasSelection);
        actionRow.setManaged(hasSelection);
        inspectorEmptyLabel.setVisible(!hasSelection);
        inspectorEmptyLabel.setManaged(!hasSelection);
    }

    private void applyInspectorChange(String what,
                                      java.util.function.Consumer<Equipment> change,
                                      java.util.function.Consumer<Equipment> revert) {
        Equipment item = selected.get();
        if (item == null) {
            overlay.showStatus(I18n.tr("equipment.tooltip.selectRow"));
            selectEquipment(null);
            return;
        }
        applyingSelection = true;
        try {
            change.accept(item);
        } finally {
            applyingSelection = false;
        }
        Data.submit(
                () -> {
                    EquipmentDao dao = new EquipmentDao();
                    dao.update(item);
                    Equipment stored = dao.findById(item.getId());
                    return stored == null ? item : stored;
                },
                updated -> {
                    overlay.showStatus(I18n.tr("equipment.status.updated", updated.getName(), what));
                    replaceLedgerRow(updated);
                },
                error -> {
                    applyingSelection = true;
                    try {
                        revert.accept(item);
                    } finally {
                        applyingSelection = false;
                    }
                    overlay.showStatus(I18n.tr("equipment.status.updateFailed", what, error.getMessage()));
                    selectEquipment(item);
                });
    }

    private void replaceLedgerRow(Equipment fresh) {
        List<Equipment> rows = new ArrayList<>(loaded);
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).getId() == fresh.getId()) {
                rows.set(i, fresh);
                break;
            }
        }
        loaded = rows;
        ObservableList<Equipment> drawn = equipmentTableView.getItems();
        for (int i = 0; i < drawn.size(); i++) {
            if (drawn.get(i).getId() == fresh.getId()) {
                drawn.set(i, fresh);
                break;
            }
        }
        selectEquipment(fresh);
    }


    private int captureStatusAssetId;
    private EquipmentStatus captureStatusBefore;

    public void applyStatusForCapture(int equipmentId) {
        new AnimationTimer() {
            @Override
            public void handle(long now) {
                Equipment item = loaded.stream().filter(e -> e.getId() == equipmentId)
                        .findFirst().orElse(null);
                if (item == null) {
                    return;
                }
                stop();
                captureStatusAssetId = equipmentId;
                captureStatusBefore = item.getStatus();
                selectEquipment(item);
                boolean toMaintenance = captureStatusBefore == EquipmentStatus.AVAILABLE;
                (toMaintenance ? statusMaintChip : statusAvailChip).fire();
            }
        }.start();
    }

    public boolean ledgerShowsCaptureChange() {
        EquipmentStatus drawn = drawnStatus(captureStatusAssetId);
        return drawn != null && captureStatusBefore != null && drawn != captureStatusBefore;
    }

    public EquipmentStatus drawnStatus(int equipmentId) {
        for (Node row : equipmentTableView.lookupAll(".m3-data-table-row")) {
            if (!(row instanceof HBox cells) || cells.getChildren().size() <= STATUS_COLUMN_INDEX
                    || !(cells.getChildren().get(0) instanceof Label idCell)
                    || !String.valueOf(equipmentId).equals(idCell.getText())) {
                continue;
            }
            if (cells.getChildren().get(STATUS_COLUMN_INDEX) instanceof Label statusCell) {
                for (EquipmentStatus candidate : EquipmentStatus.values()) {
                    if (labelOf(candidate).equals(statusCell.getText())) {
                        return candidate;
                    }
                }
            }
        }
        return null;
    }


    public void onAdd() {
        M3TextField nameField = new M3TextField(I18n.tr("equipment.add.name"), TextFieldVariant.OUTLINED);
        M3TextField categoryField = new M3TextField(
                I18n.tr("equipment.add.category"), TextFieldVariant.OUTLINED);
        categoryField.setSupportingText(I18n.tr("equipment.add.categoryHelper"));
        M3TextField purchaseField = new M3TextField(
                I18n.tr("equipment.add.purchase"), TextFieldVariant.OUTLINED);
        Label hint = new Label(I18n.tr("equipment.add.hint"));
        hint.setWrapText(true);

        M3Button cancel = M3Button.text(I18n.tr("equipment.dialog.cancel"));
        M3Button add = M3Button.text(I18n.tr("equipment.action.addDialog"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("equipment.add.title"), new VBox(10,
                UiKit.formRow(I18n.tr("equipment.add.row.name"), nameField),
                UiKit.formRow(I18n.tr("equipment.add.row.category"), categoryField),
                UiKit.formRow(I18n.tr("equipment.add.row.purchased"), purchaseField),
                hint),
                cancel, add);
        dialog.setDefaultAction(add::activate);
        add.setOnAction(e -> {
            String name = nameField.getText().trim();
            String category = categoryField.getText().trim().toUpperCase();
            String purchase = purchaseField.getText().trim();
            boolean nameOk = !name.isEmpty();
            boolean categoryOk = !category.isEmpty();
            boolean purchaseOk = purchase.isEmpty() || purchase.matches("\\d{4}-\\d{2}-\\d{2}");
            nameField.setError(!nameOk);
            categoryField.setError(!categoryOk);
            purchaseField.setError(!purchaseOk);
            if (!nameOk || !categoryOk || !purchaseOk) {
                return;
            }
            EquipmentDao dao = new EquipmentDao();
            Dialogs.setBusy(dialog, true);
            Data.submit(
                    () -> dao.insert(new Equipment(0, name, category,
                            purchase.isEmpty() ? null : purchase,
                            EquipmentCondition.NEW, EquipmentStatus.AVAILABLE, null)),
                    inserted -> {
                        dialog.hide();
                        loadEquipment();
                        overlay.showStatus(I18n.tr("equipment.status.added",
                                inserted.getName(), inserted.getId()));
                    },
                    error -> {
                        Dialogs.setBusy(dialog, false);
                        overlay.showStatus(
                                I18n.tr("equipment.status.addFailed", error.getMessage()));
                    });
        });
        cancel.setOnAction(e -> dialog.hide());
        Dialogs.show(overlay, dialog);
    }

    public void handleLogMaintenanceToday() {
        Equipment item = selected.get();
        if (item == null) {
            overlay.showStatus(I18n.tr("equipment.tooltip.selectRow"));
            return;
        }
        final int equipmentId = item.getId();
        final String today = LocalDate.now().toString();
        EquipmentDao dao = new EquipmentDao();
        Data.submit(
                () -> {
                    Equipment fresh = dao.findById(equipmentId);
                    if (fresh == null) {
                        throw new ValidationException("Equipment #" + equipmentId
                                + " no longer exists");
                    }
                    fresh.setStatus(EquipmentStatus.IN_MAINTENANCE);
                    fresh.setLastMaintenance(today);
                    dao.update(fresh);
                    return fresh;
                },
                updated -> {
                    item.setStatus(updated.getStatus());
                    item.setLastMaintenance(updated.getLastMaintenance());
                    overlay.showStatus(I18n.tr("equipment.status.maintLogged",
                            updated.getName(), today));
                    selectEquipment(item);
                },
                error -> overlay.showStatus(
                        I18n.tr("equipment.status.maintFailed", error.getMessage())));
    }

    public void handleDeleteSelected() {
        Equipment item = selected.get();
        if (item == null) {
            overlay.showStatus(I18n.tr("equipment.tooltip.selectRow"));
            return;
        }
        UiKit.confirmDialog(overlay, I18n.tr("equipment.delete.title"),
                I18n.tr("equipment.delete.body", item.getName()),
                I18n.tr("equipment.delete.confirm"), I18n.tr("equipment.dialog.cancel"),
                () -> {
                    EquipmentDao dao = new EquipmentDao();
                    Data.submit(
                            () -> {
                                dao.delete(item.getId());
                                return item;
                            },
                            deleted -> {
                                overlay.showStatus(I18n.tr("equipment.status.deleted", deleted.getName()));
                                selectEquipment(null);
                                loadEquipment();
                            },
                            error -> overlay.showStatus(
                                    I18n.tr("equipment.status.deleteFailed", error.getMessage())));
                });
    }

    public void onExportCsv() {
        if (loaded.isEmpty()) {
            overlay.showStatus(I18n.tr("equipment.status.nothingToExport"));
            return;
        }
        List<Equipment> snapshot = List.copyOf(loaded);
        Data.submit(
                () -> {
                    Path dir = Path.of("build", "exports");
                    Files.createDirectories(dir);
                    String stamp = LocalDateTime.now()
                            .format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
                    Path file = dir.resolve("equipment-ledger-" + stamp + ".csv");
                    StringBuilder csv = new StringBuilder(
                            "id,name,category,purchase_date,condition,status,last_maintenance\n");
                    for (Equipment item : snapshot) {
                        csv.append(item.getId()).append(',')
                                .append(csvCell(item.getName())).append(',')
                                .append(csvCell(item.getCategory())).append(',')
                                .append(csvCell(item.getPurchaseDate())).append(',')
                                .append(csvCell(labelOf(item.getCondition()))).append(',')
                                .append(csvCell(labelOf(item.getStatus()))).append(',')
                                .append(csvCell(item.getLastMaintenance())).append('\n');
                    }
                    Files.writeString(file, csv.toString(), StandardCharsets.UTF_8);
                    return file;
                },
                file -> overlay.showStatus(I18n.tr("equipment.status.exported",
                        snapshot.size(), file.toAbsolutePath())),
                error -> overlay.showStatus(I18n.tr("equipment.status.exportFailed",
                        error.getMessage())));
    }

    private static String csvCell(String value) {
        String safe = value == null ? "" : value;
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n")) {
            return '"' + safe.replace("\"", "\"\"") + '"';
        }
        return safe;
    }

    public void onRefresh() {
        loadEquipment();
    }

    public void onResetCamera() {
        modelViewer3D.resetCamera();
    }

    public void selectEquipmentById(int id) {
        Equipment match = loaded.stream()
                .filter(item -> item.getId() == id)
                .findFirst().orElse(null);
        selectEquipment(match);
    }
}
