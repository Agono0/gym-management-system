package io.m3fx.controls.data;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.icon.M3Icon;
import io.m3fx.controls.iconbutton.M3IconButton;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The open speed dial is measured in scene coordinates and must sit inside the window, clear of
 * the scrollbar: the fan reaches a full dial radius past the FAB, so a dial anchored to the page
 * edge draws its right-most item and the trigger's rotated corner off the window without this.
 *
 * <p>The numbers come from the nodes, not from the rotation angle: the assertion reads the real
 * rendered bounds of the open dial after the fan settles.
 */
class M3SpeedDialViewportFitTest {

    /** The right inset the dashboard and the members screen use. */
    private static final double SCREEN_INSET = 96;

    @BeforeAll
    static void initFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException e) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS), "JavaFX failed to initialize");
        Platform.setImplicitExit(false);
    }

    private static void fx(Runnable action) throws Throwable {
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
        assertTrue(latch.await(10, TimeUnit.SECONDS), "FX task timed out");
        if (error[0] != null) {
            throw error[0];
        }
    }

    private static void settle(Scene scene) {
        for (int i = 0; i < 6; i++) {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        }
    }

    /** Lets the spring fan and the fit's deferred pass run, then settles the layout again. */
    private static void settleAnimation(Scene scene) throws Throwable {
        for (int i = 0; i < 30; i++) {
            fx(() -> { });
            Thread.sleep(40);
        }
        fx(() -> settle(scene));
    }

    private static double visibleScrollbarWidth(ScrollPane pane) {
        double width = 0;
        for (Node bar : pane.lookupAll(".scroll-bar")) {
            if (bar instanceof ScrollBar sb && sb.isVisible()
                    && sb.getOrientation() == Orientation.VERTICAL) {
                width = Math.max(width, sb.getWidth());
            }
        }
        return width;
    }

    private static StackPane page(double width, double height, double rightInset,
            ScrollPane[] scrollOut, M3SpeedDial[] dialOut) {
        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox tall = new VBox(16);
        tall.setPrefHeight(2400);
        scroll.setContent(tall);

        M3SpeedDial dial = new M3SpeedDial();
        for (String label : new String[] {"one", "two", "three", "four"}) {
            dial.addAction(label, M3Icon.symbol("check"), () -> { });
        }
        StackPane.setAlignment(dial, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(dial, new Insets(0, rightInset, 40, 0));

        StackPane root = new StackPane(scroll, dial);
        root.setPrefSize(width, height);
        scrollOut[0] = scroll;
        dialOut[0] = dial;
        return root;
    }

    private static void assertOpenDialFits(double width, double height, double rightInset,
            String where) throws Throwable {
        StackPane[] root = new StackPane[1];
        ScrollPane[] scroll = new ScrollPane[1];
        M3SpeedDial[] dial = new M3SpeedDial[1];
        Stage[] stage = new Stage[1];

        try {
        fx(() -> {
            root[0] = page(width, height, rightInset, scroll, dial);
            Scene scene = new Scene(root[0], width, height);
            io.m3fx.controls.M3Stylesheets.applyTo(
                    scene, io.m3fx.core.theme.M3Theme.baseline(false));
            stage[0] = new Stage();
            stage[0].setScene(scene);
            stage[0].show();
            settle(scene);
            dial[0].setExpanded(true);
        });
        settleAnimation(root[0].getScene());

        fx(() -> {
            // The open path already asks for this; calling it again is the same idempotent
            // pass, so the assertion measures the fit rather than how far a spring got.
            dial[0].fitOpenDialInsideViewport();
        });
        // The fit lands on a spring, so let it finish before measuring: on a slow runner the
        // measurement otherwise catches the dial mid-move and reports the un-nudged position.
        settleAnimation(root[0].getScene());
        fx(() -> {
            double scrollbar = visibleScrollbarWidth(scroll[0]);
            assertTrue(scrollbar > 0, where + ": the page has a visible scrollbar to clear");

            Bounds open = dial[0].localToScene(dial[0].getBoundsInLocal());
            assertNotNull(open, where + ": the open dial has bounds");
            double limit = width - scrollbar;
            assertTrue(open.getMaxX() <= limit + 0.5,
                    where + ": the whole open dial - trigger, items and shadows - ends at "
                            + open.getMaxX() + ", inside the window less the " + scrollbar
                            + "px scrollbar (" + limit + ")");
            assertTrue(open.getMinX() >= -0.5,
                    where + ": the open dial does not run off the left edge (" + open.getMinX() + ")");

            Bounds measured = dial[0].openDialBoundsInScene();
            assertNotNull(measured, where + ": the dial reports its measured open extent");
            assertTrue(measured.getMaxX() <= limit + 0.5,
                    where + ": the measured open extent also clears the scrollbar ("
                            + measured.getMaxX() + " of " + limit + ")");

            // Every dial item is inside too, not just the union: an item can be off-window while
            // the union hides it if the fan is wrong.
            for (Node child : dial[0].lookupAll(".m3-icon-button")) {
                if (child instanceof M3IconButton item && item.isVisible()) {
                    Bounds itemBounds = item.localToScene(item.getBoundsInLocal());
                    assertTrue(itemBounds.getMaxX() <= limit + 0.5,
                            where + ": dial item ends at " + itemBounds.getMaxX()
                                    + ", inside " + limit);
                }
            }

        });
        } finally {
            fx(() -> {
                if (stage[0] != null) {
                    stage[0].close();
                }
            });
        }
    }

    @Test
    void openDialClearsTheScrollbarAtBothScreenWidths() throws Throwable {
        assertOpenDialFits(1366, 900, SCREEN_INSET, "1366 with the screen inset");
        assertOpenDialFits(1024, 800, SCREEN_INSET, "1024 with the screen inset");
    }

    @Test
    void theDialPullsItselfInsideWhenTheInsetIsTooSmall() throws Throwable {
        assertOpenDialFits(1366, 900, 24, "1366 with a 24px inset");
        assertOpenDialFits(1024, 800, 24, "1024 with a 24px inset");
    }
}
