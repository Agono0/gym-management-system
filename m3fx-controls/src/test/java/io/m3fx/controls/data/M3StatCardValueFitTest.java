package io.m3fx.controls.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The stat value shrinks to fit narrow cards instead of ending in an ellipsis. */
class M3StatCardValueFitTest {

    @BeforeAll
    static void initFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException e) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        // Several tests open and close a stage: keep the toolkit alive between them.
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

    private static String renderedValue(M3StatCard card) {
        Label label = (Label) card.lookup(".m3-stat-value");
        for (var n : label.lookupAll(".text")) {
            if (n instanceof Text t && n.getParent() == label) {
                return t.getText();
            }
        }
        throw new AssertionError("no rendered text node found under the value label");
    }

    @Test
    void longValueIsNotEllipsizedAtNarrowWidths() throws Throwable {
        for (double w : new double[] {240, 200, 160}) {
            M3StatCard[] card = new M3StatCard[1];
            Stage[] st = new Stage[1];
            fx(() -> {
                card[0] = new M3StatCard("Revenue", "1,234,567,890", "+4%");
                card[0].setPrefWidth(w);
                card[0].setMaxWidth(w);
                st[0] = new Stage();
                Scene sc = new Scene(new StackPane(card[0]), w + 40, 200);
                io.m3fx.controls.M3Stylesheets.applyTo(sc, io.m3fx.core.theme.M3Theme.baseline(false));
                st[0].setScene(sc);
                st[0].show();
            });
            Thread.sleep(300);
            fx(() -> {
                card[0].applyCss();
                card[0].layout();
            });
            Thread.sleep(200);
            try {
                fx(() -> assertEquals("1,234,567,890", renderedValue(card[0]), "width " + w));
            } finally {
                fx(() -> st[0].hide());
            }
        }
    }

    @Test
    void fitKeepsOtherInlineStyleAndReusesOneTooltip() throws Throwable {
        M3StatCard[] card = new M3StatCard[1];
        Stage[] st = new Stage[1];
        fx(() -> {
            card[0] = new M3StatCard("Revenue", "1,234,567,890", "+4%");
            card[0].setPrefWidth(200);
            card[0].setMaxWidth(200);
            st[0] = new Stage();
            Scene sc = new Scene(new StackPane(card[0]), 240, 200);
            io.m3fx.controls.M3Stylesheets.applyTo(sc, io.m3fx.core.theme.M3Theme.baseline(false));
            st[0].setScene(sc);
            st[0].show();
            ((Label) card[0].lookup(".m3-stat-value")).setStyle("-fx-text-fill: red;");
        });
        try {
            Thread.sleep(300);
            javafx.scene.control.Tooltip[] first = new javafx.scene.control.Tooltip[1];
            fx(() -> {
                card[0].setValue("1,234,567,891"); // triggers a fit
                Label v = (Label) card[0].lookup(".m3-stat-value");
                assertTrue(v.getStyle().contains("-fx-text-fill: red;"), v.getStyle());
                assertEquals(1, v.getStyle().split("-fx-font-size", -1).length - 1, v.getStyle());
                assertTrue(v.getTooltip() != null);
                first[0] = v.getTooltip();
            });
            fx(() -> {
                card[0].setValue("1,234,567,892");
                card[0].setPrefWidth(190);
                card[0].setMaxWidth(190);
            });
            Thread.sleep(200);
            fx(() -> {
                Label v = (Label) card[0].lookup(".m3-stat-value");
                assertTrue(v.getStyle().contains("-fx-text-fill: red;"), v.getStyle());
                assertEquals(1, v.getStyle().split("-fx-font-size", -1).length - 1, v.getStyle());
                assertTrue(first[0] == v.getTooltip(), "tooltip object must be reused");
                assertEquals("1,234,567,892", v.getTooltip().getText());
            });
        } finally {
            fx(() -> st[0].hide());
        }
    }

    @Test
    void emptyDeltaHidesBadge() throws Throwable {
        fx(() -> {
            M3StatCard card = new M3StatCard("MEMBERS", "128", "");
            javafx.stage.Stage stage = new javafx.stage.Stage();
            stage.setScene(new Scene(new StackPane(card), 360, 120));
            stage.show();
            card.applyCss();
            card.layout();
            try {
                java.lang.reflect.Field badgeField = M3StatCard.class.getDeclaredField("deltaBadge");
                badgeField.setAccessible(true);
                javafx.scene.Node badge = (javafx.scene.Node) badgeField.get(card);
                org.junit.jupiter.api.Assertions.assertFalse(badge.isVisible(),
                        "empty delta must not render a lone trend arrow");
                card.setDeltaText(null);
                card.applyCss();
                card.layout();
                org.junit.jupiter.api.Assertions.assertFalse(badge.isVisible(),
                        "null delta must hide the badge too");
                card.setDeltaText("+14.5%");
                card.applyCss();
                card.layout();
                assertTrue(badge.isVisible(), "non-empty delta shows the badge when it fits");
            } catch (Exception e) {
                throw new AssertionError(e);
            } finally {
                stage.hide();
            }
        });
    }
}
