package com.gym.controller;

import com.gym.dao.CustomerDao;
import com.gym.dao.TrainerDao;
import com.gym.dao.WorkoutProgramDao;
import com.gym.model.Customer;
import com.gym.model.Trainer;
import com.gym.model.WorkoutProgram;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.UiKit;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.button.M3SplitButton;
import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.scene3d.M3AnatomyViewer3D;
import io.m3fx.controls.scene3d.M3AnatomyViewer3D.MuscleGroup;
import io.m3fx.controls.textfield.M3TextField;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Controller for Workout Routine Builder screen.
 *
 * <p>Data contract (DECISIONS.md 77/78, task C8): programs are real {@code WorkoutProgramDao}
 * rows — Save inserts the next version for the selected customer (rule 11: the DAO owns the
 * version-uniqueness and trainer checks), History &amp; Versions lists the real version history
 * per customer + program name, Duplicate copies the loaded version as the next draft version,
 * Delete confirms and removes the loaded version, and Reassign moves the loaded program to
 * another customer via {@code WorkoutProgramDao.update}. The exercise library is a labeled UI
 * catalog (not database data); the pipeline stages the exercises the coach picked and persists
 * exactly those into the program record — the screen never invents a set/rep/RPE prescription
 * nobody entered. Every DAO {@code ValidationException} surfaces verbatim in a status message or
 * dialog.
 *
 * <p>Identity never comes from displayed text: both customer selectors carry their
 * {@link Customer} by row index into {@link #customerRoster}, and the catalog filters match a
 * stable catalog id, so switching the app language cannot change which athlete or which
 * exercises the screen acts on. Display labels are translated independently.
 *
 * <p>The node tree is declared in {@code workout.fxml} and loaded by {@link FxmlSupport}:
 * program metadata header, 3-column bento arena, action dock.
 */
public class WorkoutController implements ScreenController {

    /**
     * One stageable exercise: a stable id that never changes with the language, the English
     * name a program record stores, the i18n key of its display label, the filter chip it
     * belongs to and the muscle group it trains.
     */
    private record CatalogItem(String id, String storedName, String labelKey, String filter,
                               MuscleGroup muscle) {
    }

    /** The exercise library catalog (a UI preset list, not database rows). */
    private static final List<CatalogItem> CATALOG = List.of(
            new CatalogItem("squat", "Barbell Back Squat", "workout.library.squat", "squat",
                    MuscleGroup.LEGS),
            new CatalogItem("frontSquat", "Front Squat", "workout.library.frontSquat", "squat",
                    MuscleGroup.LEGS),
            new CatalogItem("splitSquat", "Bulgarian Split Squat", "workout.library.splitSquat",
                    "squat", MuscleGroup.LEGS),
            new CatalogItem("hipThrust", "Hip Thrust", "workout.library.hipThrust", "squat",
                    MuscleGroup.LEGS),
            new CatalogItem("bench", "Bench Press", "workout.library.bench", "press",
                    MuscleGroup.CHEST),
            new CatalogItem("inclineDbPress", "Incline Dumbbell Press",
                    "workout.library.inclineDbPress", "press", MuscleGroup.CHEST),
            new CatalogItem("overheadPress", "Overhead Press", "workout.library.overheadPress",
                    "press", MuscleGroup.SHOULDERS),
            new CatalogItem("tricepsPushdown", "Triceps Pushdown", "workout.library.tricepsPushdown",
                    "press", MuscleGroup.ARMS),
            new CatalogItem("rdl", "Romanian Deadlift", "workout.library.rdl", "pull",
                    MuscleGroup.LEGS),
            new CatalogItem("deadlift", "Conventional Deadlift", "workout.library.deadlift",
                    "pull", MuscleGroup.BACK),
            new CatalogItem("row", "Barbell Row", "workout.library.row", "pull",
                    MuscleGroup.BACK),
            new CatalogItem("cableRow", "Seated Cable Row", "workout.library.cableRow", "pull",
                    MuscleGroup.BACK),
            new CatalogItem("latPulldown", "Lat Pulldown", "workout.library.latPulldown", "pull",
                    MuscleGroup.BACK),
            new CatalogItem("pullUp", "Pull-Up", "workout.library.pullUp", "pull",
                    MuscleGroup.BACK),
            new CatalogItem("farmersWalk", "Farmer's Walk", "workout.library.farmersWalk", "pull",
                    MuscleGroup.CORE),
            new CatalogItem("bicepsCurl", "Biceps Curl", "workout.library.bicepsCurl", "curl",
                    MuscleGroup.ARMS));

    /**
     * A program template: the title it saves under and the catalog exercises it stages. A
     * preset is a starting pipeline, not a different kind of record — its exercises go through
     * the same staging path a coach uses, one card each, so the builder shows exactly what the
     * insert writes and the stored pipeline loads back card for card.
     */
    private record Preset(String name, List<CatalogItem> exercises) {
    }

    private static final Preset PRESET_PPL = preset("PPL Mesocycle",
            "bench", "overheadPress", "row", "latPulldown", "squat", "rdl");

    private static final Preset PRESET_UPPER_LOWER = preset("Upper-Lower Heavy",
            "squat", "bench", "row", "overheadPress");

    /** Resolves a preset's catalog ids once, so a wrong id fails at load instead of staging nothing. */
    private static Preset preset(String name, String... ids) {
        List<CatalogItem> exercises = new ArrayList<>();
        for (String id : ids) {
            CatalogItem item = catalogById(id);
            if (item == null) {
                throw new IllegalStateException("unknown catalog id in preset " + name + ": " + id);
            }
            exercises.add(item);
        }
        return new Preset(name, List.copyOf(exercises));
    }

    // ---- View fields (injected from workout.fxml) ----
    @FXML private StackPane viewRoot;
    @FXML private M3Chip versionBadgeChip;
    @FXML private ComboBox<String> customerSelectorComboBox;
    @FXML private Label trainerSignatureLabel;
    @FXML private M3TextField programNameField;
    @FXML private M3TextField exerciseSearchField;
    @FXML private ListView<String> exerciseCatalogListView;
    @FXML private VBox pipelineContainer;
    @FXML private M3AnatomyViewer3D anatomyViewer3D;
    @FXML private Label totalSetsLabel;
    @FXML private ComboBox<String> reassignCustomerComboBox;
    @FXML private M3SplitButton saveSplitButton;
    @FXML private M3Button btnDelete;
    @FXML private M3Button btnDuplicate;
    @FXML private M3Button btnClear;
    @FXML private M3Button btnReassign;
    @FXML private M3Button btnHistory;
    @FXML private M3Button btnPresetPpl;
    @FXML private M3Button btnPresetUl;
    @FXML private M3Chip chipAll;
    @FXML private M3Chip chipSquat;
    @FXML private M3Chip chipPress;
    @FXML private M3Chip chipPull;
    @FXML private M3Chip chipCurl;

    /** Hosts M3 status messages and dialogs for this screen (attached to the scene root at runtime). */
    private final M3Overlay feedback = new M3Overlay();

    /** Content host around the arena: swaps loading/error/empty states around DAO loads. */
    @FXML private StackPane contentHost;
    /** The arena node, restored after loading/error states. */
    private Node arenaView;

    // ---- Responsive layout (width-class reflow, shared nodes — see applyWorkoutLayout) ----
    /** Desktop arena split: catalog / staging pipeline / telemetry rails side by side. */
    @FXML private SplitPane arenaSplit;
    /** Compact counterpart of the arena: the SAME rails stacked full-width. Starts EMPTY. */
    @FXML private VBox compactRails;
    /** The shared rails, moved between the split and the compact stack. */
    @FXML private VBox catalogRail;
    @FXML private VBox stagingArena;
    @FXML private VBox telemetryRail;
    /** Current window width class driving the arena swap. */
    private WindowSizeClass workoutWidthClass = WindowSizeClass.EXPANDED;
    /** The workout program currently loaded into the builder (source of the version badge). */
    private WorkoutProgram loadedProgram;
    /** The real customer roster for both selectors, refreshed with every snapshot. */
    private final List<Customer> customerRoster = new ArrayList<>();
    /** The catalog rows the list view is showing, index-aligned with its items. */
    private final List<CatalogItem> visibleCatalog = new ArrayList<>();
    /** The filter chip in effect ("all" or a {@link CatalogItem#filter()} id). */
    private String activeFilter = "all";
    /** True while the controller sets a selector itself, so the listener can tell a
     *  programmatic selection from the user switching athlete. */
    private boolean applyingSelection;
    /** Staged pipeline entries: the stored exercise name plus any set/detail text the record
     *  itself carries ({@code [name, sets, detail]}); new entries carry no prescription. */
    private final List<String[]> pipelineItems = new ArrayList<>();

    /**
     * Builds the complete Workout Routine Builder view and initializes all behavior. Loads
     * the FXML (which injects every {@code @FXML} field) before the behavior is wired.
     */
    public WorkoutController() {
        viewRoot = FxmlSupport.load(this, "workout");
        wireView();

        // Width-class listener (library breakpoints, same pattern as the dashboard's
        // applyDashboardLayout): swaps the arena between the desktop split and the compact
        // full-width stack. Deferred with Platform.runLater so the children lists are never
        // mutated re-entrantly mid-layout.
        viewRoot.widthProperty().addListener((obs, oldWidth, width) -> {
            double w = width.doubleValue();
            if (w <= 0) {
                return;
            }
            WindowSizeClass next = WindowSizeClass.forWidth(w);
            if (next == workoutWidthClass) {
                return;
            }
            workoutWidthClass = next;
            Platform.runLater(this::applyWorkoutLayout);
        });

        wireLibraryFiltering();
        installFeedbackLayer(viewRoot);
        loadPrograms();
    }

    /**
     * Wires behavior onto the nodes loaded from {@code workout.fxml}: handlers, the catalog
     * list contents and the compact-rail stack the arena swaps to below expanded width.
     */
    private void wireView() {
        customerSelectorComboBox.valueProperty().addListener((obs, oldValue, value) -> {
            if (applyingSelection) {
                return;
            }
            if (loadedProgram != null && selectedCustomerId() != loadedProgram.getCustomerId()) {
                clearBuilder();
            }
            refreshCreatorLabel();
        });
        btnHistory.setOnAction(e -> onNewVersion());
        chipAll.setOnAction(e -> applyCatalogFilter("all"));
        chipSquat.setOnAction(e -> applyCatalogFilter("squat"));
        chipPress.setOnAction(e -> applyCatalogFilter("press"));
        chipPull.setOnAction(e -> applyCatalogFilter("pull"));
        chipCurl.setOnAction(e -> applyCatalogFilter("curl"));
        exerciseCatalogListView.setCellFactory(list -> new ListCell<>() {
            private final Label text = new Label();

            {
                text.setWrapText(true);
                text.getStyleClass().add("body-medium");
                text.maxWidthProperty().bind(list.widthProperty().subtract(48));
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                text.setText(item);
                setGraphic(text);
            }
        });
        exerciseCatalogListView.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                stageSelectedExercise();
            }
        });
        btnPresetPpl.setOnAction(e -> onTemplate(PRESET_PPL));
        btnPresetUl.setOnAction(e -> onTemplate(PRESET_UPPER_LOWER));
        btnClear.setOnAction(e -> {
            pipelineItems.clear();
            rebuildPipeline();
        });
        btnReassign.setOnAction(e -> onReassign());
        btnDelete.setOnAction(e -> onDelete());
        btnDuplicate.setOnAction(e -> onDuplicate());
        // Building, duplicating, reassigning, deleting and versioning a programme all write one.
        for (javafx.scene.Node control : new javafx.scene.Node[] {saveSplitButton, btnDuplicate,
                btnReassign, btnDelete, btnHistory}) {
            com.gym.ui.PermissionGate.apply(control, com.gym.model.Permission.WORKOUT_WRITE);
        }
        saveSplitButton.setOnAction(e -> onBuild());
        arenaView = arenaSplit;
        applyCatalogFilter("all");
    }

    /**
     * Applies the current width class to the arena by swapping the SAME three rails between
     * the desktop 25/48/27 split and the compact full-width stack (a squeezed rail slivers
     * its captions, so narrow windows stack instead). Idempotent fills, so repeated swaps
     * are safe; a loading, error or empty state in the content host is left alone.
     */
    private void applyWorkoutLayout() {
        if (!isArenaShowing()) {
            return;
        }
        // Compact covers COMPACT and MEDIUM: the desktop 25/48/27 split gives the catalog
        // rail ~165px at 700dp — captions and preset buttons sliver there, so everything
        // below EXPANDED stacks the rails full-width.
        boolean compact = workoutWidthClass != WindowSizeClass.EXPANDED;
        if (compact) {
            if (compactRails.getChildren().isEmpty()) {
                compactRails.getChildren().setAll(catalogRail, stagingArena, telemetryRail);
            }
            contentHost.getChildren().set(0, compactRails);
            return;
        }
        if (arenaSplit.getItems().isEmpty()) {
            arenaSplit.getItems().setAll(catalogRail, stagingArena, telemetryRail);
            arenaSplit.setDividerPositions(0.25, 0.73);
        }
        contentHost.getChildren().set(0, arenaView);
    }

    /** True while the content host shows the builder itself (not a loading/error/empty state). */
    private boolean isArenaShowing() {
        if (contentHost.getChildren().isEmpty()) {
            return false;
        }
        Node first = contentHost.getChildren().get(0);
        return first == arenaView || first == compactRails;
    }

    /** The arena node for the current width class. */
    private Node arenaForWidth() {
        return workoutWidthClass == WindowSizeClass.EXPANDED ? arenaView : compactRails;
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }

    // ---- Customer selectors: identity by roster row, never by display text ----

    /**
     * The customer label shown in the selectors ("FullName (M-0006)"). Display only: nothing
     * reads an id back out of it. The number is pinned to {@link Locale#ROOT} so an ar-EG
     * machine keeps Latin digits, and isolated so the Latin run cannot reorder against the
     * Arabic copy around it.
     */
    private static String customerLabel(Customer customer) {
        return I18n.tr("workout.customer.label", customer.getFullName(),
                isolated(String.format(Locale.ROOT, "%04d", customer.getId())));
    }

    /** A Latin run (an id, a version, a date) isolated for RTL copy; blank stays blank. */
    private static String isolated(String latin) {
        return latin == null || latin.isBlank() ? "" : I18n.isolate(latin);
    }

    /** The athlete picked in the header, or null when nothing is selected. */
    private Customer selectedCustomer() {
        int index = customerSelectorComboBox.getSelectionModel().getSelectedIndex();
        return index >= 0 && index < customerRoster.size() ? customerRoster.get(index) : null;
    }

    /** The athlete picked in the transfer box, or null when nothing is selected. */
    private Customer selectedReassignCustomer() {
        int index = reassignCustomerComboBox.getSelectionModel().getSelectedIndex();
        return index >= 0 && index < customerRoster.size() ? customerRoster.get(index) : null;
    }

    /** The selected customer id from the header combo, or -1. */
    private int selectedCustomerId() {
        Customer customer = selectedCustomer();
        return customer == null ? -1 : customer.getId();
    }

    /** The display label for a customer id, or a fallback when the roster lacks it. */
    private String customerLabelById(int customerId) {
        int row = rosterIndex(customerId);
        return row >= 0
                ? customerLabel(customerRoster.get(row))
                : I18n.tr("workout.customer.fallback", isolated(String.valueOf(customerId)));
    }

    /** The roster row holding a customer id, or -1 when the roster no longer has it. */
    private int rosterIndex(int customerId) {
        for (int i = 0; i < customerRoster.size(); i++) {
            if (customerRoster.get(i).getId() == customerId) {
                return i;
            }
        }
        return -1;
    }

    /** Wires the exercise search + chips to filter the catalog list live. */
    private void wireLibraryFiltering() {
        exerciseSearchField.getInput().textProperty().addListener((obs, oldText, text) ->
                refreshCatalog());
    }

    /**
     * Applies one filter chip and re-lists the catalog. The chip carries a stable catalog id,
     * so the same chip selects the same exercises in every language.
     */
    private void applyCatalogFilter(String filterId) {
        activeFilter = filterId;
        chipAll.setSelected("all".equals(filterId));
        chipSquat.setSelected("squat".equals(filterId));
        chipPress.setSelected("press".equals(filterId));
        chipPull.setSelected("pull".equals(filterId));
        chipCurl.setSelected("curl".equals(filterId));
        refreshCatalog();
    }

    /** Re-lists the catalog for the active chip and the current search text. */
    private void refreshCatalog() {
        String query = exerciseSearchField.getText() == null
                ? "" : exerciseSearchField.getText().trim().toLowerCase(Locale.ROOT);
        visibleCatalog.clear();
        List<String> labels = new ArrayList<>();
        for (CatalogItem item : CATALOG) {
            if (!"all".equals(activeFilter) && !item.filter().equals(activeFilter)) {
                continue;
            }
            String label = I18n.tr(item.labelKey());
            boolean matches = query.isEmpty()
                    || label.toLowerCase(Locale.ROOT).contains(query)
                    || item.storedName().toLowerCase(Locale.ROOT).contains(query);
            if (matches) {
                visibleCatalog.add(item);
                labels.add(label);
            }
        }
        exerciseCatalogListView.getItems().setAll(labels);
    }

    /** Stages the exercise the coach double-clicked in the catalog. */
    private void stageSelectedExercise() {
        int index = exerciseCatalogListView.getSelectionModel().getSelectedIndex();
        if (index >= 0 && index < visibleCatalog.size()) {
            stageExercise(visibleCatalog.get(index));
        }
    }

    /**
     * Stages one catalog exercise under its stored English name, with no prescription: sets,
     * reps and RPE are the coach's call and this screen has no control to enter them, so it
     * records nothing it did not receive.
     */
    private void stageExercise(CatalogItem item) {
        pipelineItems.add(new String[] {item.storedName(), "", ""});
        rebuildPipeline();
    }

    /** The catalog row with a stable id, or null. */
    private static CatalogItem catalogById(String id) {
        for (CatalogItem item : CATALOG) {
            if (item.id().equals(id)) {
                return item;
            }
        }
        return null;
    }

    /** The catalog row a stored program entry refers to, or null for a name we do not know. */
    private static CatalogItem catalogItem(String storedName) {
        for (CatalogItem item : CATALOG) {
            if (item.storedName().equalsIgnoreCase(storedName)) {
                return item;
            }
        }
        return null;
    }

    /** The localized label for a stored exercise name (unknown names stay as stored). */
    private static String displayName(String storedName) {
        CatalogItem item = catalogItem(storedName);
        return item == null ? storedName : I18n.tr(item.labelKey());
    }

    /** Rebuilds the pipeline cards from the staged items and refreshes the staged metric. */
    private void rebuildPipeline() {
        pipelineContainer.getChildren().clear();
        for (String[] item : pipelineItems) {
            Label titleLabel = new Label(displayName(item[0]));
            titleLabel.getStyleClass().add("body-medium");
            titleLabel.setWrapText(true);
            String detail = java.util.stream.Stream.of(item[1], item[2])
                    .filter(part -> part != null && !part.isBlank())
                    .collect(java.util.stream.Collectors.joining(" · "));
            VBox box = new VBox(4, titleLabel);
            if (!detail.isBlank()) {
                Label detailLabel = new Label(detail);
                detailLabel.getStyleClass().add("body-small");
                detailLabel.setWrapText(true);
                box.getChildren().add(detailLabel);
            }
            box.setPadding(new Insets(10));
            M3Card card = new M3Card(CardVariant.OUTLINED);
            card.setContent(box);
            card.setMaxWidth(Double.MAX_VALUE);
            pipelineContainer.getChildren().add(card);
        }
        if (pipelineItems.isEmpty()) {
            Label empty = new Label(I18n.tr("workout.pipeline.empty"));
            empty.getStyleClass().add("body-small");
            empty.setWrapText(true);
            pipelineContainer.getChildren().add(empty);
        }
        totalSetsLabel.setText(I18n.tr("workout.telemetry.stagedValue",
                String.valueOf(pipelineItems.size())));
        refreshAnatomy();
    }

    /**
     * Points the anatomy viewer at the muscle group of the most recently staged exercise, so
     * the panel reflects the routine instead of always showing the viewer's own default.
     */
    private void refreshAnatomy() {
        MuscleGroup group = null;
        for (String[] item : pipelineItems) {
            CatalogItem catalog = catalogItem(item[0]);
            if (catalog != null) {
                group = catalog.muscle();
            }
        }
        if (group != null) {
            anatomyViewer3D.setActiveMuscle(group);
        }
    }

    /** The staged routine serialized into the program record's exercise field. */
    private String stagedExercises() {
        StringBuilder sb = new StringBuilder();
        for (String[] item : pipelineItems) {
            if (sb.length() > 0) {
                sb.append(" ; ");
            }
            String detail = java.util.stream.Stream.of(item[1], item[2])
                    .filter(part -> part != null && !part.isBlank())
                    .collect(java.util.stream.Collectors.joining(", "));
            sb.append(item[0]);
            if (!detail.isBlank()) {
                sb.append(" (").append(detail).append(")");
            }
        }
        return sb.toString();
    }

    /** Parses a program's exercise list back into staged pipeline items. */
    private void stageFromProgram(WorkoutProgram program) {
        pipelineItems.clear();
        String exercises = program.getExercises() == null ? "" : program.getExercises();
        for (String entry : exercises.split(" ; ")) {
            if (entry.isBlank()) {
                continue;
            }
            int open = entry.indexOf(" (");
            if (open > 0 && entry.endsWith(")")) {
                String title = entry.substring(0, open);
                String tail = entry.substring(open + 2, entry.length() - 1);
                int meta = tail.indexOf(", ");
                if (meta > 0) {
                    pipelineItems.add(new String[] {title, tail.substring(0, meta),
                            tail.substring(meta + 2)});
                    continue;
                }
            }
            // An entry with no "(sets, reps)" tail is still a real exercise: keep the title
            // and leave the detail empty, rather than staging a "- · -" placeholder as if it
            // were information.
            pipelineItems.add(new String[] {entry, "", ""});
        }
        rebuildPipeline();
    }

    /**
     * Hosts the shared feedback overlay on the scene root while this screen is visible. Attach
     * and detach are deferred with Platform.runLater so the scene root children list is never
     * mutated re-entrantly during a screen swap.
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
     * Loads the builder context on a background task: the customer roster for both selectors
     * and the latest program version for the first athlete. An empty roster becomes a real
     * empty state (with a retry), and a failed load a retryable error state, instead of a
     * builder that silently has nothing to work on.
     */
    private void loadPrograms() {
        Data.loadAsync(contentHost,
            () -> {
                Data.ensureReady();
                List<Customer> customers = new CustomerDao().findAll();
                WorkoutProgram latest = null;
                if (!customers.isEmpty()) {
                    List<WorkoutProgram> programs =
                            new WorkoutProgramDao().findByCustomerId(customers.get(0).getId());
                    latest = programs.isEmpty() ? null : programs.get(programs.size() - 1);
                }
                return new Object[] {customers, latest};
            },
            read -> {
                @SuppressWarnings("unchecked")
                List<Customer> customers = (List<Customer>) read[0];
                WorkoutProgram latest = (WorkoutProgram) read[1];
                customerRoster.clear();
                customerRoster.addAll(customers);
                if (customers.isEmpty()) {
                    customerSelectorComboBox.setItems(FXCollections.observableArrayList());
                    reassignCustomerComboBox.setItems(FXCollections.observableArrayList());
                    setCreatorLabel(I18n.tr("workout.creator.noAthlete"));
                    contentHost.getChildren().setAll(UiKit.emptyState(
                            I18n.tr("workout.empty.noAthletes"),
                            I18n.tr("ui.state.retry"), this::loadPrograms));
                    return;
                }
                ObservableList<String> labels = FXCollections.observableArrayList();
                for (Customer customer : customers) {
                    labels.add(customerLabel(customer));
                }
                customerSelectorComboBox.setItems(labels);
                reassignCustomerComboBox.setItems(FXCollections.observableArrayList(labels));
                contentHost.getChildren().set(0, arenaForWidth());
                applyingSelection = true;
                try {
                    customerSelectorComboBox.getSelectionModel().select(0);
                } finally {
                    applyingSelection = false;
                }
                if (latest != null) {
                    loadProgramIntoBuilder(latest);
                } else {
                    refreshCreatorLabel();
                }
            },
            error -> contentHost.getChildren().setAll(UiKit.errorState(
                    error.getMessage() == null ? error.toString() : error.getMessage(),
                    this::loadPrograms)));
    }

    /**
     * Loads one real program version into the builder (fields, pipeline, version badge) and
     * points the header at the athlete the record belongs to.
     */
    private void loadProgramIntoBuilder(WorkoutProgram program) {
        loadedProgram = program;
        programNameField.setText(program.getName());
        setBadge(I18n.tr("workout.badge.loaded", String.valueOf(program.getVersion())));
        int row = rosterIndex(program.getCustomerId());
        if (row >= 0) {
            applyingSelection = true;
            try {
                customerSelectorComboBox.getSelectionModel().select(row);
            } finally {
                applyingSelection = false;
            }
        }
        stageFromProgram(program);
        refreshCreatorLabel();
    }

    /** Clears the builder to a fresh draft for the selected athlete. */
    private void clearBuilder() {
        loadedProgram = null;
        programNameField.setText("");
        setBadge(I18n.tr("workout.badge.draft"));
        pipelineItems.clear();
        rebuildPipeline();
    }

    /** Writes the version badge and keeps its accessible name in step with what it says. */
    private void setBadge(String text) {
        versionBadgeChip.setText(text);
        versionBadgeChip.setAccessibleText(text);
    }

    private void setCreatorLabel(String text) {
        trainerSignatureLabel.setText(text);
    }

    /**
     * Shows the coach the selected athlete actually has — the same rule-15 coach a save would
     * record — instead of a coach borrowed from another row of the roster.
     */
    private void refreshCreatorLabel() {
        Customer customer = selectedCustomer();
        if (customer == null) {
            setCreatorLabel(I18n.tr("workout.creator.noAthlete"));
            return;
        }
        if (customer.getTrainerId() == null) {
            setCreatorLabel(I18n.tr("workout.creator.noCoachAssigned"));
            return;
        }
        int customerId = customer.getId();
        int trainerId = customer.getTrainerId();
        Data.submit(
                () -> new TrainerDao().findById(trainerId),
                trainer -> {
                    if (selectedCustomerId() != customerId) {
                        return;
                    }
                    setCreatorLabel(trainer == null
                            ? I18n.tr("workout.creator.unavailable")
                            : trainer.getFullName() + " " + isolated("#" + trainer.getId()));
                },
                error -> {
                    if (selectedCustomerId() == customerId) {
                        setCreatorLabel(I18n.tr("workout.creator.unavailable"));
                    }
                });
    }

    /**
     * The creator coach's id for the selected athlete (rule 15), read from the roster the screen
     * already holds, or a refusal naming what is missing.
     *
     * <p>No DAO here on purpose: this is called from the Save button's handler on the FX thread,
     * where a JDBC read blocks the window. The check that the coach still exists runs inside the
     * save task instead.
     */
    private int resolveCreatorId() throws Exception {
        Customer customer = selectedCustomer();
        if (customer == null) {
            throw new com.gym.exception.ValidationException(
                    I18n.tr("workout.error.selectAthlete"));
        }
        if (customer.getTrainerId() == null) {
            throw new com.gym.exception.ValidationException(
                    I18n.tr("workout.error.noCoach"));
        }
        return customer.getTrainerId();
    }

    /** Guards shared by save/duplicate: a customer, a title and at least one staged exercise. */
    private String[] validateBuilder() throws Exception {
        int customerId = selectedCustomerId();
        if (customerId <= 0) {
            throw new com.gym.exception.ValidationException(
                    I18n.tr("workout.error.selectAthlete"));
        }
        String name = programNameField.getText() == null ? "" : programNameField.getText().trim();
        if (name.isEmpty()) {
            programNameField.setError(true);
            throw new com.gym.exception.ValidationException(
                    I18n.tr("workout.error.noTitle"));
        }
        if (pipelineItems.isEmpty()) {
            throw new com.gym.exception.ValidationException(
                    I18n.tr("workout.error.noExercises"));
        }
        int creatorId = resolveCreatorId();
        return new String[] {String.valueOf(customerId), name, String.valueOf(creatorId)};
    }

    /** The next version number for a customer + program name (rule 11 sequence). */
    /**
     * The next version number for this member's programmes. The counter is per member, not per
     * programme: {@code WorkoutProgramDao.validate} refuses a version that already exists for the
     * customer, so counting only the loaded programme's own versions handed the DAO a number it
     * always rejects once the member has a second programme ("Strength v1" + "Mobility v2" made
     * the next "Strength" v2, and the save failed). The console's version counter already counts
     * the member's programmes; this now matches it and the schema.
     */
    static int nextVersion(int customerId) throws Exception {
        int max = 0;
        for (WorkoutProgram program : new WorkoutProgramDao().findByCustomerId(customerId)) {
            max = Math.max(max, program.getVersion());
        }
        return max + 1;
    }

    /**
     * Save Routine: inserts the staged routine as the next version for the selected athlete
     * through {@code WorkoutProgramDao.insert} (the DAO owns the version-uniqueness check and
     * the creator-trainer validation; rule 11 session pricing is session-level and stays with
     * the schedule screen).
     */
    public void onBuild() {
        try {
            String[] guard = validateBuilder();
            int customerId = Integer.parseInt(guard[0]);
            String name = guard[1];
            int creatorId = Integer.parseInt(guard[2]);
            Data.submit(
                    () -> {
                        // The coach is resolved here, off the FX thread: reading it in the button's
                        // handler put a JDBC round trip in front of the window on every save.
                        if (new TrainerDao().findById(creatorId) == null) {
                            throw new com.gym.exception.ValidationException(
                                    I18n.tr("workout.error.coachGone"));
                        }
                        int version = nextVersion(customerId);
                        WorkoutProgram program = new WorkoutProgram(0, customerId, creatorId,
                                name, stagedExercises(), version, LocalDate.now().toString());
                        return new WorkoutProgramDao().insert(program);
                    },
                    saved -> {
                        loadedProgram = saved;
                        setBadge(I18n.tr("workout.badge.saved", String.valueOf(saved.getVersion())));
                        feedback.showStatus(I18n.tr("workout.status.saved", saved.getName(),
                                String.valueOf(saved.getVersion()),
                                customerLabelById(saved.getCustomerId())));
                    },
                    error -> feedback.showStatus(
                            I18n.tr("workout.status.saveFailed", error.getMessage())));
        } catch (Exception e) {
            feedback.showStatus(e.getMessage());
        }
    }

    /**
     * History &amp; Versions: lists the real versions for the selected athlete and loads the
     * chosen one into the builder.
     */
    public void onNewVersion() {
        int customerId = selectedCustomerId();
        if (customerId <= 0) {
            feedback.showStatus(I18n.tr("workout.status.selectAthleteVersions"));
            return;
        }
        Data.submit(
                () -> new WorkoutProgramDao().findByCustomerId(customerId),
                programs -> {
                    if (programs.isEmpty()) {
                        feedback.showStatus(I18n.tr("workout.status.noPrograms",
                                customerSelectorComboBox.getValue()));
                        return;
                    }
                    M3Menu menu = new M3Menu();
                    for (WorkoutProgram program : programs) {
                        menu.item(I18n.tr("workout.menu.item", program.getName(),
                                        isolated(String.valueOf(program.getVersion())),
                                        isolated(program.getCreatedDate())),
                                () -> loadProgramIntoBuilder(program));
                    }
                    feedback.showStatus(I18n.tr("workout.status.versionsAvailable",
                            String.valueOf(programs.size())));
                    // The menu anchors under the History button's parent card region.
                    menu.showBelow(versionBadgeChip);
                },
                error -> feedback.showStatus(
                        I18n.tr("workout.status.versionsFailed", error.getMessage())));
    }

    /**
     * Duplicate as Next Version: copies the loaded version — its title and its stored exercise
     * list, unchanged — into a new version for the same athlete through
     * {@code WorkoutProgramDao.insert}. The loaded record itself is untouched.
     */
    public void onDuplicate() {
        if (loadedProgram == null) {
            feedback.showStatus(I18n.tr("workout.status.noProgramLoaded"));
            return;
        }
        WorkoutProgram source = loadedProgram;
        Data.submit(
                () -> {
                    int version = nextVersion(source.getCustomerId());
                    WorkoutProgram copy = new WorkoutProgram(0, source.getCustomerId(),
                            source.getCreatorTrainerId(), source.getName(), source.getExercises(),
                            version, LocalDate.now().toString());
                    return new WorkoutProgramDao().insert(copy);
                },
                saved -> {
                    loadProgramIntoBuilder(saved);
                    feedback.showStatus(I18n.tr("workout.status.duplicated",
                            saved.getName(), String.valueOf(saved.getVersion())));
                },
                error -> feedback.showStatus(
                        I18n.tr("workout.status.duplicateFailed", error.getMessage())));
    }

    /**
     * Reassign: moves the LOADED program to another customer through
     * {@code WorkoutProgramDao.update} (the version-uniqueness check excludes the program's
     * own id, so the transfer keeps its version number).
     */
    public void onReassign() {
        if (loadedProgram == null) {
            feedback.showStatus(I18n.tr("workout.status.noProgramLoaded"));
            return;
        }
        Customer target = selectedReassignCustomer();
        if (target == null) {
            feedback.showStatus(I18n.tr("workout.status.selectTarget"));
            return;
        }
        if (target.getId() == loadedProgram.getCustomerId()) {
            feedback.showStatus(I18n.tr("workout.status.alreadyOwner"));
            return;
        }
        int targetId = target.getId();
        int programId = loadedProgram.getId();
        Data.submit(
                () -> {
                    WorkoutProgram current = new WorkoutProgramDao().findById(programId);
                    if (current == null) {
                        throw new com.gym.exception.ValidationException(
                                I18n.tr("workout.error.programGone"));
                    }
                    current.setCustomerId(targetId);
                    new WorkoutProgramDao().update(current);
                    return current;
                },
                transferred -> {
                    feedback.showStatus(I18n.tr("workout.status.reassigned",
                            transferred.getName(),
                            customerLabelById(transferred.getCustomerId())));
                    loadedProgram = transferred;
                    int row = rosterIndex(transferred.getCustomerId());
                    if (row >= 0) {
                        applyingSelection = true;
                        try {
                            customerSelectorComboBox.getSelectionModel().select(row);
                        } finally {
                            applyingSelection = false;
                        }
                    }
                    refreshCreatorLabel();
                },
                error -> feedback.showStatus(
                        I18n.tr("workout.status.reassignFailed", error.getMessage())));
    }

    /**
     * Delete: confirms first, then removes the LOADED version through
     * {@code WorkoutProgramDao.delete} (a scoped delete of that one version row).
     */
    public void onDelete() {
        if (loadedProgram == null) {
            feedback.showStatus(I18n.tr("workout.status.noProgramLoaded"));
            return;
        }
        WorkoutProgram target = loadedProgram;
        M3Button keep = M3Button.text(I18n.tr("workout.dialog.keep"));
        M3Button delete = M3Button.text(I18n.tr("workout.dialog.confirm"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("workout.dialog.title"),
                new Label(I18n.tr("workout.dialog.body", target.getName(),
                        isolated(String.valueOf(target.getVersion())),
                        isolated(target.getCreatedDate()),
                        customerLabelById(target.getCustomerId()))),
                keep, delete);
        dialog.setDefaultAction(delete::activate);
        keep.setOnAction(e -> dialog.hide());
        delete.setOnAction(e -> {
            dialog.hide();
            int programId = target.getId();
            Data.submit(
                    () -> {
                        new WorkoutProgramDao().delete(programId);
                        return programId;
                    },
                    deleted -> {
                        feedback.showStatus(
                                I18n.tr("workout.status.deleted", String.valueOf(deleted)));
                        clearBuilder();
                    },
                    error -> feedback.showStatus(
                            I18n.tr("workout.status.deleteFailed", error.getMessage())));
        });
        feedback.showDialog(dialog);
    }

    /**
     * Template button: stages the preset's exercises as the same per-exercise cards a coach
     * builds by hand, then saves them through the same path as Save Routine, so the DAO still
     * owns the version sequence and the creator check. Nothing is written that the builder is
     * not showing, and the exercise names stay in their stable stored form while the cards show
     * the active language.
     */
    public void onTemplate(Preset preset) {
        if (selectedCustomerId() <= 0) {
            feedback.showStatus(I18n.tr("workout.error.selectAthlete"));
            return;
        }
        pipelineItems.clear();
        for (CatalogItem exercise : preset.exercises()) {
            stageExercise(exercise);
        }
        programNameField.setText(preset.name());
        programNameField.setError(false);
        onBuild();
    }
}
