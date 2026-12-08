package com.gym.controller;

import com.gym.ui.AppTheme;
import com.gym.ui.I18n;
import com.gym.ui.ThemeManager;
import io.m3fx.controls.selection.M3RadioButton;
import javafx.fxml.FXML;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.StackPane;

/**
 * Settings screen: the app's appearance, chosen here and remembered between runs.
 *
 * <p>The screen owns no theme logic. Each radio button carries an {@link AppTheme} as its user
 * data, so a pick is one call to {@link ThemeManager#select(AppTheme)}, and the radios are
 * re-read from {@link ThemeManager#currentThemeProperty()} whenever the theme changes from
 * anywhere: the shell's quick switch in the top bar is the other control that can change it, and
 * the two can never show different answers because neither of them stores state of its own.
 *
 * <p>The node tree comes from {@code settings.fxml} through {@link FxmlSupport}. The theme rows
 * are declared there, one radio plus the line that says what the theme is for, so the screen
 * opens in Scene Builder and a new {@link AppTheme} is one row to add rather than a builder to
 * write.
 */
public class SettingsController implements ScreenController {

    /** The screen root, painted by the {@code settings-root} rule in {@code theme/app.css}. */
    @FXML private StackPane viewRoot;
    /** The one radio group: a theme is a single choice, never two at once. */
    @FXML private ToggleGroup themeGroup;
    @FXML private M3RadioButton rbThemeLight;
    @FXML private M3RadioButton rbThemeDark;
    /** Which theme is in force right now, named in the active language. */
    @FXML private Label lblThemeState;

    private final Parent root;
    /** Guards the write-back below: a selection this screen makes must not look like a click. */
    private boolean syncing;

    /** Loads {@code settings.fxml} and wires the theme choice. */
    public SettingsController() {
        root = FxmlSupport.load(this, "settings");
        wireView();
    }

    @Override
    public Parent getRoot() {
        return root;
    }

    /** Binds the radios to the theme catalogue and to the theme in force. */
    private void wireView() {
        rbThemeLight.setUserData(AppTheme.LIGHT);
        rbThemeDark.setUserData(AppTheme.DARK);
        themeGroup.selectedToggleProperty().addListener((obs, old, selected) -> onThemePicked(selected));
        ThemeManager.currentThemeProperty().addListener((obs, old, now) -> renderState(now));
        renderState(ThemeManager.current());
    }

    /** A click on a theme row: the only place this screen changes anything. */
    private void onThemePicked(Toggle selected) {
        if (syncing || selected == null) {
            return;
        }
        if (selected.getUserData() instanceof AppTheme theme) {
            ThemeManager.select(theme);
        }
    }

    /** Shows the theme in force: the radio that matches it, and its name in the state line. */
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
}
