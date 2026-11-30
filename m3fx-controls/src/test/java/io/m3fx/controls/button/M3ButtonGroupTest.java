package io.m3fx.controls.button;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Layout (connected vs standard) and selection ownership of the Expressive button group. */
class M3ButtonGroupTest {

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

    private static void runOnFx(Runnable action) throws Exception {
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
        assertTrue(latch.await(10, TimeUnit.SECONDS), "FX action must finish");
        if (error[0] != null) {
            throw new AssertionError(error[0]);
        }
    }

    private static M3ButtonGroup group() {
        return new M3ButtonGroup(M3Button.text("Day"), M3Button.text("Week"), M3Button.text("Month"));
    }

    @Test
    void connectedLayoutGapsAndRoundsOnlyTheOuterCorners() throws Exception {
        runOnFx(() -> {
            M3ButtonGroup group = group();
            assertTrue(group.isConnected(), "groups are connected by default");
            assertEquals(2.0, group.getSpacing(), 0.001);
            assertTrue(group.getStyleClass().contains("connected"));
            List<M3Button> buttons = group.getButtons();
            assertTrue(buttons.get(0).getStyleClass().contains("first"));
            assertFalse(buttons.get(1).getStyleClass().contains("first"));
            assertTrue(buttons.get(2).getStyleClass().contains("last"));
        });
    }

    @Test
    void standardLayoutUsesFullPillsAndAWiderGap() throws Exception {
        runOnFx(() -> {
            M3ButtonGroup group = group();
            group.setConnected(false);
            assertEquals(8.0, group.getSpacing(), 0.001);
            assertFalse(group.getStyleClass().contains("connected"));
            assertFalse(group.getButtons().get(0).getStyleClass().contains("first"),
                    "a standard group keeps every button's own corners");
        });
    }

    @Test
    void singleSelectionKeepsOneButtonSelected() throws Exception {
        runOnFx(() -> {
            M3ButtonGroup group = group();
            group.setSelectionMode(M3ButtonGroup.SelectionMode.SINGLE);
            group.getButtons().get(1).activate();
            assertEquals(1, group.getSelectedIndex());
            assertTrue(group.getButtons().get(1).isSelected());
            group.getButtons().get(2).activate();
            assertEquals(2, group.getSelectedIndex());
            assertFalse(group.getButtons().get(1).isSelected(),
                    "single selection clears the previous button");
            assertEquals(List.of(group.getButtons().get(2)), group.getSelectedButtons());
        });
    }

    @Test
    void multiSelectionTogglesIndependently() throws Exception {
        runOnFx(() -> {
            M3ButtonGroup group = group();
            group.setSelectionMode(M3ButtonGroup.SelectionMode.MULTI);
            group.getButtons().get(0).activate();
            group.getButtons().get(2).activate();
            assertEquals(2, group.getSelectedButtons().size());
            group.getButtons().get(0).activate();
            assertEquals(List.of(group.getButtons().get(2)), group.getSelectedButtons());
        });
    }

    @Test
    void actionModeNeverMarksAButton() throws Exception {
        runOnFx(() -> {
            M3ButtonGroup group = group();
            group.getButtons().get(0).activate();
            assertEquals(-1, group.getSelectedIndex());
            assertTrue(group.getSelectedButtons().isEmpty());
        });
    }

    @Test
    void programmaticSelectionSelectsTheIndex() throws Exception {
        runOnFx(() -> {
            M3ButtonGroup group = group();
            group.setSelectionMode(M3ButtonGroup.SelectionMode.SINGLE);
            group.setSelectedIndex(2);
            assertEquals(2, group.getSelectedIndex());
            assertTrue(group.getButtons().get(2).isSelected());
            group.setSelectedIndex(-1);
            assertEquals(-1, group.getSelectedIndex());
            assertTrue(group.getSelectedButtons().isEmpty());
        });
    }
}
