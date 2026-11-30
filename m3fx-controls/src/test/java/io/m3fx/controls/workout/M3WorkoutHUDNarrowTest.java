package io.m3fx.controls.workout;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.m3fx.controls.M3Stylesheets;
import io.m3fx.core.theme.M3Theme;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The workout HUD fits narrow hosts: nothing is laid out past the host's right edge. */
class M3WorkoutHUDNarrowTest {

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
    void hudStaysInsideNarrowHosts() throws Throwable {
        CountDownLatch l = new CountDownLatch(1);
        Throwable[] err = new Throwable[1];
        Platform.runLater(() -> {
            try {
                for (double w : new double[] {600, 360, 320}) {
                    M3WorkoutHUD hud = new M3WorkoutHUD();
                    VBox host = new VBox(hud);
                    host.setPrefWidth(w);
                    host.setMaxWidth(w);
                    host.setMinWidth(w);
                    Scene s = new Scene(host, w, 900);
                    M3Stylesheets.applyTo(s, M3Theme.baseline(false));
                    for (int k = 0; k < 3; k++) {
                        host.applyCss();
                        host.layout();
                    }
                    double maxRight = 0;
                    for (Node n : hud.lookupAll("*")) {
                        if (n.isVisible()) {
                            Bounds b = n.localToScene(n.getBoundsInLocal());
                            maxRight = Math.max(maxRight, b.getMaxX());
                        }
                    }
                    assertTrue(maxRight <= w + 1, "HUD content reaches x=" + maxRight + " in a " + w + "px host");
                }
            } catch (Throwable x) {
                err[0] = x;
            } finally {
                l.countDown();
            }
        });
        assertTrue(l.await(30, TimeUnit.SECONDS));
        if (err[0] != null) {
            throw err[0];
        }
    }
}
