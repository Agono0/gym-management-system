package io.m3fx.controls.workout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.M3Stylesheets;
import io.m3fx.core.theme.M3Theme;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The heart-rate readout wraps on narrow hosts instead of ending in an ellipsis. */
class M3HeartRateZonesWrapTest {

    @BeforeAll
    static void initFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException e) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS));
    }

    @Test
    void readoutIsNotEllipsizedAtNarrowWidths() throws Throwable {
        CountDownLatch l = new CountDownLatch(1);
        Throwable[] err = new Throwable[1];
        Platform.runLater(() -> {
            try {
                for (double w : new double[] {320, 240}) {
                    M3HeartRateZones zones = new M3HeartRateZones();
                    VBox b = new VBox(zones);
                    b.setPrefWidth(w);
                    b.setMaxWidth(w);
                    Scene s = new Scene(b, w, 600);
                    M3Stylesheets.applyTo(s, M3Theme.baseline(false));
                    for (int k = 0; k < 3; k++) {
                        b.applyCss();
                        b.layout();
                    }
                    Label readout = (Label) zones.lookup(".m3-heart-rate-readout");
                    int checked = 0;
                    for (Node c : readout.lookupAll(".text")) {
                        if (c instanceof Text t && c.getParent() == readout) {
                            assertEquals(readout.getText(), t.getText(), "ellipsized at " + w);
                            checked++;
                        }
                    }
                    assertTrue(checked > 0, "readout text node found at " + w);
                }
            } catch (Throwable x) {
                err[0] = x;
            } finally {
                l.countDown();
            }
        });
        assertTrue(l.await(20, TimeUnit.SECONDS));
        if (err[0] != null) {
            throw err[0];
        }
    }
}
