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
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.layout.WindowSizeClass;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.scene3d.M3AnatomyViewer3D;
import io.m3fx.controls.textfield.M3TextField;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Controller for Workout Routine Builder screen.
 *
 * <p>Data contract (DECISIONS.md 77/78, task C8): programs are real {@code WorkoutProgramDao}
 * rows — Save inserts the next version for the selected customer (rule 11: the DAO owns the
 * version-uniqueness and trainer checks), History & Versions lists the real version history
 * per customer + program name, Duplicate saves the staged routine as a new draft version,
 * Delete confirms and removes the loaded version, and Reassign moves the loaded program to
 * another customer via {@code WorkoutProgramDao.update}. The exercise library is a labeled UI
 * catalog (not database data); the pipeline stages are the builder's working set and persist
 * into the program record's exercise list. Every DAO {@code ValidationException} surfaces
 * verbatim in a snackbar or dialog.
 *
 * <p>The node tree is declared in {@code workout.fxml} and loaded by {@link FxmlSupport}: program metadata header, 3-column bento arena, action dock.
 */
public class WorkoutController implements ScreenController {

    /** The exercise library catalog (a UI preset list, not database rows). */
    private static final String[] EXERCISE_LIBRARY = {
        "Barbell Back Squat", "Front Squat", "Romanian Deadlift", "Conventional Deadlift",
        "Bench Press", "Incline Dumbbell Press", "Overhead Press", "Pull-Up",
        "Barbell Row", "Seated Cable Row", "Lat Pulldown", "Biceps Curl",
        "Triceps Pushdown", "Bulgarian Split Squat", "Hip Thrust", "Farmer's Walk"};

    /** The i18n key suffix of one catalog exercise (the array keeps the stable English names). */
    private static String exerciseKey(String exercise) {
        return switch (exercise) {
            case "Barbell Back Squat" -> "squat";
            case "Front Squat" -> "frontSquat";
            case "Romanian Deadlift" -> "rdl";
            case "Conventional Deadlift" -> "deadlift";
            case "Bench Press" -> "bench";
            case "Incline Dumbbell Press" -> "inclineDbPress";
            case "Overhead Press" -> "overheadPress";
            case "Pull-Up" -> "pullUp";
            case "Barbell Row" -> "row";
            case "Seated Cable Row" -> "cableRow";
            case "Lat Pulldown" -> "latPulldown";
            case "Biceps Curl" -> "bicepsCurl";
            case "Triceps Pushdown" -> "tricepsPushdown";
            case "Bulgarian Split Squat" -> "splitSquat";
            case "Hip Thrust" -> "hipThrust";
            default -> "farmersWalk";
        };
    }

    /** The catalog list as localized display labels (re-read so locale switches apply). */
    private static List<String> libraryItems() {
        List<String> items = new ArrayList<>();
        for (String exercise : EXERCISE_LIBRARY) {
            items.add(I18n.tr("workout.library." + exerciseKey(exercise)));
        }
        return items;
    }

    /** Program template presets for the template buttons (real inserts, honest copy). */
    private record Preset(String label, String name, String exercises) {
    }

    private static final Preset[] PRESETS = {
        new Preset("Push / Pull / Legs (6-Day Split)", "PPL Mesocycle",
            "Bench Press 4x8 · Overhead Press 4x8 · Barbell Row 4x8 · Lat Pulldown 4x10 · "
                + "Back Squat 4x8 · Romanian Deadlift 3x10"),
        new Preset("Upper / Lower Heavy (4-Day)", "Upper-Lower Heavy",
            "Back Squat 5x5 · Bench Press 5x5 · Barbell Row 5x5 · Overhead Press 3x8"),
    };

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
    @FXML private Label totalTonnageLabel;
    @FXML private Label totalSetsLabel;
    @FXML private Label averageRpeLabel;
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

    /** Hosts M3 snackbars and dialogs for this screen (attached to the scene root at runtime). */
    private final M3Overlay feedback = new M3Overlay();

    /** Content host around the arena: swaps loading/error states around DAO loads. */
    @FXML private StackPane contentHost;
    /** The arena node, restored after loading/error states. */
    private Node arenaView;

    // ---- Responsive layout (width-class reflow, shared nodes — see applyWorkoutLayout) ----
    /** Desktop arena split: catalog / staging pipeline / telemetry rails side by side. */
    @FXML private SplitPane arenaSplit;
    /** Compact counterpart of the arena: the SAME rails stacked full-width. Starts EMPTY. */
    private VBox compactRails;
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
    /** Staged pipeline entries (title + prescription) — persists into the program record. */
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
            javafx.application.Platform.runLater(this::applyWorkoutLayout);
        });

        wireLibraryFiltering();
        installFeedbackLayer(viewRoot);
        loadPrograms();

    // fx:id parity: every node the markup used to tag with fx:id keeps its JavaFX id, so
    // CSS #id selectors, Node.lookup("#..."), the cross-screen rail navigation
    // (findById("navCustomers") and friends) and the interaction tests keep working unchanged.
    }

    /**
     * Wires behavior onto the nodes loaded from {@code workout.fxml}: handlers, the catalog
     * list contents and the compact-rail stack the arena swaps to below expanded width.
     */
    private void wireView() {
        customerSelectorComboBox.valueProperty().addListener((obs, o, v) -> {
            if (loadedProgram != null && customerKey(v) != loadedProgram.getCustomerId()) {
                clearBuilder();
            }
        });
        btnHistory.setOnAction(e -> onNewVersion());
        chipAll.setOnAction(e -> applyCatalogFilter("All"));
        chipSquat.setOnAction(e -> applyCatalogFilter("Squat"));
        chipPress.setOnAction(e -> applyCatalogFilter("Press"));
        chipPull.setOnAction(e -> applyCatalogFilter("Pull"));
        chipCurl.setOnAction(e -> applyCatalogFilter("Curl"));
        exerciseCatalogListView.getItems().setAll(libraryItems());
        exerciseCatalogListView.setOnMouseClicked(e -> {
            String selected = exerciseCatalogListView.getSelectionModel().getSelectedItem();
            if (selected != null && e.getClickCount() == 2) {
                stageExercise(selected);
            }
        });
        btnPresetPpl.setOnAction(e -> onTemplate(PRESETS[0]));
        btnPresetUl.setOnAction(e -> onTemplate(PRESETS[1]));
        btnClear.setOnAction(e -> {
            pipelineItems.clear();
            rebuildPipeline();
        });
        btnReassign.setOnAction(e -> onReassign());
        btnDelete.setOnAction(e -> onDelete());
        btnDuplicate.setOnAction(e -> onNewVersion());
        saveSplitButton.setOnAction(e -> onBuild());
        arenaView = arenaSplit;
        compactRails = new VBox(16);
    }

    /**
     * Applies the current width class to the arena by swapping the SAME three rails between
     * the desktop 25/48/27 split and the compact full-width stack (a squeezed rail slivers
     * its captions, so narrow windows stack instead). Idempotent fills, so repeated swaps
     * are safe.
     */
    private void applyWorkoutLayout() {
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
        contentHost.getChildren().set(0, arenaSplit);
    }

    /** One label/value telemetry row; returns the value label so the field keeps a handle. */
    private static Label metricRow(VBox container, String labelText, String valueText, String valueStyle) {
        HBox row = new HBox();
        row.setAlignment(Pos.CENTER_LEFT);
        Label label = new Label(labelText);
        label.getStyleClass().add("metric-label");
        Label value = new Label(valueText);
        value.getStyleClass().add(valueStyle);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        row.getChildren().addAll(label, spacer, value);
        container.getChildren().add(row);
        return value;
    }

    /** Small label with one style class. */
    private static Label styledLabel(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }

    /** The customer key used in the selector combos ("FullName (M-0006)"). */
    private static String customerLabel(Customer customer) {
        return I18n.tr("workout.customer.label", customer.getFullName(),
                String.format("%04d", customer.getId()));
    }

    /** Parses the customer id back out of a combo label ("FullName (M-0006)" -> 6). */
    private static int customerKey(String label) {
        if (label == null) {
            return -1;
        }
        int open = label.lastIndexOf("(M-");
        int close = label.lastIndexOf(')');
        if (open < 0 || close <= open) {
            return -1;
        }
        try {
            return Integer.parseInt(label.substring(open + 3, close));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Wires the exercise search + chips to filter the catalog list live. */
    private void wireLibraryFiltering() {
        exerciseSearchField.getInput().textProperty().addListener((obs, o, v) ->
                applyCatalogFilter(v));
    }

    /** Filters the catalog list by the search text (the chips set it). */
    private void applyCatalogFilter(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(java.util.Locale.ROOT);
        List<String> visible = new ArrayList<>();
        for (String exercise : libraryItems()) {
            if (q.isEmpty() || exercise.toLowerCase(java.util.Locale.ROOT).contains(q)) {
                visible.add(exercise);
            }
        }
        exerciseCatalogListView.getItems().setAll(visible);
    }

    /** Stages one catalog exercise in the pipeline (title + prescription template). */
    private void stageExercise(String exercise) {
        pipelineItems.add(new String[] {exercise, "3 x 10", "RPE 7 · rest 120s"});
        rebuildPipeline();
    }

    /** Rebuilds the pipeline cards from the staged items and refreshes the count metric. */
    private void rebuildPipeline() {
        pipelineContainer.getChildren().clear();
        for (String[] item : pipelineItems) {
            Label titleLabel = new Label(item[0]);
            titleLabel.getStyleClass().add("body-medium");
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
            pipelineContainer.getChildren().add(empty);
        }
        totalSetsLabel.setText(I18n.tr("workout.telemetry.stagedValue", pipelineItems.size()));
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    /** The staged routine serialized into the program record's exercise field. */
    private String stagedExercises() {
        StringBuilder sb = new StringBuilder();
        for (String[] item : pipelineItems) {
            if (sb.length() > 0) {
                sb.append(" ; ");
            }
            sb.append(item[0]).append(" (").append(item[1]).append(", ").append(item[2]).append(")");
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
    private void installFeedbackLayer(Node anchor) {
        anchor.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene != null && scene.getRoot() instanceof Pane root
                    && !root.getChildren().contains(feedback)) {
                root.getChildren().add(feedback);
            }
            if (oldScene != null && oldScene.getRoot() instanceof Pane oldRoot) {
                Platform.runLater(() -> oldRoot.getChildren().remove(feedback));
            }
        });
    }

    /**
     * Loads the builder context on a background task: the customer roster for both selectors,
     * the creator coach label (the selected athlete's rule-15 coach — the program record
     * stores its creator) and the latest program version for that customer.
     */
    private void loadPrograms() {
        Data.loadAsync(contentHost,
            () -> {
                Data.ensureReady();
                List<Customer> customers = new CustomerDao().findAll();
                Trainer creator = null;
                if (!customers.isEmpty()) {
                    Customer first = customers.get(0);
                    if (first.getTrainerId() != null) {
                        creator = new TrainerDao().findById(first.getTrainerId());
                    }
                }
                WorkoutProgram latest = null;
                if (!customers.isEmpty()) {
                    Customer first = customers.get(0);
                    List<WorkoutProgram> programs =
                            new WorkoutProgramDao().findByCustomerId(first.getId());
                    latest = programs.isEmpty() ? null : programs.get(programs.size() - 1);
                }
                return new Object[] {customers, creator, latest};
            },
            read -> {
                contentHost.getChildren().set(0, workoutWidthClass
                        != WindowSizeClass.EXPANDED ? compactRails : arenaView);
                @SuppressWarnings("unchecked")
                List<Customer> customers = (List<Customer>) read[0];
                customerRoster.clear();
                customerRoster.addAll(customers);
                ObservableList<String> labels = FXCollections.observableArrayList();
                for (Customer customer : customers) {
                    labels.add(customerLabel(customer));
                }
                customerSelectorComboBox.setItems(labels);
                reassignCustomerComboBox.setItems(FXCollections.observableArrayList(labels));
                Trainer creator = (Trainer) read[1];
                trainerSignatureLabel.setText(creator == null
                        ? I18n.tr("workout.creator.none")
                        : creator.getFullName() + " (#" + creator.getId() + ")");
                WorkoutProgram latest = (WorkoutProgram) read[2];
                if (latest != null) {
                    loadProgramIntoBuilder(latest);
                }
            },
            error -> contentHost.getChildren().setAll(UiKit.errorState(
                    error.getMessage() == null ? error.toString() : error.getMessage(),
                    this::loadPrograms)));
    }

    /** Loads one real program version into the builder (fields, pipeline, version badge). */
    private void loadProgramIntoBuilder(WorkoutProgram program) {
        loadedProgram = program;
        programNameField.setText(program.getName());
        versionBadgeChip.setText(I18n.tr("workout.badge.loaded", program.getVersion()));
        customerSelectorComboBox.setValue(customerLabelById(program.getCustomerId()));
        stageFromProgram(program);
    }

    /** Clears the builder to a fresh draft for the selected athlete. */
    private void clearBuilder() {
        loadedProgram = null;
        programNameField.setText("");
        versionBadgeChip.setText(I18n.tr("workout.badge.draft"));
        pipelineItems.clear();
        rebuildPipeline();
    }

    /** The customer label for an id, or a fallback when the roster lacks it. */
    private String customerLabelById(int customerId) {
        for (Customer customer : customerRoster) {
            if (customer.getId() == customerId) {
                return customerLabel(customer);
            }
        }
        return I18n.tr("workout.customer.fallback", customerId);
    }

    /** The selected customer id from the header combo, or -1. */
    private int selectedCustomerId() {
        return customerKey(customerSelectorComboBox.getValue());
    }

    /** Resolves the creator coach for the selected athlete (rule 15), or fails loudly. */
    private Trainer resolveCreator() throws Exception {
        int customerId = selectedCustomerId();
        Customer customer = null;
        for (Customer candidate : customerRoster) {
            if (candidate.getId() == customerId) {
                customer = candidate;
            }
        }
        if (customer == null) {
            throw new com.gym.exception.ValidationException(
                    I18n.tr("workout.error.selectAthlete"));
        }
        if (customer.getTrainerId() == null) {
            throw new com.gym.exception.ValidationException(
                    I18n.tr("workout.error.noCoach"));
        }
        Trainer trainer = new TrainerDao().findById(customer.getTrainerId());
        if (trainer == null) {
            throw new com.gym.exception.ValidationException(
                    I18n.tr("workout.error.coachGone"));
        }
        return trainer;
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
        Trainer creator = resolveCreator();
        return new String[] {String.valueOf(customerId), name,
                String.valueOf(creator.getId())};
    }

    /** The next version number for a customer + program name (rule 11 sequence). */
    private static int nextVersion(int customerId, String name) throws Exception {
        int max = 0;
        for (WorkoutProgram program : new WorkoutProgramDao().findByCustomerId(customerId)) {
            if (program.getName().equalsIgnoreCase(name)) {
                max = Math.max(max, program.getVersion());
            }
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
                        int version = nextVersion(customerId, name);
                        WorkoutProgram program = new WorkoutProgram(0, customerId, creatorId,
                                name, stagedExercises(), version, LocalDate.now().toString());
                        return new WorkoutProgramDao().insert(program);
                    },
                    saved -> {
                        loadedProgram = saved;
                        versionBadgeChip.setText(I18n.tr("workout.badge.saved", saved.getVersion()));
                        feedback.showSnackbar(I18n.tr("workout.snackbar.saved", saved.getName(),
                                saved.getVersion(), customerLabelById(saved.getCustomerId())));
                    },
                    error -> feedback.showSnackbar(I18n.tr("workout.snackbar.saveFailed", error.getMessage())));
        } catch (Exception e) {
            feedback.showSnackbar(e.getMessage());
        }
    }

    /**
     * History & Versions: lists the real versions for the selected athlete + title (or all of
     * the athlete's programs when the title is blank) and loads the chosen one into the
     * builder.
     */
    public void onNewVersion() {
        int customerId = selectedCustomerId();
        if (customerId <= 0) {
            feedback.showSnackbar(I18n.tr("workout.snackbar.selectAthleteVersions"));
            return;
        }
        Data.submit(
                () -> new WorkoutProgramDao().findByCustomerId(customerId),
                programs -> {
                    if (programs.isEmpty()) {
                        feedback.showSnackbar(I18n.tr("workout.snackbar.noPrograms",
                                customerSelectorComboBox.getValue()));
                        return;
                    }
                    M3Menu menu = new M3Menu();
                    for (WorkoutProgram program : programs) {
                        menu.item(program.getName() + " · v" + program.getVersion() + " · "
                                        + orEmpty(program.getCreatedDate()),
                                () -> loadProgramIntoBuilder(program));
                    }
                    feedback.showSnackbar(I18n.tr("workout.snackbar.versionsAvailable",
                            programs.size()));
                    // The menu anchors under the History button's parent card region.
                    menu.showBelow(versionBadgeChip);
                },
                error -> feedback.showSnackbar(I18n.tr("workout.snackbar.versionsFailed", error.getMessage())));
    }

    /**
     * Duplicate as next version: saves the staged routine under the loaded program's title as
     * a new version (a real insert; the loaded record itself is untouched).
     */
    public void onNewVersionFromLoaded() {
        onBuild();
    }

    /**
     * Reassign: moves the LOADED program to another customer through
     * {@code WorkoutProgramDao.update} (the version-uniqueness check excludes the program's
     * own id, so the transfer keeps its version number).
     */
    public void onReassign() {
        if (loadedProgram == null) {
            feedback.showSnackbar(I18n.tr("workout.snackbar.noProgramLoaded"));
            return;
        }
        int targetId = customerKey(reassignCustomerComboBox.getValue());
        if (targetId <= 0) {
            feedback.showSnackbar(I18n.tr("workout.snackbar.selectTarget"));
            return;
        }
        if (targetId == loadedProgram.getCustomerId()) {
            feedback.showSnackbar(I18n.tr("workout.snackbar.alreadyOwner"));
            return;
        }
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
                    feedback.showSnackbar(I18n.tr("workout.snackbar.reassigned",
                            transferred.getName(), customerLabelById(transferred.getCustomerId())));
                    loadedProgram = transferred;
                    customerSelectorComboBox
                            .setValue(customerLabelById(transferred.getCustomerId()));
                },
                error -> feedback.showSnackbar(I18n.tr("workout.snackbar.reassignFailed", error.getMessage())));
    }

    /**
     * Delete: confirms first, then removes the LOADED version through
     * {@code WorkoutProgramDao.delete} (a scoped delete of that one version row).
     */
    public void onDelete() {
        if (loadedProgram == null) {
            feedback.showSnackbar(I18n.tr("workout.snackbar.noProgramLoaded"));
            return;
        }
        WorkoutProgram target = loadedProgram;
        M3Button keep = M3Button.text(I18n.tr("workout.dialog.keep"));
        M3Button delete = M3Button.text(I18n.tr("workout.dialog.confirm"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("workout.dialog.title"),
                new Label(I18n.tr("workout.dialog.body", target.getName(), target.getVersion(),
                        orEmpty(target.getCreatedDate()),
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
                        feedback.showSnackbar(I18n.tr("workout.snackbar.deleted", deleted));
                        clearBuilder();
                    },
                    error -> feedback.showSnackbar(I18n.tr("workout.snackbar.deleteFailed", error.getMessage())));
        });
        feedback.showDialog(dialog);
    }

    /**
     * Template button: REALLY inserts the preset program for the selected athlete through
     * {@code WorkoutProgramDao.insert} (honest in-app copy says so; requires a selected
     * athlete with an assigned coach, because the record stores its creator).
     */
    public void onTemplate(Preset preset) {
        try {
            String[] guard = validateBuilder();
            int customerId = Integer.parseInt(guard[0]);
            int creatorId = Integer.parseInt(guard[2]);
            Data.submit(
                    () -> {
                        int version = nextVersion(customerId, preset.name());
                        WorkoutProgram program = new WorkoutProgram(0, customerId, creatorId,
                                preset.name(), preset.exercises(), version,
                                LocalDate.now().toString());
                        return new WorkoutProgramDao().insert(program);
                    },
                    saved -> {
                        feedback.showSnackbar(I18n.tr("workout.snackbar.presetInserted",
                                saved.getName(), saved.getVersion(),
                                customerLabelById(saved.getCustomerId())));
                        loadProgramIntoBuilder(saved);
                    },
                    error -> feedback.showSnackbar(I18n.tr("workout.snackbar.presetFailed",
                            error.getMessage())));
        } catch (Exception e) {
            feedback.showSnackbar(e.getMessage());
        }
    }
}
