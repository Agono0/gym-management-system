package com.gym.controller;

import com.gym.exception.ValidationException;
import com.gym.model.Permission;
import com.gym.model.StaffRole;
import com.gym.security.Permissions;
import com.gym.settings.SettingDefinition;
import com.gym.settings.SettingGroup;
import com.gym.settings.SettingTag;
import com.gym.settings.SettingsRegistry;
import com.gym.settings.SettingsService;
import com.gym.ui.AppTheme;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.SessionContext;
import com.gym.ui.SeedColorPicker;
import com.gym.ui.ThemeManager;
import com.gym.ui.ThemePalette;
import com.gym.ui.UiKit;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.controls.selection.M3RadioButton;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/**
 * Settings screen: the app's appearance, chosen here and remembered between runs.
 *
 * <p>A theme is two choices and the screen shows both. The radios pick the base mode
 * ({@link AppTheme}: light or dark), the quick-theme chips pick the colour
 * ({@link ThemePalette}), and the seed picker derives a colour of the user's own. Each choice is
 * one call to {@link ThemeManager}, and every control is re-read from the manager's properties
 * whenever the theme changes from anywhere, so the shell's quick switch in the top bar and this
 * screen can never show different answers: neither of them keeps state of its own.
 *
 * <p>The node tree comes from {@code settings.fxml} through {@link FxmlSupport}. The theme rows
 * are declared there; the quick-theme chips and the picker are built here because their number
 * comes from the catalogue, not from the markup.
 */
public class SettingsController implements ScreenController {

    /** The screen root, painted by the {@code settings-root} rule in {@code theme/app.css}. */
    @FXML private StackPane viewRoot;
    /** The page's scroll pane, which the capture harness scrolls for a second still. */
    @FXML private javafx.scene.control.ScrollPane pageScroll;
    /** The one radio group: a base mode is a single choice, never two at once. */
    @FXML private ToggleGroup themeGroup;
    @FXML private M3RadioButton rbThemeLight;
    @FXML private M3RadioButton rbThemeDark;
    /** Which theme is in force right now, named in the active language. */
    @FXML private Label lblThemeState;
    /** The quick-theme chips, one per palette in the catalogue. */
    @FXML private FlowPane quickThemesPane;
    /** Where the seed picker goes. */
    @FXML private VBox seedPickerHost;
    /** Which colour is in force right now. */
    @FXML private Label lblPaletteState;
    /** The one search box: it filters every row on the page, appearance included. */
    @FXML private M3TextField txtSettingsSearch;
    /** The two appearance cards, so the search can hide them like any other row. */
    @FXML private VBox appearanceCard;
    @FXML private VBox paletteCard;
    /** The stored-settings card and the fixed-rules card. */
    @FXML private VBox businessCard;
    @FXML private VBox referenceCard;
    /** Where one row per stored setting is built. */
    @FXML private VBox businessRowsHost;
    /** The overlay dialogs are shown through, installed on this screen's own root. */
    private M3Overlay feedback;
    /** Every block the search can hide, with the words that should find it. */
    private final List<Searchable> searchable = new ArrayList<>();
    /** Each row's value field, by setting key, so the save path can be driven in a test. */
    private final Map<String, M3TextField> rowFields = new LinkedHashMap<>();
    /** Each row's save button, by setting key; absent for a role that may only read. */
    private final Map<String, M3Button> rowSaves = new LinkedHashMap<>();

    /** One block the search can hide: a row or a whole card, and the words it matches on. */
    private record Searchable(Node node, String text) {
    }

    private final Parent root;
    /** Guards the radio write-back: a selection this screen makes must not look like a click. */
    private boolean syncing;
    /** The quick-theme chips by palette id, so the one in force can be marked. */
    private final Map<String, M3Chip> quickThemes = new LinkedHashMap<>();
    private SeedColorPicker picker;

    /** Loads {@code settings.fxml} and wires both halves of the theme choice. */
    public SettingsController() {
        root = FxmlSupport.load(this, "settings");
        wireView();
    }

    @Override
    public Parent getRoot() {
        return root;
    }

    /** Binds the controls to the theme catalogue and to the theme in force. */
    private void wireView() {
        rbThemeLight.setUserData(AppTheme.LIGHT);
        rbThemeDark.setUserData(AppTheme.DARK);
        themeGroup.selectedToggleProperty().addListener((obs, old, selected) -> onThemePicked(selected));

        buildQuickThemes();
        buildSeedPicker();

        ThemeManager.currentThemeProperty().addListener((obs, old, now) -> {
            renderState(now);
            if (picker != null) {
                // The preview is derived in the mode in force, so a mode change re-derives it.
                picker.refresh();
            }
        });
        ThemeManager.currentPaletteProperty().addListener((obs, old, now) -> renderPalette(now));

        renderState(ThemeManager.current());
        renderPalette(ThemeManager.palette());

        feedback = UiKit.installFeedback(viewRoot);
        buildBusinessRows();
        // Who is signed in decides whether these rows can be edited, and a screen built before the
        // shell recorded the operator would otherwise show every row read-only for an admin. The
        // rows are rebuilt once when the screen joins a scene, which is after sign-in.
        viewRoot.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene != null) {
                // The rows rebuild themselves and re-apply the search once their values arrive.
                buildBusinessRows();
            }
        });
        txtSettingsSearch.textProperty().addListener((obs, oldQuery, query) -> applySearch(query));
    }

    /** A setting's key as a node id: the dots a key is written with are not legal in a CSS id. */
    private static String nodeIdOf(SettingDefinition definition) {
        return definition.key().replace('.', '-');
    }

    /** A click on a base-mode row. */
    private void onThemePicked(Toggle selected) {
        if (syncing || selected == null) {
            return;
        }
        if (selected.getUserData() instanceof AppTheme theme) {
            ThemeManager.select(theme);
        }
    }

    /** One chip per quick theme, each showing the colour it would bring. */
    private void buildQuickThemes() {
        ToggleGroup group = new ToggleGroup();
        for (ThemePalette preset : ThemePalette.presets()) {
            M3Chip chip = M3Chip.filter(preset.displayName());
            chip.setToggleGroup(group);
            chip.withIcon(swatchDot(preset.seed()));
            chip.setOnAction(e -> {
                // Radio semantics: the acted-on chip stays selected even after the group toggles it.
                if (!chip.isSelected()) {
                    chip.setSelected(true);
                }
                ThemeManager.selectPalette(preset);
            });
            quickThemes.put(preset.id(), chip);
            quickThemesPane.getChildren().add(chip);
        }
    }

    /** The seed picker: its seed becomes a custom palette, applied as soon as it settles. */
    private void buildSeedPicker() {
        picker = new SeedColorPicker();
        picker.setOnSeedChanged(seed -> ThemeManager.selectPalette(ThemePalette.custom(seed)));
        seedPickerHost.getChildren().setAll(picker);
    }

    /** A small colour dot for a quick-theme chip. */
    private static Node swatchDot(Color seed) {
        Circle dot = new Circle(7, seed);
        dot.setStroke(com.gym.ui.UiKit.themeRole(io.m3fx.core.theme.ColorRole.OUTLINE));
        dot.setStrokeWidth(1);
        return dot;
    }

    /** Shows the base mode in force: the radio that matches it, and its name in the state line. */
    private void renderState(AppTheme theme) {
        AppTheme shown = theme == null ? AppTheme.DEFAULT : theme;
        syncing = true;
        try {
            if (shown == AppTheme.DARK) {
                rbThemeDark.setSelected(true);
            } else {
                rbThemeLight.setSelected(true);
            }
        } finally {
            syncing = false;
        }
        lblThemeState.setText(I18n.tr("settings.appearance.current", shown.displayName()));
    }

    /**
     * Builds the stored-settings rows from the registry, group by group: the screen shows what the
     * registry holds, so adding a setting is one line there and nothing here.
     *
     * <p>The values are read on a background thread rather than here. {@link SettingsService#value}
     * opens a JDBC connection the first time it is asked in a session, and this method runs on the
     * FX thread when the screen is built and again when it joins a scene, so a locked database
     * froze the window before a single row appeared. {@link Data#loadAsync} owns the thread
     * hand-off; the rows themselves are still built on the FX thread, in its success callback.
     */
    private void buildBusinessRows() {
        Data.loadAsync(businessRowsHost,
                this::readStoredValues,
                this::renderBusinessRows,
                error -> {
                    // SettingsService answers with the defaults when the table cannot be read, so
                    // getting here means the read failed in a way it does not absorb. The rows are
                    // still drawn, from those same defaults, and the toast says so.
                    feedback.showError(I18n.tr("settings.error.load"));
                    renderBusinessRows(defaultValues());
                });
    }

    /** Every stored setting's value in force, read on the background thread that may touch JDBC. */
    private Map<String, String> readStoredValues() {
        Map<String, String> values = new LinkedHashMap<>();
        for (SettingDefinition definition : SettingsRegistry.definitions()) {
            values.put(definition.key(), SettingsService.get().value(definition.key()));
        }
        return values;
    }

    /** The value each setting falls back to when nothing is stored. */
    private static Map<String, String> defaultValues() {
        Map<String, String> values = new LinkedHashMap<>();
        for (SettingDefinition definition : SettingsRegistry.definitions()) {
            values.put(definition.key(), definition.defaultValue());
        }
        return values;
    }

    /** Draws the rows from values already read, then re-applies the search to the new rows. */
    private void renderBusinessRows(Map<String, String> values) {
        businessRowsHost.getChildren().clear();
        searchable.clear();
        rowFields.clear();
        rowSaves.clear();
        SettingGroup currentGroup = null;
        for (SettingDefinition definition : SettingsRegistry.definitions()) {
            if (definition.group() != currentGroup) {
                currentGroup = definition.group();
                Label groupTitle = new Label(I18n.tr(currentGroup.titleKey()));
                groupTitle.getStyleClass().add("title-medium");
                businessRowsHost.getChildren().add(groupTitle);
            }
            String value = values.getOrDefault(definition.key(), definition.defaultValue());
            businessRowsHost.getChildren().add(settingRow(definition, value));
        }
        searchable.add(new Searchable(appearanceCard, cardText(appearanceCard)));
        searchable.add(new Searchable(paletteCard, cardText(paletteCard)));
        searchable.add(new Searchable(referenceCard, cardText(referenceCard)));
        // The rows are new, so whatever is in the search box has to be applied to them again.
        applySearch(txtSettingsSearch.getText());
    }

    /**
     * One row: what the setting is, what it may be, what it is now, and a save for an admin.
     *
     * @param definition the setting this row edits
     * @param value the value in force, already read off the FX thread
     * @return the row's node
     */
    private Node settingRow(SettingDefinition definition, String value) {
        Label name = new Label(I18n.tr(definition.labelKey()));
        name.getStyleClass().add("title-medium");
        Label hint = new Label(I18n.tr(definition.hintKey()));
        hint.setWrapText(true);
        hint.getStyleClass().add("card-subtitle");
        Label range = new Label(I18n.tr(definition.rangeKey()));
        range.setWrapText(true);
        range.getStyleClass().add("label-small");
        Label tag = new Label(I18n.tr(definition.tag().labelKey()));
        tag.getStyleClass().addAll("label-small", "settings-tag");
        if (definition.tag() == SettingTag.DANGEROUS) {
            // The one tag that has to read as a warning rather than a category: it marks the value
            // that can make every amount in the app mean something else. The field beside it stays
            // ordinary on purpose - an admin editing a value should not be looking at a red box.
            tag.getStyleClass().add("settings-tag-dangerous");
            tag.setGraphic(M3Icon.symbol("warning"));
            tag.setContentDisplay(javafx.scene.control.ContentDisplay.LEFT);
            tag.setGraphicTextGap(6);
        }
        VBox words = new VBox(4, name, hint, range);
        words.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(words, Priority.ALWAYS);

        M3TextField field = new M3TextField();
        // Built here rather than in markup, so the row's field carries the setting's key as its
        // id: a capture types into the field the operator types into.
        field.setId("field-" + nodeIdOf(definition));
        field.setLabelText(I18n.tr(definition.labelKey()));
        field.setText(value);
        field.setPrefWidth(220);
        M3Button save = M3Button.filled(I18n.tr("settings.action.save"));
        // Built here rather than in markup, so the row's own Save carries the setting's key as its
        // id: a capture presses the button the operator presses instead of calling the save path.
        save.setId("save-" + nodeIdOf(definition));
        save.setOnAction(e -> saveSetting(definition, field));

        HBox row = new HBox(16, words, tag, field, save);
        row.setAlignment(Pos.CENTER_LEFT);
        // The row is as tall as its longest text, so the controls keep their own height instead of
        // being stretched to fill it.
        tag.setMaxHeight(Region.USE_PREF_SIZE);
        field.setMaxHeight(Region.USE_PREF_SIZE);
        save.setMaxHeight(Region.USE_PREF_SIZE);
        // A manager reads these rows: the value stays visible, the editor and the save do not
        // pretend to work.
        boolean editable = Permissions.allows(Permission.SETTINGS_WRITE);
        if (!editable) {
            field.setDisable(true);
            save.setVisible(false);
            save.setManaged(false);
        }
        rowFields.put(definition.key(), field);
        if (editable) {
            rowSaves.put(definition.key(), save);
        }
        searchable.add(new Searchable(row,
                I18n.tr(definition.labelKey()) + " " + I18n.tr(definition.hintKey()) + " " + definition.key()));
        return row;
    }

    /** Saves a row, asking a dangerous setting's admin to type the word first. */
    private void saveSetting(SettingDefinition definition, M3TextField field) {
        if (definition.tag() == SettingTag.DANGEROUS) {
            confirmDangerous(definition, field);
            return;
        }
        store(definition, field);
    }

    /**
     * The typed confirmation a dangerous setting needs. The word is the setting's own name - the
     * part after the dot, in capitals - so the admin types CURRENCY to relabel every amount the
     * gym has recorded, rather than pressing a button they have pressed a hundred times.
     */
    private void confirmDangerous(SettingDefinition definition, M3TextField field) {
        String word = definition.key()
                .substring(definition.key().indexOf('.') + 1)
                .toUpperCase(Locale.ROOT);
        M3TextField confirmField = new M3TextField();
        confirmField.setLabelText(I18n.tr("settings.confirm.dangerous.field", word));
        M3Button cancel = M3Button.text(I18n.tr("settings.confirm.dangerous.cancel"));
        M3Button accept = M3Button.filled(I18n.tr("settings.confirm.dangerous.action"));
        Label body = new Label(I18n.tr("settings.confirm.dangerous.body", word));
        body.setWrapText(true);
        M3Dialog dialog = M3Dialog.basic(
                I18n.tr("settings.confirm.dangerous.title", I18n.tr(definition.labelKey())),
                new VBox(12, body, confirmField), cancel, accept);
        cancel.setOnAction(e -> dialog.hide());
        accept.setOnAction(e -> {
            String answer = confirmField.getText() == null ? "" : confirmField.getText().trim();
            if (!word.equalsIgnoreCase(answer)) {
                confirmField.setError(true);
                return;
            }
            dialog.hide();
            store(definition, field);
        });
        feedback.showDialog(dialog);
    }

    /**
     * Writes the value off the FX thread and reports what happened, in the language in force.
     *
     * <p>{@link SettingsService#set} is a JDBC write: on the FX thread it froze the whole window
     * for as long as SQLite made it wait - a locked database, a slow disk - and the operator got
     * a hang with no message instead of a save or a refusal. {@link Data#submit} runs the write on
     * a background thread, so the window keeps drawing while the write waits, and both outcomes
     * come back on the FX thread where the row can answer for itself.
     *
     * <p>While the write is in flight the row's button is disabled, so a second press cannot queue
     * a duplicate write and the screen never looks stuck.
     */
    private void store(SettingDefinition definition, M3TextField field) {
        String typed = field.getText();
        StaffRole actor = SessionContext.role();
        M3Button save = rowSaves.get(definition.key());
        if (save != null) {
            save.setDisable(true);
        }
        Data.submit(
                () -> {
                    SettingsService.get().set(definition.key(), typed, actor);
                    // The value the service now holds, read on this thread: the row shows what
                    // was stored rather than what was typed.
                    return SettingsService.get().value(definition.key());
                },
                stored -> {
                    if (save != null) {
                        save.setDisable(false);
                    }
                    field.setError(false);
                    field.setText(stored);
                    // The confirmation goes to the screen's feedback surface, which the shell puts
                    // at the window's bottom edge: a line at the top of this page is above the
                    // viewport once the operator has scrolled down to a row, so a Save looked like
                    // a press that did nothing.
                    feedback.showSuccess(I18n.tr("settings.status.saved",
                            I18n.tr(definition.labelKey()), stored));
                },
                error -> {
                    if (save != null) {
                        save.setDisable(false);
                    }
                    field.setError(true);
                    feedback.showError(saveFailureMessage(error));
                });
    }

    /**
     * What a save that did not happen says: the refusal's own line when the value was rejected,
     * the generic database line when it could not be written. Either way the operator is told,
     * instead of the press appearing to do nothing.
     */
    private static String saveFailureMessage(Exception error) {
        if (error instanceof ValidationException refusal) {
            return I18n.tr(refusal.getMessage());
        }
        return I18n.tr("settings.error.database");
    }

    /** Filters every row and card on the page by one query; an empty query shows everything. */
    private void applySearch(String query) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        for (Searchable block : searchable) {
            boolean show = needle.isEmpty()
                    || block.text().toLowerCase(Locale.ROOT).contains(needle);
            block.node().setVisible(show);
            block.node().setManaged(show);
        }
        // A card whose rows are all hidden goes with them, so a search never leaves an empty card
        // standing over the page.
        boolean anyBusinessRow = businessRowsHost.getChildren().stream()
                .anyMatch(child -> child.isVisible());
        businessCard.setVisible(anyBusinessRow);
        businessCard.setManaged(anyBusinessRow);
    }

    /**
     * The value field of one setting's row, or {@code null} before the rows are built.
     *
     * <p>This is the seam the save-path test drives: it types into the same field an admin types
     * into and activates the same button, so what the test proves is the row's wiring rather than
     * a second path invented for the test.
     *
     * @param key the setting key
     * @return the row's field
     */
    M3TextField valueFieldFor(String key) {
        return rowFields.get(key);
    }

    /**
     * The save button of one setting's row, or {@code null} when this operator may not edit it.
     *
     * @param key the setting key
     * @return the row's save button
     */
    M3Button saveButtonFor(String key) {
        return rowSaves.get(key);
    }

    /** Every label under a card, as one searchable string. */
    private static String cardText(Parent card) {
        StringBuilder words = new StringBuilder();
        collectText(card, words);
        return words.toString();
    }

    private static void collectText(Node node, StringBuilder words) {
        if (node instanceof Label label && label.getText() != null) {
            words.append(label.getText()).append(' ');
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collectText(child, words);
            }
        }
    }

    /** Shows the colour in force: the chip that matches it, the picker's seed, its name. */
    private void renderPalette(ThemePalette palette) {
        ThemePalette shown = palette == null ? ThemePalette.DEFAULT : palette;
        // setSelected fires no action, and the picker ignores a seed it is already showing, so
        // this write-back cannot echo back into ThemeManager.
        for (Map.Entry<String, M3Chip> entry : quickThemes.entrySet()) {
            entry.getValue().setSelected(entry.getKey().equals(shown.id()));
        }
        if (picker != null) {
            picker.setSeed(shown.seed());
        }
        lblPaletteState.setText(I18n.tr("settings.palette.current", shown.displayName()));
    }
}
