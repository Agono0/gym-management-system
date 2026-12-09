package com.gym.controller;

import com.gym.model.Equipment;
import com.gym.model.EquipmentCondition;
import com.gym.model.EquipmentStatus;
import com.gym.dao.EquipmentDao;
import com.gym.exception.ValidationException;
import com.gym.ui.Data;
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

/**
 * Equipment Inventory &amp; 3D Diagnostics screen on real {@link EquipmentDao} data (C5).
 *
 * <p>Conforms to docs/ui/facility/EQUIPMENT_INVENTORY_UI.md Section 7 and the
 * {@code com.gym.ui} foundation contracts (app-ui-foundation.md): the ledger is an
 * {@link M3DataTable} loaded through {@link Data#loadAsync} (search/sort/pagination come from
 * the table itself), the inspector chips drive {@link EquipmentDao#update}, "Log Today's
 * Maintenance" is one atomic update (status IN_MAINTENANCE + lastMaintenance = today, rule 13
 * reading: the two fields change together, not as independent hand edits), Delete is the DAO's
 * hard delete behind the confirm-dialog contract (the Equipment model has no INACTIVE-like
 * status; see app-ui-foundation.md §8), and Export writes a real CSV whose absolute path is
 * announced in a status message. The 3D twin is presentational: it binds the selected row's name and
 * maps the category to a display model.
 *
 * <p>The node tree lives in {@code /fxml/equipment.fxml} (standard FXML: it loads with a plain
 * {@link javafx.fxml.FXMLLoader}); loading it injects every {@code @FXML} field below, and
 * {@link #wireView()} adds what markup cannot express — handlers, toggle groups, tooltips and
 * the ledger columns.
 */
public class EquipmentController implements ScreenController {

    /** The ledger's status column, counted from the id column in {@link #populateEquipmentColumns()}. */
    private static final int STATUS_COLUMN_INDEX = 4;

    // ---- View fields (injected from equipment.fxml) ----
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
    /** The inspector's control groups: drawn only when an asset is selected. */
    @FXML private javafx.scene.layout.FlowPane conditionPane;
    @FXML private javafx.scene.layout.FlowPane statusPane;
    @FXML private javafx.scene.layout.HBox actionRow;
    @FXML private javafx.scene.control.Label inspectorEmptyLabel;
    @FXML private M3Button deleteBtn;
    @FXML private M3SideSheet maintenanceSideSheet;
    @FXML private M3DataTable<String> maintenanceHistoryTable;
    @FXML private M3Overlay overlay;

    /** Compact counterpart of the workspace: the SAME panes stacked full-width. Starts EMPTY;
     * created in code because it holds no nodes until the first compact swap. */
    /** Compact counterpart of the workspace: the SAME panes stacked full-width. Declared empty in
     * {@code equipment.fxml} and filled by {@link #applyEquipmentLayout()} on the first compact
     * swap, so the file shows every container of the screen. */
    @FXML private VBox compactWorkspace;
    /** Current window width class driving the workspace swap. */
    private WindowSizeClass equipmentWidthClass = WindowSizeClass.EXPANDED;

    private final ObjectProperty<Equipment> selected = new SimpleObjectProperty<>(this, "selected");
    /** Guards chip-group writes while a selection apply is in flight. */
    private boolean applyingSelection;
    private List<Equipment> loaded = List.of();
    /** The active category filter; {@code null} = All Assets. */
    private String activeCategory;

    /** Real seeded categories: the filter chips and the zone mapping both key on these. */
    static final String[] EQUIPMENT_CATEGORIES = {"CARDIO", "STRENGTH", "FREE WEIGHTS", "RECOVERY"};

    /** Creates the screen: loads the FXML tree, wires behavior and starts the first real load. */
    public EquipmentController() {
        // The node tree lives in /fxml/equipment.fxml; loading it injects every @FXML field.
        viewRoot = FxmlSupport.load(this, "equipment");
        populateEquipmentColumns();
        wireView();
        // Width-class listener (library breakpoints, same pattern as the dashboard's
        // applyDashboardLayout): swaps the split workspace for the stacked counterpart.
        // Deferred with Platform.runLater so the children lists are never mutated
        // re-entrantly mid-layout.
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

    /**
     * Wires behavior onto the nodes loaded from {@code equipment.fxml}: handlers, the
     * category/condition/status toggle groups, and the honest disabled-state tooltips (markup
     * cannot express any of them).
     */
    private void wireView() {
        addBtn.setOnAction(e -> onAdd());
        exportBtn.setOnAction(e -> onExportCsv());
        refreshBtn.setOnAction(e -> onRefresh());
        resetCamBtn.setOnAction(e -> onResetCamera());
        logMaintenanceBtn.setOnAction(e -> handleLogMaintenanceToday());
        deleteBtn.setOnAction(e -> handleDeleteSelected());
        equipmentTableView.setOnRowAction(this::selectEquipment);

        // Category filter chips: one ToggleGroup for the radio semantics (the acted-on chip
        // always stays selected, so the category change applies on every activation).
        ToggleGroup categoryGroup = new ToggleGroup();
        categoryGroup.getToggles().addAll(
                allAssetsChip, cardioChip, strengthChip, freeWeightsChip, recoveryChip);
        wireCategoryChip(allAssetsChip, categoryGroup, null);
        wireCategoryChip(cardioChip, categoryGroup, "CARDIO");
        wireCategoryChip(strengthChip, categoryGroup, "STRENGTH");
        wireCategoryChip(freeWeightsChip, categoryGroup, "FREE WEIGHTS");
        wireCategoryChip(recoveryChip, categoryGroup, "RECOVERY");

        // Inspector selection chips: the ToggleGroup provides the radio semantics; the action
        // applies the change to the selected equipment through the DAO.
        ToggleGroup conditionGroup = new ToggleGroup();
        ToggleGroup statusGroup = new ToggleGroup();
        wireSelectionChip(conditionNewChip, conditionGroup, () -> applyCondition(EquipmentCondition.NEW));
        wireSelectionChip(conditionGoodChip, conditionGroup, () -> applyCondition(EquipmentCondition.GOOD));
        wireSelectionChip(conditionFairChip, conditionGroup, () -> applyCondition(EquipmentCondition.FAIR));
        wireSelectionChip(conditionPoorChip, conditionGroup, () -> applyCondition(EquipmentCondition.POOR));
        wireSelectionChip(statusAvailChip, statusGroup, () -> applyStatus(EquipmentStatus.AVAILABLE));
        wireSelectionChip(statusMaintChip, statusGroup, () -> applyStatus(EquipmentStatus.IN_MAINTENANCE));
        wireSelectionChip(statusRetireChip, statusGroup, () -> applyStatus(EquipmentStatus.RETIRED));

        // Honest disabled state: every inspector control acts on the selected ledger row, so
        // without a selection they start disabled (library disabled styling + a tooltip
        // explaining why) instead of promising a write they cannot route.
        for (M3Chip inspectorChip : List.of(conditionNewChip, conditionGoodChip,
                conditionFairChip, conditionPoorChip, statusAvailChip, statusMaintChip,
                statusRetireChip)) {
            Tooltip.install(inspectorChip, M3Tooltip.plain(
                    I18n.tr("equipment.tooltip.selectFirst")));
        }
        Tooltip.install(logMaintenanceBtn, M3Tooltip.plain(I18n.tr("equipment.tooltip.selectRow")));
        Tooltip.install(deleteBtn, M3Tooltip.plain(I18n.tr("equipment.tooltip.selectRow")));
    }

    /** Builds the ledger columns from the real equipment fields. */
    private void populateEquipmentColumns() {
        if (!equipmentTableView.getColumns().isEmpty()) {
            return;
        }
        equipmentTableView.getColumns().setAll(
                new M3DataTable.Column<Equipment>(I18n.tr("equipment.column.id"), e -> String.valueOf(e.getId()), 38)
                        .withMinWidth(36),
                // The name column owns the ledger's spare width: asset names ("Rogue Monster Squat
                // Rack", "Hex Dumbbell Rack (5-40kg)") wrap only when this column is squeezed, and
                // a wrapped row is taller than the page's flat row height. Every column's minimum
                // is its single-line width so a squeezed table never wraps a cell it need not.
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

    /** Wires one category filter chip; {@code category == null} is the "All Assets" chip. */
    private void wireCategoryChip(M3Chip chip, ToggleGroup group, String category) {
        chip.setToggleGroup(group);
        chip.setOnAction(e -> {
            enforceSingleSelection(chip);
            onCategoryChanged(category);
        });
    }

    /** Wires one inspector selection chip into its toggle group with radio semantics. */
    private void wireSelectionChip(M3Chip chip, ToggleGroup group, Runnable apply) {
        chip.setToggleGroup(group);
        chip.setOnAction(e -> {
            // Radio semantics: the acted-on chip is always the selected one (the ToggleGroup
            // deselects the siblings; the guard covers clicking the already-selected chip).
            if (!chip.isSelected()) {
                chip.setSelected(true);
            }
            apply.run();
        });
    }

    /** Radio semantics: the acted-on chip stays selected even after ToggleGroup toggles it. */
    private void enforceSingleSelection(M3Chip chip) {
        if (!chip.isSelected()) {
            chip.setSelected(true);
        }
    }

    /**
     * Applies the current width class to the workspace by swapping between the desktop
     * 56/44 split and the compact full-width stack. The two panes are the same nodes in both
     * arrangements, so each swap has to reparent them explicitly in both directions.
     */
    private void applyEquipmentLayout() {
        boolean compact = equipmentWidthClass != WindowSizeClass.EXPANDED;
        if (compact) {
            compactWorkspace.getChildren().setAll(ledgerPane, inspectorPane);
            layout.setCenter(compactWorkspace);
            return;
        }
        // Coming back to the split has to hand both panes over explicitly. The compact stack
        // reparents them out of the split pane's content while the split's item list still
        // names them, so "items is empty" is never true on this path: guarding the re-add on
        // it left the split mounted with its divider and nothing on either side, which is how
        // the ledger, the 3D viewer and the inspector all vanished after a status write
        // resized the page back to the wide class. Take the panes out of the stack first, so
        // the re-add is a plain reparent instead of a "node already has a parent" failure.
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

    /** Null-safe cell text: blank values render as an em dash. */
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

    // ------------------------------------------------------------------
    // Ledger loading (EquipmentDao on a background task)
    // ------------------------------------------------------------------

    /**
     * Loads the equipment ledger through {@link Data#loadAsync}: real rows or the honest empty
     * state, with the footer counting exactly what the DAO returned.
     */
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

    /** Localized display name of a stored category value (unknown values show as stored). */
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
        // Clear the current selection when it leaves the filtered view.
        if (selected.get() != null
                && filtered.stream().noneMatch(e -> e.getId() == selected.get().getId())) {
            selectEquipment(null);
        }
    }

    // ------------------------------------------------------------------
    // Selection + inspector
    // ------------------------------------------------------------------

    /** Selects (or clears) the inspected equipment item and mirrors it into the inspector. */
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
        // The inspector only acts on a selected row: controls enable with a selection and
        // return to their honest disabled state (with the why-tooltip) when it clears.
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

    /**
     * Presentational category → display-model mapping (documented in app-ui-foundation.md §8):
     * CARDIO → treadmill, STRENGTH → squat rack, FREE WEIGHTS → dumbbells, RECOVERY →
     * kettlebells; anything else renders the workout bench.
     */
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

    /** Applies a condition change to the selected equipment through the DAO. */
    public void applyCondition(EquipmentCondition condition) {
        Equipment item = selected.get();
        EquipmentCondition previous = item == null ? null : item.getCondition();
        applyInspectorChange(I18n.tr("equipment.noun.condition"),
                row -> row.setCondition(condition),
                row -> row.setCondition(previous));
    }

    /** Applies a status change to the selected equipment through the DAO. */
    public void applyStatus(EquipmentStatus status) {
        Equipment item = selected.get();
        EquipmentStatus previous = item == null ? null : item.getStatus();
        applyInspectorChange(I18n.tr("equipment.noun.status"),
                row -> row.setStatus(status),
                row -> row.setStatus(previous));
    }


    /**
     * With nothing selected the inspector card shows one line that says so, instead of the
     * whole control set greyed out under a header that reads like a live state panel. The
     * controls return with a selection, the way the payment register's form does.
     */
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

    /**
     * Applies one inspector change to the selected row. {@code revert} puts the row back the way
     * it was when the write is refused: the row is the object the ledger table draws, so a value
     * that never reached the database must not stay on screen as if it had.
     */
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
                    // Read the row back: what the ledger shows is what the database holds, not the
                    // object this screen hoped it wrote.
                    Equipment stored = dao.findById(item.getId());
                    return stored == null ? item : stored;
                },
                updated -> {
                    overlay.showStatus(I18n.tr("equipment.status.updated", updated.getName(), what));
                    // The table draws from its item list, so the written row has to land in the
                    // list: mutating an item in place left the old status on the row until a
                    // reload, which is the stale ledger the status edit was reported for.
                    replaceLedgerRow(updated);
                },
                error -> {
                    // Surface the DAO's verdict verbatim, then put the row back: it used to be
                    // re-selected still carrying the refused value, so a rejected write looked
                    // applied in the table, the chips and the 3D twin.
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

    /**
     * Puts the row the database now holds in place of the one on screen, keeping the selection
     * on the same asset (the inspector chips and the 3D twin follow it). The list change is what
     * makes {@link M3DataTable} rebuild the row, so this is the refresh the ledger was missing.
     */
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

    // ------------------------------------------------------------------
    // Capture hooks (ScreenShooter)
    // ------------------------------------------------------------------

    /** The asset the status capture edits, and the status its row drew before the press. */
    private int captureStatusAssetId;
    private EquipmentStatus captureStatusBefore;

    /**
     * Capture hook: selects the seeded asset and presses the real status control, so the still
     * shows the path the receptionist uses rather than a state set behind its back. The target is
     * always a status the row does not draw yet: a press that changes nothing would photograph a
     * row that proves nothing about the refresh.
     *
     * @param equipmentId the asset to edit (1 is the seeded treadmill, AVAILABLE)
     */
    public void applyStatusForCapture(int equipmentId) {
        new AnimationTimer() {
            @Override
            public void handle(long now) {
                Equipment item = loaded.stream().filter(e -> e.getId() == equipmentId)
                        .findFirst().orElse(null);
                if (item == null) {
                    return; // the ledger is still loading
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

    /**
     * True once the ledger's drawn row for the captured asset shows a status the press changed,
     * read off the row the table actually draws rather than off the data behind it.
     */
    public boolean ledgerShowsCaptureChange() {
        EquipmentStatus drawn = drawnStatus(captureStatusAssetId);
        return drawn != null && captureStatusBefore != null && drawn != captureStatusBefore;
    }

    /** The status the ledger's drawn row shows for one asset, or null when no row draws it. */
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

    // ------------------------------------------------------------------
    // Actions
    // ------------------------------------------------------------------

    /** Opens the Add Equipment dialog backed by {@link EquipmentDao#insert}. */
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
                    error -> overlay.showStatus(
                            I18n.tr("equipment.status.addFailed", error.getMessage())));
        });
        cancel.setOnAction(e -> dialog.hide());
        overlay.showDialog(dialog);
    }

    /**
     * Rule 13 reading: "Log Today's Maintenance" is one atomic DAO update — the status becomes
     * IN_MAINTENANCE and lastMaintenance becomes today together, never as two hand edits.
     */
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
                    // The row this update is built on is read inside the task, so the ledger's
                    // own object keeps the values the database still holds until the write is
                    // accepted. It used to be mutated first, which left a refused maintenance
                    // log reading IN_MAINTENANCE in the table with no date written.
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

    /**
     * Two-step delete (UiKit confirm contract). The Equipment model has no soft-delete state and
     * the DAO exposes a real hard delete, so the confirm dialog says exactly that; rule 4's
     * "refuses while references exist" is the DAO/schema's to answer, and a failure surfaces
     * verbatim in a status message.
     */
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

    /**
     * Writes the real ledger CSV under {@code build/exports/} and announces the absolute path.
     */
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

    /** CSV cell escaping: quotes wrap cells; embedded quotes double up. */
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

    /** Lets the floor map's "Full Asset Page" handoff preselect an equipment item. */
    public void selectEquipmentById(int id) {
        Equipment match = loaded.stream()
                .filter(item -> item.getId() == id)
                .findFirst().orElse(null);
        selectEquipment(match);
    }
}
