package io.m3fx.controls.chart;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.M3Stylesheets;
import io.m3fx.core.theme.M3Theme;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The donut hub text never shrinks below the 10px floor, even on a tiny donut with a long subtitle. */
class M3DonutCenterFontFloorTest {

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
    void subtitleKeepsTenPixelFloor() throws Throwable {
        CountDownLatch l = new CountDownLatch(1);
        Throwable[] err = new Throwable[1];
        Platform.runLater(() -> {
            try {
                M3DonutChart donut = new M3DonutChart();
                donut.setCenterSubtitle("A very long subtitle that cannot fit in a tiny hub");
                donut.addRing("r", 50, 100, null);
                donut.setPrefSize(90, 90);
                StackPane root = new StackPane(donut);
                Scene s = new Scene(root, 90, 90);
                M3Stylesheets.applyTo(s, M3Theme.baseline(false));
                for (int k = 0; k < 4; k++) {
                    root.applyCss();
                    root.layout();
                    donut.requestLayout();
                }
                Label sub = (Label) donut.lookup(".m3-donut-subtitle");
                assertTrue(sub.getStyle().contains("-fx-font-size"), "fit ran: " + sub.getStyle());
                assertTrue(sub.getFont().getSize() >= 10.0, "subtitle size " + sub.getFont().getSize());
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
