package com.gym.controller;

import com.gym.ui.AppTheme;
import com.gym.ui.I18n;
import com.gym.ui.SeedColorPicker;
import com.gym.ui.ThemeManager;
import com.gym.ui.ThemePalette;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.selection.M3RadioButton;
import java.util.LinkedHashMap;
import java.util.Map;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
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
