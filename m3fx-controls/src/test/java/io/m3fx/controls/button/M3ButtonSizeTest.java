package io.m3fx.controls.button;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.icon.M3Icon;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Verifies the button's Expressive size and shape steps: the style class follows the step, the
 * geometry follows the token table, and an {@link M3Icon} graphic is laid out at the step's icon
 * size. The defaults are the button this library shipped before the scale, so an existing screen
 * keeps its layout.
 */
class M3ButtonSizeTest {

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Toolkit already initialized
        }
    }

    private static void runOnFx(Runnable action) throws Throwable {
        CountDownLatch latch = new CountDownLatch(1);
        Throwable[] error = new Throwable[1];
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS), "FX task timed out");
        if (error[0] != null) {
            throw error[0];
        }
    }

    @Test
    void defaultsAreTheShippedSmallRoundButton() {
        M3Button button = M3Button.filled("Save");
        assertEquals(ButtonSize.SMALL, button.getSize());
        assertEquals(ButtonShape.ROUND, button.getButtonShape());
        assertTrue(button.getStyleClass().contains("m3-button-size-s"));
        assertTrue(button.getStyleClass().contains("m3-button-shape-round"));
        assertEquals(40, button.getMinHeight(), 0.001);
    }

    @Test
    void sizeSwitchSwapsTheStyleClassAndTheHeight() {
        M3Button button = M3Button.filled("Save");
        button.setSize(ButtonSize.EXTRA_LARGE);
        assertTrue(button.getStyleClass().contains("m3-button-size-xl"));
        assertFalse(button.getStyleClass().contains("m3-button-size-s"),
                "the previous size class is removed, not stacked");
        assertEquals(136, button.getMinHeight(), 0.001);

        button.setSize(ButtonSize.EXTRA_SMALL);
        assertTrue(button.getStyleClass().contains("m3-button-size-xs"));
        assertFalse(button.getStyleClass().contains("m3-button-size-xl"));
        assertEquals(32, button.getMinHeight(), 0.001);
    }

    @Test
    void aNullSizeFallsBackToSmall() {
        M3Button button = M3Button.filled("Save");
        button.setSize(ButtonSize.LARGE);
        button.setSize(null);
        assertEquals(ButtonSize.SMALL, button.getSize());
        assertTrue(button.getStyleClass().contains("m3-button-size-s"));
        assertFalse(button.getStyleClass().contains("m3-button-size-l"));
    }

    @Test
    void shapeSwitchSwapsTheStyleClass() {
        M3Button button = M3Button.filled("Save");
        button.setButtonShape(ButtonShape.SQUARE);
        assertEquals(ButtonShape.SQUARE, button.getButtonShape());
        assertTrue(button.getStyleClass().contains("m3-button-shape-square"));
        assertFalse(button.getStyleClass().contains("m3-button-shape-round"));
        button.setButtonShape(null);
        assertEquals(ButtonShape.ROUND, button.getButtonShape());
        assertTrue(button.getStyleClass().contains("m3-button-shape-round"));
    }

    @Test
    void iconFollowsTheSizeStep() throws Throwable {
        runOnFx(() -> {
            M3Icon icon = M3Icon.symbol("search");
            M3Button button = M3Button.filled("Search").withIcon(icon);
            StackPane holder = new StackPane(button);
            new Scene(holder);
            button.applyCss();
            assertNotNull(button.getSkin(), "skin built");
            assertEquals(20, icon.getSize(), 0.001, "small step lays the icon out at 20dp");

            button.setSize(ButtonSize.EXTRA_LARGE);
            assertEquals(40, icon.getSize(), 0.001, "extra large lays it out at 40dp");

            button.setSize(ButtonSize.LARGE);
            assertEquals(32, icon.getSize(), 0.001);
        });
    }
}
