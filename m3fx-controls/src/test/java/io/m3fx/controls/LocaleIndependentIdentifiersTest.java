package io.m3fx.controls;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.appbar.TopAppBarVariant;
import io.m3fx.controls.button.ButtonVariant;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.button.M3SplitButton;
import io.m3fx.controls.card.CardVariant;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.carousel.M3Carousel;
import io.m3fx.controls.chip.ChipVariant;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.command.M3CommandPalette;
import io.m3fx.controls.fab.FabSize;
import io.m3fx.controls.fab.M3Fab;
import io.m3fx.controls.iconbutton.IconButtonVariant;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.tabs.M3Tabs;
import io.m3fx.controls.tabs.TabVariant;
import io.m3fx.controls.textfield.M3TextField;
import io.m3fx.controls.textfield.TextFieldVariant;
import io.m3fx.controls.toolbar.M3Toolbar;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Scene;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Style class names and command matching must not depend on the JVM's default locale.
 *
 * <p>Variant style classes are built from enum names ("m3-button-" + FILLED.name().toLowerCase()),
 * and the stylesheet matches those names literally. {@code String.toLowerCase()} without a locale
 * follows the default locale, so under Turkish ("tr") or Azerbaijani ("az") {@code FILLED} becomes
 * {@code fılled} with a dotless i, {@code OUTLINED} becomes {@code outlıned}, and every rule in
 * m3fx.css stops matching: the control keeps its base look and silently loses the variant. The
 * same class of bug hits the command palette, where a query is lowered with the default locale, so
 * "info" no longer matches a command titled "Info" in a Turkish JVM.
 *
 * <p>Arabic ("ar-EG") is included as a second, unrelated default locale: it must keep the same
 * ASCII identifiers, and it is the locale the app ships a bundle for.
 */
class LocaleIndependentIdentifiersTest {

    @BeforeAll
    static void startToolkit() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyRunning) {
            latch.countDown();
        }
        assertTrue(latch.await(10, TimeUnit.SECONDS), "JavaFX toolkit must start");
    }

    /** Runs the body on the FX thread with {@code locale} as the default, and always restores it. */
    private static void withDefaultLocale(Locale locale, Runnable body) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        Throwable[] error = new Throwable[1];
        Platform.runLater(() -> {
            Locale saved = Locale.getDefault();
            try {
                Locale.setDefault(locale);
                body.run();
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                Locale.setDefault(saved);
                latch.countDown();
            }
        });
        assertTrue(latch.await(30, TimeUnit.SECONDS), "FX body must finish");
        if (error[0] != null) {
            throw new AssertionError(error[0]);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"tr-TR", "az-Latn-AZ", "ar-EG"})
    void variantStyleClassesKeepTheirAsciiNames(String tag) throws Exception {
        Locale locale = Locale.forLanguageTag(tag);
        withDefaultLocale(locale, () -> {
            M3Button button = new M3Button("Check in", ButtonVariant.FILLED);
            assertTrue(button.getStyleClass().contains("m3-button-filled"), "FILLED: " + button.getStyleClass());
            button.setVariant(ButtonVariant.OUTLINED);
            assertTrue(button.getStyleClass().contains("m3-button-outlined"), "OUTLINED: " + button.getStyleClass());
            assertFalse(button.getStyleClass().contains("m3-button-filled"), "old class removed");

            M3SplitButton split = new M3SplitButton();
            split.setVariant(ButtonVariant.TONAL);
            assertTrue(split.getStyleClass().contains("m3-split-button-tonal"), "split: " + split.getStyleClass());

            M3Chip chip = new M3Chip("Filter", ChipVariant.FILTER);
            assertTrue(chip.getStyleClass().contains("m3-chip-filter"), "chip: " + chip.getStyleClass());
            chip.setVariant(ChipVariant.INPUT);
            assertTrue(chip.getStyleClass().contains("m3-chip-input"), "chip input: " + chip.getStyleClass());

            M3Card card = new M3Card(CardVariant.ELEVATED);
            assertTrue(card.getStyleClass().contains("m3-card-elevated"), "card: " + card.getStyleClass());

            M3TextField field = new M3TextField();
            field.setVariant(TextFieldVariant.OUTLINED);
            assertTrue(field.getStyleClass().contains("m3-text-field-outlined"), "field: " + field.getStyleClass());

            M3IconButton iconButton = new M3IconButton();
            iconButton.setVariant(IconButtonVariant.TONAL);
            assertTrue(iconButton.getStyleClass().contains("m3-icon-button-tonal"),
                    "icon button: " + iconButton.getStyleClass());

            M3TopAppBar appBar = new M3TopAppBar();
            appBar.setVariant(TopAppBarVariant.CENTER_ALIGNED);
            assertTrue(appBar.getStyleClass().contains("m3-top-app-bar-center-aligned"),
                    "app bar: " + appBar.getStyleClass());

            M3Tabs tabs = new M3Tabs(TabVariant.SECONDARY);
            assertTrue(tabs.getStyleClass().contains("m3-tabs-secondary"), "tabs: " + tabs.getStyleClass());

            M3Toolbar toolbar = new M3Toolbar();
            assertTrue(toolbar.getStyleClass().contains("m3-toolbar-floating"), "toolbar: " + toolbar.getStyleClass());
            assertTrue(toolbar.getStyleClass().contains("m3-toolbar-standard"), "toolbar style: " + toolbar.getStyleClass());
            assertTrue(toolbar.getStyleClass().contains("m3-toolbar-horizontal"),
                    "toolbar orientation: " + toolbar.getStyleClass());
            toolbar.setOrientation(Orientation.VERTICAL);
            assertTrue(toolbar.getStyleClass().contains("m3-toolbar-vertical"),
                    "toolbar vertical: " + toolbar.getStyleClass());

            M3Carousel carousel = new M3Carousel(M3Carousel.CarouselLayout.MULTI_BROWSE);
            assertTrue(carousel.getStyleClass().contains("m3-carousel-multi-browse"),
                    "carousel layout: " + carousel.getStyleClass());
            // The underscore slug was published first and stays as an alias for existing apps.
            assertTrue(carousel.getStyleClass().contains("m3-carousel-multi_browse"),
                    "carousel layout alias: " + carousel.getStyleClass());
            carousel.setLayoutMode(M3Carousel.CarouselLayout.HERO);
            assertTrue(carousel.getStyleClass().contains("m3-carousel-hero"),
                    "carousel hero: " + carousel.getStyleClass());
            assertFalse(carousel.getStyleClass().contains("m3-carousel-multi_browse"),
                    "carousel alias dropped: " + carousel.getStyleClass());

            M3Fab fab = new M3Fab();
            fab.setSize(FabSize.LARGE);
            assertTrue(fab.getStyleClass().contains("m3-fab-large"), "fab: " + fab.getStyleClass());

            List<Node> all = List.of(
                    button, split, chip, card, field, iconButton, appBar, tabs, toolbar, fab, carousel);
            List<String> nonAscii = new ArrayList<>();
            for (Node node : all) {
                for (String styleClass : node.getStyleClass()) {
                    if (styleClass.chars().anyMatch(c -> c > 0x7F)) {
                        nonAscii.add(styleClass);
                    }
                }
            }
            assertEquals(List.of(), nonAscii, "style classes must stay ASCII");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"tr-TR", "az-Latn-AZ", "ar-EG"})
    void commandPaletteSearchMatchesRegardlessOfLocale(String tag) throws Exception {
        Locale locale = Locale.forLanguageTag(tag);
        withDefaultLocale(locale, () -> {
            M3CommandPalette palette = new M3CommandPalette();
            palette.registerAction("Navigation", "Info", "Show the panel", "info", () -> { });
            palette.registerAction("Navigation", "Members", "Open the member list", "group", () -> { });
            // Skins must exist for the results to be reachable through the scene graph.
            new Scene(palette, 800, 600);
            palette.applyCss();
            palette.layout();

            palette.getSearchField().setText("info");
            assertEquals(1, palette.lookupAll(".m3-command-palette-row").size(),
                    "searching \"info\" matches the command titled \"Info\" in locale " + locale);
            palette.getSearchField().setText("zzz");
            assertEquals(0, palette.lookupAll(".m3-command-palette-row").size(),
                    "a query that matches nothing renders no rows");
        });
    }
}
