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
import com.gym.ui.Dialogs;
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

public class SettingsController implements ScreenController {

    @FXML private StackPane viewRoot;
    @FXML private javafx.scene.control.ScrollPane pageScroll;
    @FXML private ToggleGroup themeGroup;
    @FXML private M3RadioButton rbThemeLight;
    @FXML private M3RadioButton rbThemeDark;
    @FXML private Label lblThemeState;
    @FXML private FlowPane quickThemesPane;
    @FXML private VBox seedPickerHost;
    @FXML private Label lblPaletteState;
    @FXML private M3TextField txtSettingsSearch;
    @FXML private VBox appearanceCard;
    @FXML private VBox paletteCard;
    @FXML private VBox businessCard;
    @FXML private VBox referenceCard;
    @FXML private VBox businessRowsHost;
    private M3Overlay feedback;
    private final List<Searchable> searchable = new ArrayList<>();
    private final Map<String, M3TextField> rowFields = new LinkedHashMap<>();
    private final Map<String, M3Button> rowSaves = new LinkedHashMap<>();

    private record Searchable(Node node, String text) {
    }

    private final Parent root;
    private boolean syncing;
    private final Map<String, M3Chip> quickThemes = new LinkedHashMap<>();
    private SeedColorPicker picker;

    public SettingsController() {
        root = FxmlSupport.load(this, "settings");
        wireView();
    }

    @Override
    public Parent getRoot() {
        return root;
    }

    private void wireView() {
        rbThemeLight.setUserData(AppTheme.LIGHT);
        rbThemeDark.setUserData(AppTheme.DARK);
        themeGroup.selectedToggleProperty().addListener((obs, old, selected) -> onThemePicked(selected));

        buildQuickThemes();
        buildSeedPicker();

        ThemeManager.currentThemeProperty().addListener((obs, old, now) -> {
            renderState(now);
            if (picker != null) {
                picker.refresh();
            }
        });
        ThemeManager.currentPaletteProperty().addListener((obs, old, now) -> renderPalette(now));

        renderState(ThemeManager.current());
        renderPalette(ThemeManager.palette());

        feedback = UiKit.installFeedback(viewRoot);
        buildBusinessRows();
        viewRoot.sceneProperty().addListener((obs, oldScene, scene) -> {
            if (scene != null) {
                buildBusinessRows();
            }
        });
        txtSettingsSearch.textProperty().addListener((obs, oldQuery, query) -> applySearch(query));
    }

    private static String nodeIdOf(SettingDefinition definition) {
        return definition.key().replace('.', '-');
    }

    private void onThemePicked(Toggle selected) {
        if (syncing || selected == null) {
            return;
        }
        if (selected.getUserData() instanceof AppTheme theme) {
            ThemeManager.select(theme);
        }
    }

    private void buildQuickThemes() {
        ToggleGroup group = new ToggleGroup();
        for (ThemePalette preset : ThemePalette.presets()) {
            M3Chip chip = M3Chip.filter(preset.displayName());
            chip.setToggleGroup(group);
            chip.withIcon(swatchDot(preset.seed()));
            chip.setOnAction(e -> {
                if (!chip.isSelected()) {
                    chip.setSelected(true);
                }
                ThemeManager.selectPalette(preset);
            });
            quickThemes.put(preset.id(), chip);
            quickThemesPane.getChildren().add(chip);
        }
    }

    private void buildSeedPicker() {
        picker = new SeedColorPicker();
        picker.setOnSeedChanged(seed -> ThemeManager.selectPalette(ThemePalette.custom(seed)));
        seedPickerHost.getChildren().setAll(picker);
    }

    private static Node swatchDot(Color seed) {
        Circle dot = new Circle(7, seed);
        dot.setStroke(com.gym.ui.UiKit.themeRole(io.m3fx.core.theme.ColorRole.OUTLINE));
        dot.setStrokeWidth(1);
        return dot;
    }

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

    private void buildBusinessRows() {
        Data.loadAsync(businessRowsHost,
                this::readStoredValues,
                this::renderBusinessRows,
                error -> {
                    feedback.showError(I18n.tr("settings.error.load"));
                    renderBusinessRows(defaultValues());
                });
    }

    private Map<String, String> readStoredValues() {
        Map<String, String> values = new LinkedHashMap<>();
        for (SettingDefinition definition : SettingsRegistry.definitions()) {
            values.put(definition.key(), SettingsService.get().value(definition.key()));
        }
        return values;
    }

    private static Map<String, String> defaultValues() {
        Map<String, String> values = new LinkedHashMap<>();
        for (SettingDefinition definition : SettingsRegistry.definitions()) {
            values.put(definition.key(), definition.defaultValue());
        }
        return values;
    }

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
        applySearch(txtSettingsSearch.getText());
    }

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
            tag.getStyleClass().add("settings-tag-dangerous");
            tag.setGraphic(M3Icon.symbol("warning"));
            tag.setContentDisplay(javafx.scene.control.ContentDisplay.LEFT);
            tag.setGraphicTextGap(6);
        }
        VBox words = new VBox(4, name, hint, range);
        words.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(words, Priority.ALWAYS);

        M3TextField field = new M3TextField();
        field.setId("field-" + nodeIdOf(definition));
        field.setLabelText(I18n.tr(definition.labelKey()));
        field.setText(value);
        field.setPrefWidth(220);
        M3Button save = M3Button.filled(I18n.tr("settings.action.save"));
        save.setId("save-" + nodeIdOf(definition));
        save.setOnAction(e -> saveSetting(definition, field));

        HBox row = new HBox(16, words, tag, field, save);
        row.setAlignment(Pos.CENTER_LEFT);
        tag.setMaxHeight(Region.USE_PREF_SIZE);
        field.setMaxHeight(Region.USE_PREF_SIZE);
        save.setMaxHeight(Region.USE_PREF_SIZE);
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

    private void saveSetting(SettingDefinition definition, M3TextField field) {
        if (definition.tag() == SettingTag.DANGEROUS) {
            confirmDangerous(definition, field);
            return;
        }
        store(definition, field);
    }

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
        Dialogs.show(feedback, dialog, Dialogs.Dismiss.EXPLICIT);
    }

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
                    return SettingsService.get().value(definition.key());
                },
                stored -> {
                    if (save != null) {
                        save.setDisable(false);
                    }
                    field.setError(false);
                    field.setText(stored);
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

    private static String saveFailureMessage(Exception error) {
        if (error instanceof ValidationException refusal) {
            return I18n.tr(refusal.getMessage());
        }
        return I18n.tr("settings.error.database");
    }

    private void applySearch(String query) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        for (Searchable block : searchable) {
            boolean show = needle.isEmpty()
                    || block.text().toLowerCase(Locale.ROOT).contains(needle);
            block.node().setVisible(show);
            block.node().setManaged(show);
        }
        boolean anyBusinessRow = businessRowsHost.getChildren().stream()
                .anyMatch(child -> child.isVisible());
        businessCard.setVisible(anyBusinessRow);
        businessCard.setManaged(anyBusinessRow);
    }

    M3TextField valueFieldFor(String key) {
        return rowFields.get(key);
    }

    M3Button saveButtonFor(String key) {
        return rowSaves.get(key);
    }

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

    private void renderPalette(ThemePalette palette) {
        ThemePalette shown = palette == null ? ThemePalette.DEFAULT : palette;
        for (Map.Entry<String, M3Chip> entry : quickThemes.entrySet()) {
            entry.getValue().setSelected(entry.getKey().equals(shown.id()));
        }
        if (picker != null) {
            picker.setSeed(shown.seed());
        }
        lblPaletteState.setText(I18n.tr("settings.palette.current", shown.displayName()));
    }
}
