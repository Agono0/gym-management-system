package com.gym.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.theme.M3Theme;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The palette catalogue's contract: every quick theme derives every colour role in both modes, the
 * presets are genuinely different colours, and the pick - a quick theme or the user's own seed -
 * comes back after a relaunch.
 *
 * <p>The role check is the one that matters. A palette is only a seed, so the failure mode is not
 * a second stylesheet disagreeing with the first: it is a seed whose derivation leaves a role
 * undefined, which would leave every component naming that role unstyled. The role list is the
 * library's own, and the stylesheet the app ships is checked against it by {@link AppThemeTest}.
 */
class ThemePaletteTest {

    @TempDir
    Path temp;

    static List<ThemePalette> presets() {
        return ThemePalette.presets();
    }

    @ParameterizedTest
    @MethodSource("presets")
    void everyPresetDerivesEveryRoleInBothModes(ThemePalette palette) {
        for (AppTheme mode : AppTheme.values()) {
            String css = mode.resolveWith(palette.seed()).toCss();
            for (ColorRole role : ColorRole.values()) {
                assertTrue(css.contains("  " + role.cssVariable() + ": "),
                        palette.id() + " in " + mode.id() + " defines no " + role.cssVariable()
                                + ", so every component that names it would paint nothing");
            }
        }
    }

    @Test
    void theQuickThemesAreDistinctColours() {
        Set<String> seeds = new LinkedHashSet<>();
        for (ThemePalette palette : ThemePalette.presets()) {
            assertTrue(seeds.add(palette.seedHex()),
                    palette.id() + " repeats another quick theme's seed");
        }
        assertTrue(ThemePalette.presets().size() >= 8,
                "the quick-theme row has to be worth picking from");
        assertEquals(ThemePalette.DEFAULT, ThemePalette.presets().get(0),
                "the default palette is the first quick theme");
    }

    @Test
    void twoQuickThemesResolveDifferentRoles() {
        M3Theme teal = AppTheme.LIGHT.resolveWith(ThemePalette.byId("teal").orElseThrow().seed());
        M3Theme pink = AppTheme.LIGHT.resolveWith(ThemePalette.byId("pink").orElseThrow().seed());
        assertNotEquals(teal.get(ColorRole.PRIMARY), pink.get(ColorRole.PRIMARY));
        assertNotEquals(teal.get(ColorRole.PRIMARY_CONTAINER), pink.get(ColorRole.PRIMARY_CONTAINER),
                "a preset has to change the containers too, not only the accent");
        assertNotEquals(teal.get(ColorRole.SURFACE_VARIANT), pink.get(ColorRole.SURFACE_VARIANT));
    }

    @Test
    void anUnusableStoredChoiceFallsBackToTheDefault() {
        assertEquals(ThemePalette.DEFAULT, ThemePalette.fromStored("no-such-palette", null));
        assertEquals(ThemePalette.DEFAULT, ThemePalette.fromStored(null, null));
        assertEquals(ThemePalette.DEFAULT.seedHex(),
                ThemePalette.fromStored(ThemePalette.CUSTOM_ID, "not-a-colour").seedHex());
        assertTrue(ThemePalette.byId(null).isEmpty());
        assertTrue(ThemePalette.byId("  ").isEmpty());
    }

    @Test
    void aQuickThemeAndACustomSeedBothSurviveARelaunch() {
        ThemePreferences store = new ThemePreferences(temp.resolve("preferences.properties"));

        ThemePalette quick = ThemePalette.byId("teal").orElseThrow();
        assertTrue(store.savePalette(quick));
        assertEquals("teal", new ThemePreferences(store.file()).loadPalette().id());

        ThemePalette custom = ThemePalette.custom(Color.web("#0f6e5c"));
        assertTrue(store.savePalette(custom));
        ThemePalette reloaded = new ThemePreferences(store.file()).loadPalette();
        assertTrue(reloaded.isCustom(), "a custom seed comes back as a custom seed");
        assertEquals(custom.seedHex(), reloaded.seedHex(), "and as the same colour");

        // The base mode lives in the same file and neither save may drop the other.
        assertTrue(store.save(AppTheme.DARK));
        assertEquals(AppTheme.DARK, new ThemePreferences(store.file()).load());
        assertEquals(custom.seedHex(), new ThemePreferences(store.file()).loadPalette().seedHex());
    }
}
