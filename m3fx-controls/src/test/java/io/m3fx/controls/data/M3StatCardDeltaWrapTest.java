package io.m3fx.controls.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.NodeOrientation;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The delta pill wraps its full text instead of ending in an ellipsis inside a real screen. */
class M3StatCardDeltaWrapTest {

    private static final String CAPACITY = "24 / 210 customers of the published cap";
    private static final String RATE = "Min EGP 205.00 / Max EGP 300.00";
    private static final String CAPACITY_AR = "٢٤ / ٢١٠ عملاء من السعة المعلنة";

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

    /** The trainer-list stat row: a FlowPane of 224-wide cards inside a padded column. */
    private static VBox statRow(M3StatCard... cards) {
        FlowPane row = new FlowPane(16, 16);
        row.getChildren().addAll(cards);
        VBox column = new VBox(20, row);
        column.setPadding(new Insets(24));
        return column;
    }

    private static String renderedDelta(M3StatCard card) {
        Label label = (Label) card.lookup(".m3-stat-delta-text");
        assertNotNull(label, "the delta text label is on the card");
        // A wrapped Label renders one Text node per line, so the rendered text is the
        // concatenation of every line node, not the first one.
        StringBuilder rendered = new StringBuilder();
        for (Node n : label.lookupAll(".text")) {
            if (n instanceof Text t && n.getParent() == label) {
                rendered.append(t.getText());
            }
        }
        if (rendered.isEmpty()) {
            throw new AssertionError("no rendered text node under the delta label");
        }
        return rendered.toString();
    }

    private static void settle(Scene scene) {
        for (int i = 0; i < 4; i++) {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        }
    }

    private static void assertFullDelta(M3StatCard card, String where) {
        Label label = (Label) card.lookup(".m3-stat-delta-text");
        Region badge = (Region) card.lookup(".m3-stat-delta");
        assertNotNull(label, where + ": the delta label exists");
        assertNotNull(badge, where + ": the delta pill exists");
        assertEquals(card.getDeltaText(), renderedDelta(card),
                where + ": the delta text renders in full");
        assertTrue(badge.isVisible(), where + ": the pill is never hidden");
        assertTrue(label.getWidth() > 0, where + ": the label gets a width");
        assertTrue(label.getHeight() >= label.prefHeight(label.getWidth()) - 0.5,
                where + ": the label gets the height its wrapped text needs ("
                        + label.getHeight() + " of " + label.prefHeight(label.getWidth()) + ")");
        assertTrue(badge.getHeight() >= badge.prefHeight(-1) - 0.5,
                where + ": the pill is not squeezed below its wrapped height ("
                        + badge.getHeight() + " of " + badge.prefHeight(-1) + ")");
    }

    @Test
    void longDeltaWrapsInsteadOfEllipsizing() throws Throwable {
        for (double width : new double[] {1366, 600}) {
            M3StatCard[] cards = new M3StatCard[3];
            Scene[] scene = new Scene[1];
            Scene[] control = new Scene[1];
            fx(() -> {
                cards[0] = new M3StatCard("Staff Capacity Utilization", "11.4%", CAPACITY);
                cards[1] = new M3StatCard("Average Hourly Rate", "EGP 245.83", RATE);
                cards[2] = new M3StatCard("Slots Booked Today", "2 / 42", "4.8% Fill Rate");
                for (M3StatCard c : cards) {
                    c.setPrefWidth(224);
                    c.setTrendArrow(false);
                }
                scene[0] = new Scene(statRow(cards[0], cards[1]), width, 900);
                control[0] = new Scene(statRow(cards[2]), width, 900);
                io.m3fx.controls.M3Stylesheets.applyTo(
                        scene[0], io.m3fx.core.theme.M3Theme.baseline(false));
                settle(scene[0]);
                settle(control[0]);
            });
            fx(() -> {
                assertFullDelta(cards[0], "width " + width);
                assertFullDelta(cards[1], "width " + width);
                assertTrue(cards[0].getHeight() > cards[2].getHeight() + 5,
                        "width " + width + ": the wrapped card grows past the one-line card ("
                                + cards[0].getHeight() + " vs " + cards[2].getHeight() + ")");
                assertEquals(cards[2].getDeltaText(), renderedDelta(cards[2]),
                        "width " + width + ": the one-line delta still renders in full");
            });
        }
    }

    @Test
    void shortDeltaKeepsTheChipShapeAndTheArrow() throws Throwable {
        M3StatCard[] card = new M3StatCard[1];
        fx(() -> {
            card[0] = new M3StatCard("Monthly Revenue", "$48,250", "+14.5%");
            card[0].setPrefWidth(240);
            Scene scene = new Scene(statRow(card[0]), 1366, 900);
            io.m3fx.controls.M3Stylesheets.applyTo(
                    scene, io.m3fx.core.theme.M3Theme.baseline(false));
            settle(scene);
        });
        fx(() -> {
            Region badge = (Region) card[0].lookup(".m3-stat-delta");
            Label arrow = (Label) card[0].lookup(".m3-stat-delta-arrow");
            assertEquals("+14.5%", renderedDelta(card[0]));
            assertTrue(arrow.isVisible(), "a real trend keeps its arrow");
            assertTrue(badge.getWidth() < 120,
                    "a short delta keeps the chip shape, pill=" + badge.getWidth());
        });
    }

    @Test
    void arabicDeltaWrapsInsteadOfEllipsizing() throws Throwable {
        M3StatCard[] card = new M3StatCard[1];
        fx(() -> {
            card[0] = new M3StatCard("استغلال سعة الفريق", "١١.٤٪", CAPACITY_AR);
            card[0].setPrefWidth(224);
            card[0].setTrendArrow(false);
            card[0].setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
            VBox root = statRow(card[0]);
            root.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
            Scene scene = new Scene(root, 1366, 900);
            io.m3fx.controls.M3Stylesheets.applyTo(
                    scene, io.m3fx.core.theme.M3Theme.baseline(false));
            settle(scene);
        });
        fx(() -> assertFullDelta(card[0], "arabic"));
    }
}
