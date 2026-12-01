package io.m3fx.controls.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.NodeOrientation;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The trend arrow must stay on the logical start of the delta badge in both orientations.
 *
 * <p>Regression: the badge was one string, {@code "▲ " + delta}, so the bidi-neutral arrow was
 * reordered into the Arabic run and rendered against the number ("حد السالمة 200▲"). The arrow
 * and the text are now two nodes inside the pill, which JavaFX mirrors as layout.
 */
class M3StatCardDeltaBidiTest {

    @BeforeAll
    static void initFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException e) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        Platform.setImplicitExit(false);
    }

    private static void fx(Runnable r) throws Throwable {
        CountDownLatch l = new CountDownLatch(1);
        Throwable[] err = new Throwable[1];
        Platform.runLater(() -> {
            try {
                r.run();
            } catch (Throwable t) {
                err[0] = t;
            } finally {
                l.countDown();
            }
        });
        assertTrue(l.await(10, TimeUnit.SECONDS));
        if (err[0] != null) {
            throw err[0];
        }
    }

    /** Lays the card out in a real scene so CSS and layout both run. */
    private static void layout(M3StatCard card, StackPane root, Scene scene) {
        card.setPrefWidth(420);
        if (root.getChildren().isEmpty()) {
            root.getChildren().setAll(card);
        }
        if (scene.getRoot() != root) {
            scene.setRoot(root);
        }
        root.applyCss();
        root.layout();
        card.applyCss();
        card.layout();
    }

    @Test
    void arrowIsItsOwnNodeAndNeverInsideTheDeltaText() throws Throwable {
        fx(() -> {
            M3StatCard card = new M3StatCard("Safety Cap", "200", "حد السالمة: 200");
            StackPane root = new StackPane();
            layout(card, root, new Scene(root, 800, 400));

            Label arrow = (Label) card.lookup(".m3-stat-delta-arrow");
            Label text = (Label) card.lookup(".m3-stat-delta-text");
            assertNotNull(arrow, "the trend arrow must be a node of its own");
            assertNotNull(text, "the delta text must be a node of its own");
            assertEquals("\u25B2", arrow.getText());
            assertFalse(text.getText().contains("\u25B2") || text.getText().contains("\u25BC"),
                    "the arrow glyph must not live inside the delta string: " + text.getText());
        });
    }

    @Test
    void arrowLeadsTheTextLeftToRight() throws Throwable {
        fx(() -> {
            M3StatCard card = new M3StatCard("Safety Cap", "200", "Safety Cap: 200");
            card.setNodeOrientation(NodeOrientation.LEFT_TO_RIGHT);
            StackPane root = new StackPane();
            layout(card, root, new Scene(root, 800, 400));

            Label arrow = (Label) card.lookup(".m3-stat-delta-arrow");
            Label text = (Label) card.lookup(".m3-stat-delta-text");
            double ax = arrow.localToScene(arrow.getBoundsInLocal()).getMinX();
            double tx = text.localToScene(text.getBoundsInLocal()).getMinX();
            assertTrue(ax < tx, "LTR: the arrow must sit before the text (arrow x=" + ax
                    + ", text x=" + tx + ")");
        });
    }

    @Test
    void arrowStaysOnTheLogicalStartInRtl() throws Throwable {
        fx(() -> {
            M3StatCard card = new M3StatCard("حد السالمة", "200", "حد السالمة: 200");
            card.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
            StackPane root = new StackPane();
            Scene scene = new Scene(root, 800, 400);
            layout(card, root, scene);

            Label arrow = (Label) card.lookup(".m3-stat-delta-arrow");
            Label text = (Label) card.lookup(".m3-stat-delta-text");
            // Node orientation mirrors the pair as layout, so the logical order is unchanged and
            // the scene-space position is what the reader sees.
            double ax = arrow.localToScene(arrow.getBoundsInLocal()).getMinX();
            double tx = text.localToScene(text.getBoundsInLocal()).getMinX();
            assertTrue(ax > tx, "RTL: the arrow must lead the text from the right (arrow x=" + ax
                    + ", text x=" + tx + ")");
        });
    }

    @Test
    void accessibleTextKeepsTheSpokenTrend() throws Throwable {
        fx(() -> {
            M3StatCard card = new M3StatCard("Safety Cap", "200", "Safety Cap: 200");
            StackPane root = new StackPane();
            layout(card, root, new Scene(root, 800, 400));
            var badge = card.lookup(".m3-stat-delta");
            assertNotNull(badge);
            assertTrue(badge.getAccessibleText() != null
                            && badge.getAccessibleText().startsWith("up "),
                    "spoken form: " + badge.getAccessibleText());
        });
    }
}
