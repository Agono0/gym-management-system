package io.m3fx.controls.iconbutton;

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
 * Verifies the icon button's Expressive size, width and shape steps: the container follows the
 * token table, the 48dp touch target is a floor rather than a fixed size, and an
 * {@link M3Icon} graphic is laid out at the step's icon size.
 */
class M3IconButtonSizeTest {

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
    void defaultsAreTheShippedFortyInsideFortyEight() {
        M3IconButton button = M3IconButton.standard(M3Icon.symbol("delete"));
        assertEquals(IconButtonSize.SMALL, button.getSize());
        assertEquals(IconButtonWidth.DEFAULT, button.getIconWidth());
        assertEquals(IconButtonShape.ROUND, button.getIconShape());
        assertEquals(48, button.getPrefWidth(), 0.001, "48dp touch target");
        assertEquals(48, button.getPrefHeight(), 0.001);
        assertTrue(button.getStyleClass().contains("m3-icon-button-size-s"));
        assertTrue(button.getStyleClass().contains("m3-icon-button-width-default"));
        assertTrue(button.getStyleClass().contains("m3-icon-button-shape-round"));
    }

    @Test
    void theContainerGrowsWithTheSizeStep() {
        M3IconButton button = M3IconButton.standard(M3Icon.symbol("delete"));
        button.setSize(IconButtonSize.MEDIUM);
        assertEquals(56, button.getPrefWidth(), 0.001, "default width equals the 56dp height");
        assertEquals(56, button.getPrefHeight(), 0.001);
        assertTrue(button.getStyleClass().contains("m3-icon-button-size-m"));
        assertFalse(button.getStyleClass().contains("m3-icon-button-size-s"));
    }

    @Test
    void theTouchTargetIsAFloorNotAFixedSize() {
        M3IconButton button = M3IconButton.standard(M3Icon.symbol("delete"));
        button.setSize(IconButtonSize.EXTRA_SMALL);
        assertEquals(48, button.getPrefWidth(), 0.001, "a 32dp container still gets a 48dp target");
        assertEquals(48, button.getPrefHeight(), 0.001);
    }

    @Test
    void widthVariantsAddTheirSideSpace() {
        M3IconButton button = M3IconButton.standard(M3Icon.symbol("delete"));
        button.setSize(IconButtonSize.MEDIUM);
        button.setIconWidth(IconButtonWidth.WIDE);
        assertEquals(24 + 2 * 24, button.getPrefWidth(), 0.001, "24dp icon plus two 24dp spaces");
        assertEquals(56, button.getPrefHeight(), 0.001, "the width step never changes the height");

        button.setIconWidth(IconButtonWidth.NARROW);
        assertEquals(24 + 2 * 12, button.getPrefWidth(), 0.001);
        assertTrue(button.getStyleClass().contains("m3-icon-button-width-narrow"));
        assertFalse(button.getStyleClass().contains("m3-icon-button-width-wide"));
    }

    @Test
    void shapeSwitchSwapsTheStyleClass() {
        M3IconButton button = M3IconButton.standard(M3Icon.symbol("delete"));
        button.setIconShape(IconButtonShape.SQUARE);
        assertTrue(button.getStyleClass().contains("m3-icon-button-shape-square"));
        assertFalse(button.getStyleClass().contains("m3-icon-button-shape-round"));
        button.setIconShape(null);
        assertTrue(button.getStyleClass().contains("m3-icon-button-shape-round"));
    }

    @Test
    void iconFollowsTheSizeStep() throws Throwable {
        runOnFx(() -> {
            M3Icon icon = M3Icon.symbol("delete");
            M3IconButton button = M3IconButton.standard(icon);
            StackPane holder = new StackPane(button);
            new Scene(holder);
            button.applyCss();
            assertNotNull(button.getSkin(), "skin built");
            assertEquals(24, icon.getSize(), 0.001, "small step lays the icon out at 24dp");

            button.setSize(IconButtonSize.LARGE);
            assertEquals(32, icon.getSize(), 0.001);
        });
    }
}
